package com.personal.padmapper.update

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.personal.padmapper.BuildConfig
import com.personal.padmapper.ui.Store
import java.io.File

/**
 * 자동 업데이트 오케스트레이션: GitHub Releases 조회(ETag 캐시·403/429 쿨다운 포함) → 버전 비교 →
 * APK 다운로드(ABI 매칭·이어받기) → 체크섬 검증(미검증 상태로는 절대 넘어가지 않음).
 *
 * 순수 로직(ReleaseInfo/VersionCompare/ChecksumVerifier/ApkDownloader/toFlowState)을 엮기만 하고,
 * 실제 네트워크/스레딩/영속 저장(Store)만 안드로이드 API 로 처리한다. UI 는 [UpdateFlowState]
 * 하나만 구독하면 된다.
 */
object UpdateManager {
    private const val OWNER = "sesthemt99-spec"
    private const val REPO = "keymaping"

    /**
     * 앱 시작 시 이보다 오래된 `.part` 조각은 고아로 간주해 정리한다(릴리스 계약: 24시간).
     * 이어받기는 asset 파일명으로 자기 자신의 `.part`를 찾아 쓰므로, 막 받다 만 조각(세션 내
     * 재시도 대상)은 이 기간 안에는 지워지지 않아 서로 충돌하지 않는다.
     */
    private const val STALE_PART_MAX_AGE_MS = 24 * 60 * 60 * 1000L

    /**
     * 완전히 받아 둔(= `.part` 아닌) APK 캐시 파일을 정리하는 기준(릴리스 계약: 6시간). 이보다
     * 오래됐으면 이미 설치했거나 설치를 포기한 것으로 보고 지운다. 설치 인텐트를 이미 띄운 파일은
     * (`Store.lastInstallRequestedApkPath`로 추적) 나이와 무관하게 이 기준과 별개로 즉시 지운다.
     */
    private const val COMPLETED_APK_MAX_AGE_MS = 6 * 60 * 60 * 1000L

    @Volatile private var checking = false
    @Volatile private var autoCheckedThisSession = false

    private fun main() = Handler(Looper.getMainLooper())

    /**
     * 업데이트 확인. 이미 확인 중이면(중복 호출 방지) manual 요청에만 즉시 에러를 돌려주고,
     * 자동(백그라운드) 요청은 조용히 무시한다. 쿨다운 중이면(직전 403/429) 네트워크 호출 없이
     * 바로 RATE_LIMITED 로 응답한다.
     */
    fun checkForUpdate(ctx: Context, store: Store, manual: Boolean, onResult: (UpdateFlowState) -> Unit) {
        if (checking) {
            if (manual) onResult(UpdateFlowState.Failed(UpdateErrorCode.UNKNOWN, "이미 업데이트를 확인하고 있어요."))
            return
        }
        val now = System.currentTimeMillis()
        val cooldownUntil = store.updateCheckCooldownUntil
        if (now < cooldownUntil) {
            if (manual) {
                val waitMin = ((cooldownUntil - now) / 60_000L + 1)
                onResult(UpdateFlowState.Failed(UpdateErrorCode.RATE_LIMITED, "요청이 너무 많아서 약 ${waitMin}분 뒤에 다시 시도할 수 있어요."))
            }
            return
        }
        checking = true
        onResult(UpdateFlowState.Checking)
        Thread({
            val fetch = GithubReleaseApi.fetchLatestRelease(OWNER, REPO, ifNoneMatchEtag = store.lastReleaseEtag.ifBlank { null })
            store.lastUpdateCheckAt = System.currentTimeMillis()
            when (fetch) {
                is ReleaseFetchResult.Success -> {
                    if (fetch.rawJson.isNotBlank()) store.lastReleaseJson = fetch.rawJson
                    if (!fetch.etag.isNullOrBlank()) store.lastReleaseEtag = fetch.etag
                }
                is ReleaseFetchResult.HttpError -> if (fetch.code == 403 || fetch.code == 429) {
                    val cooldownMs = rateLimitCooldownMs(
                        retryAfterSeconds = fetch.retryAfterSeconds,
                        rateLimitResetEpochSeconds = fetch.rateLimitResetEpochSeconds,
                        nowMs = System.currentTimeMillis()
                    )
                    store.updateCheckCooldownUntil = System.currentTimeMillis() + cooldownMs
                }
                else -> {}
            }
            val result = toFlowState(fetch, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, store.lastReleaseJson)
            main().post { checking = false; onResult(result) }
        }, "update-check").apply { isDaemon = true; start() }
    }

    /** 앱 시작 시 자동 확인 — 설정이 켜져 있을 때만, 프로세스(세션)당 한 번만 수행한다. */
    fun checkForUpdateOnceAutomatically(ctx: Context, store: Store, onResult: (UpdateFlowState) -> Unit) {
        if (!store.autoUpdateCheck) return
        if (autoCheckedThisSession) return
        autoCheckedThisSession = true
        checkForUpdate(ctx, store, manual = false, onResult = onResult)
    }

    /**
     * cacheDir/updates 아래로 이 기기에 맞는 APK 자산(ABI 매칭)을 내려받고, 체크섬을 검증한다.
     * **체크섬 자산이 없거나 일치하지 않으면 반드시 Failed(CHECKSUM_MISMATCH) 로 끝난다** — 호출부는
     * ReadyToInstall 상태를 받았을 때만 설치 인텐트를 호출해야 한다(검증 통과 전 설치 금지 원칙).
     */
    fun downloadAndVerify(ctx: Context, release: ReleaseInfo, onState: (UpdateFlowState) -> Unit) {
        val apk = release.apkAssetFor()
        if (apk == null) {
            val hasAnyApk = release.assets.any { it.name.endsWith(".apk", ignoreCase = true) }
            val code = if (hasAnyApk) UpdateErrorCode.UNSUPPORTED_ABI else UpdateErrorCode.ASSET_NOT_MATCHED
            val msg = if (hasAnyApk) "이 기기에 맞는 설치 파일을 찾지 못했어요." else "이 릴리스에는 APK 파일이 없어요."
            onState(UpdateFlowState.Failed(code, msg))
            return
        }
        Thread({
            val dir = File(ctx.cacheDir, "updates")
            val state = ApkDownloader.download(apk, dir) { s ->
                main().post {
                    when (s) {
                        is DownloadState.Progress -> onState(UpdateFlowState.Downloading(s.bytesRead, s.totalBytes))
                        is DownloadState.Failed -> onState(UpdateFlowState.Failed(s.code, s.message))
                        else -> {} // Completed/VerifyingChecksum/Idle 은 아래에서 직접 상태를 올린다
                    }
                }
            }
            if (state is DownloadState.Completed) {
                val file = File(state.filePath)
                main().post { onState(UpdateFlowState.Verifying(file.absolutePath)) }

                val checksumAsset = release.checksumAssetFor(apk)
                val expected = checksumAsset?.downloadUrl?.let { ApkDownloader.fetchTextQuiet(it) }
                    ?.let { ChecksumVerifier.parseChecksumText(it) }
                    ?: ChecksumVerifier.parseChecksumText(release.body)
                val matches = expected != null && ChecksumVerifier.matches(file, expected)

                when (val outcome = evaluateChecksum(expected, matches)) {
                    is ChecksumOutcome.Rejected -> {
                        file.delete()
                        main().post { onState(UpdateFlowState.Failed(UpdateErrorCode.CHECKSUM_MISMATCH, outcome.reason)) }
                    }
                    ChecksumOutcome.Verified -> main().post { onState(UpdateFlowState.ReadyToInstall(file.absolutePath)) }
                }
            }
            // state is DownloadState.Failed 인 경우는 위 onProgress 콜백에서 이미 Failed 로 알렸다.
        }, "update-download").apply { isDaemon = true; start() }
    }

    /** 다운로드 캐시 폴더를 비운다 (설정의 "다운로드 캐시 지우기" 등에서 사용) */
    fun clearDownloadCache(ctx: Context) {
        File(ctx.cacheDir, "updates").deleteRecursively()
    }

    /**
     * 앱 시작/재진입 시 한 번 호출: 릴리스 계약의 "앱 시작 시 잔여 아티팩트 정리" 규칙을 따른다.
     * - 24시간 넘게 멈춰 있는 `.part` 조각(고아로 간주, [partMaxAgeMs]) — 이번 세션에서 막 받기
     *   시작한 `.part`는 아직 그만큼 오래되지 않았으므로 이어받기와 충돌하지 않는다.
     * - 6시간 넘은 완전히 받아 둔 APK 캐시 파일([apkMaxAgeMs]) — 그만큼 지나도록 설치하지 않았으면
     *   더 들고 있을 이유가 없다고 본다.
     * - 설치 인텐트를 이미 띄운 적 있는 APK([Store.lastInstallRequestedApkPath]) — 나이와 무관하게
     *   즉시 지운다. 정리 후에는 추적 값을 비워서 같은 파일을 다시 지우려 하지 않게 한다.
     * - 로컬에 남은 `.sha256` 조각(짝 잃은 체크섬 파일) — 이 클라이언트는 체크섬을 다운로드 중
     *   메모리로만 받아 비교하고 디스크에 따로 저장하지 않으므로 평소에는 생길 일이 없지만, 방어적으로
     *   캐시 폴더에 남아 있는 `.sha256` 은 무조건 정리한다(주인이 될 `.apk` 유무와 무관하게).
     */
    fun cleanupStaleDownloads(
        ctx: Context,
        store: Store,
        partMaxAgeMs: Long = STALE_PART_MAX_AGE_MS,
        apkMaxAgeMs: Long = COMPLETED_APK_MAX_AGE_MS
    ) {
        val dir = File(ctx.cacheDir, "updates")
        val files = dir.listFiles() ?: return
        val now = System.currentTimeMillis()
        val installRequestedPath = store.lastInstallRequestedApkPath
        val candidates = files.filter { it.isFile }.map { f ->
            CleanupCandidate(path = f.absolutePath, name = f.name, ageMs = now - f.lastModified())
        }
        val plan = planCleanup(candidates, installRequestedPath, partMaxAgeMs, apkMaxAgeMs)
        plan.pathsToDelete.forEach { File(it).delete() }
        if (plan.clearInstallRequestedFlag) store.lastInstallRequestedApkPath = ""
    }
}
