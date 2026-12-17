package com.personal.padmapper.update

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.personal.padmapper.BuildConfig
import com.personal.padmapper.ui.Store
import java.io.File

/**
 * 자동 업데이트 오케스트레이션: GitHub Releases 조회 → 버전 비교 → APK 다운로드 → 체크섬 검증.
 * 순수 로직(ReleaseInfo/VersionCompare/ChecksumVerifier/ApkDownloader)을 엮기만 하고,
 * 실제 네트워크/스레딩만 안드로이드 API(Handler)로 처리한다.
 */
object UpdateManager {
    private const val OWNER = "sesthemt99-spec"
    private const val REPO = "keymaping"

    @Volatile private var checking = false
    @Volatile private var autoCheckedThisSession = false

    private fun main() = Handler(Looper.getMainLooper())

    /**
     * 업데이트 확인. 이미 확인 중이면(중복 호출 방지) manual 요청에만 즉시 에러를 돌려주고,
     * 자동(백그라운드) 요청은 조용히 무시한다.
     */
    fun checkForUpdate(ctx: Context, store: Store, manual: Boolean, onResult: (UpdateCheckResult) -> Unit) {
        if (checking) {
            if (manual) onResult(UpdateCheckResult.Error("이미 업데이트를 확인하고 있어요."))
            return
        }
        checking = true
        Thread({
            val result = toCheckResult(GithubReleaseApi.fetchLatestRelease(OWNER, REPO))
            store.lastUpdateCheckAt = System.currentTimeMillis()
            main().post { checking = false; onResult(result) }
        }, "update-check").apply { isDaemon = true; start() }
    }

    /** 앱 시작 시 자동 확인 — 설정이 켜져 있을 때만, 프로세스(세션)당 한 번만 수행한다. */
    fun checkForUpdateOnceAutomatically(ctx: Context, store: Store, onResult: (UpdateCheckResult) -> Unit) {
        if (!store.autoUpdateCheck) return
        if (autoCheckedThisSession) return
        autoCheckedThisSession = true
        checkForUpdate(ctx, store, manual = false, onResult = onResult)
    }

    private fun toCheckResult(fetch: ReleaseFetchResult): UpdateCheckResult = when (fetch) {
        is ReleaseFetchResult.Success -> {
            val newer = VersionCompare.isNewer(
                BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE,
                fetch.release.versionName, null
            )
            if (newer) UpdateCheckResult.Available(fetch.release) else UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
        }
        is ReleaseFetchResult.HttpError -> UpdateCheckResult.Error(ApkDownloader.httpErrorMessage(fetch.code), fetch.code)
        is ReleaseFetchResult.NetworkError -> UpdateCheckResult.Error(fetch.message)
    }

    /** cacheDir/updates 아래로 APK를 내려받고, 체크섬 자산/설명이 있으면 검증까지 한다. */
    fun downloadAndVerify(ctx: Context, release: ReleaseInfo, onState: (DownloadState) -> Unit) {
        val apk = release.apkAsset()
        if (apk == null) {
            onState(DownloadState.Failed("이 릴리스에는 APK 파일이 없어요."))
            return
        }
        Thread({
            val dir = File(ctx.cacheDir, "updates")
            val state = ApkDownloader.download(apk, dir) { s -> main().post { onState(s) } }
            if (state is DownloadState.Completed) {
                val file = File(state.filePath)
                val checksumAsset = release.checksumAssetFor(apk)
                val expected = checksumAsset?.downloadUrl?.let { ApkDownloader.fetchTextQuiet(it) }
                    ?.let { ChecksumVerifier.parseChecksumText(it) }
                    ?: ChecksumVerifier.parseChecksumText(release.body)

                if (expected != null) {
                    main().post { onState(DownloadState.VerifyingChecksum(file.absolutePath)) }
                    val ok = ChecksumVerifier.matches(file, expected)
                    if (!ok) {
                        file.delete()
                        main().post { onState(DownloadState.Failed("체크섬이 일치하지 않아 다운로드 파일을 삭제했어요. 다시 시도해 주세요.")) }
                        return@Thread
                    }
                    main().post { onState(DownloadState.Completed(file.absolutePath)) }
                }
                // expected == null (체크섬 자산/설명이 없음) 이면 검증 없이 이미 Completed 로 알렸으므로 그대로 둔다.
            }
        }, "update-download").apply { isDaemon = true; start() }
    }

    /** 다운로드 캐시 폴더를 비운다 (설정의 "다운로드 캐시 지우기" 등에서 사용) */
    fun clearDownloadCache(ctx: Context) {
        File(ctx.cacheDir, "updates").deleteRecursively()
    }
}
