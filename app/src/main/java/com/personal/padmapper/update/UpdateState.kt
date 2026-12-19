package com.personal.padmapper.update

/** GitHub Releases API 조회 결과 (네트워크 실패/Rate Limit 도 명확한 상태로 표현) */
sealed class ReleaseFetchResult {
    /**
     * @param etag 응답의 ETag 헤더(있으면). If-None-Match 캐싱에 쓰기 위해 저장해 둔다.
     * @param rawJson 원본 응답 본문. 304 Not Modified 때 다시 파싱해 쓸 수 있도록 ETag 와 함께
     *   캐시해 둔다(파싱된 [ReleaseInfo] 에서 역직렬화하면 원본 필드가 유실될 수 있어, 원본 문자열
     *   자체를 저장하는 쪽이 더 정확하다).
     */
    data class Success(val release: ReleaseInfo, val etag: String? = null, val rawJson: String = "") : ReleaseFetchResult()
    /** If-None-Match 로 보낸 ETag 가 아직 유효함(304) — 서버가 본문을 보내지 않았으므로 캐시를 그대로 쓴다 */
    object NotModified : ReleaseFetchResult()
    /**
     * 403(Rate Limit), 404(릴리스 없음), 5xx 등 HTTP 오류.
     * @param retryAfterSeconds 응답의 `Retry-After` 헤더(초 단위, 있으면). 쿨다운 길이를 정할 때
     *   최우선으로 쓴다.
     * @param rateLimitResetEpochSeconds 응답의 `X-RateLimit-Reset` 헤더(epoch 초, 있으면). `Retry-After`
     *   가 없을 때 차선으로 쓴다.
     */
    data class HttpError(
        val code: Int,
        val retryAfterSeconds: Int? = null,
        val rateLimitResetEpochSeconds: Long? = null
    ) : ReleaseFetchResult()
    /** DNS 실패, 타임아웃, 기타 IOException 등 */
    data class NetworkError(val message: String) : ReleaseFetchResult()
}

/** APK 다운로드 진행 상태 */
sealed class DownloadState {
    object Idle : DownloadState()

    data class Progress(val bytesRead: Long, val totalBytes: Long) : DownloadState() {
        /** 0..100. totalBytes 를 모르거나(0 이하) bytesRead 가 그보다 크면 안전하게 clamp 한다. */
        val percent: Int
            get() = if (totalBytes <= 0L) 0 else ((bytesRead * 100L) / totalBytes).toInt().coerceIn(0, 100)
    }

    data class VerifyingChecksum(val filePath: String) : DownloadState()
    data class Completed(val filePath: String) : DownloadState()
    /** @param code 실패 원인 분류. 기존 호출부 호환을 위해 기본값은 [UpdateErrorCode.UNKNOWN]. */
    data class Failed(val message: String, val code: UpdateErrorCode = UpdateErrorCode.UNKNOWN) : DownloadState()
}

/**
 * 자가 업데이트 전체 흐름에서 벌어질 수 있는 실패를 분류하는 공통 에러 코드.
 * UI/로그가 메시지 문자열이 아니라 이 코드로 분기할 수 있게 하는 계약이다.
 */
enum class UpdateErrorCode {
    /** DNS 실패, 타임아웃 등 네트워크 자체 문제 */
    NETWORK,
    /** GitHub API 403/429 — 쿨다운을 적용해야 한다 */
    RATE_LIMITED,
    /** 404 — 릴리스/자산을 찾을 수 없음 */
    NOT_FOUND,
    /** 응답은 왔지만 파싱할 수 없거나 필수 필드가 비어 있음 */
    INVALID_RESPONSE,
    /** 이 릴리스에 APK 자산 자체가 없음(ABI 문제와는 별개) */
    ASSET_NOT_MATCHED,
    /** 다운로드 도중 연결이 끊김(이어받기로 재시도 가능) */
    DOWNLOAD_INTERRUPTED,
    /** 기기 저장 공간 부족 */
    STORAGE_FULL,
    /** SHA-256 체크섬이 없거나 일치하지 않음 — 이 경우 설치 인텐트를 절대 호출하지 않는다 */
    CHECKSUM_MISMATCH,
    /** (서명 검증을 별도로 수행하는 경우를 위한 자리) APK 서명이 기대와 다름 */
    SIGNATURE_MISMATCH,
    /** "출처를 알 수 없는 앱 설치" 권한이 없음 */
    PERMISSION_DENIED,
    /** 이 기기 ABI 에 맞는 자산이 없음(자산은 있으나 전부 안 맞음) */
    UNSUPPORTED_ABI,
    /** 사용자가 취소함 */
    CANCELLED,
    /** 위 어디에도 속하지 않는 그 외 오류 */
    UNKNOWN;

    companion object {
        /** HTTP 상태 코드 → 에러 코드. GithubReleaseApi/ApkDownloader 양쪽에서 공용으로 쓴다. */
        fun forHttpStatus(code: Int): UpdateErrorCode = when (code) {
            403, 429 -> RATE_LIMITED
            404 -> NOT_FOUND
            in 500..599 -> NETWORK // 서버 쪽 일시 오류 — 재시도를 유도하는 의미에서 네트워크 범주로 묶는다
            else -> UNKNOWN
        }
    }
}

/** 403/429 쿨다운 길이를 정할 때 쓰는 기본값들(릴리스 계약: 기본 15분, 최대 6시간) */
const val DEFAULT_RATE_LIMIT_COOLDOWN_MS = 15 * 60 * 1000L
const val MAX_RATE_LIMIT_COOLDOWN_MS = 6 * 60 * 60 * 1000L

/**
 * 순수 함수: 403/429 쿨다운 길이를 결정한다. 우선순위는 `Retry-After`(초) → `X-RateLimit-Reset`
 * (epoch 초) → 기본값([DEFAULT_RATE_LIMIT_COOLDOWN_MS]) 순이며, 서버가 비정상적으로 긴 값을
 * 주더라도 [MAX_RATE_LIMIT_COOLDOWN_MS](6시간)를 넘기지 않도록 항상 clamp 한다. 0 이하로 떨어지면
 * (이미 지난 reset 시각 등) 0 으로 clamp 한다 — 음수 쿨다운으로 인한 오동작을 막는다.
 */
fun rateLimitCooldownMs(
    retryAfterSeconds: Int?,
    rateLimitResetEpochSeconds: Long?,
    nowMs: Long,
    defaultMs: Long = DEFAULT_RATE_LIMIT_COOLDOWN_MS,
    maxMs: Long = MAX_RATE_LIMIT_COOLDOWN_MS
): Long {
    val fromRetryAfter = retryAfterSeconds?.takeIf { it > 0 }?.let { it * 1000L }
    val fromReset = rateLimitResetEpochSeconds?.let { it * 1000L - nowMs }
    val raw = fromRetryAfter ?: fromReset ?: defaultMs
    return raw.coerceIn(0L, maxMs)
}

/**
 * [UpdateManager.cleanupStaleDownloads]가 실제 파일을 지우기 전에 "무엇을 지울지"만 결정하는
 * 순수 표현. 실제 [java.io.File] 대신 이 값들만 보고 판단하므로 Context/디스크 I/O 없이 단위
 * 테스트가 가능하다.
 *
 * @param path 이 후보의 전체 경로(= `Store.lastInstallRequestedApkPath`와 비교하는 키).
 * @param name 파일명(확장자 판별용, `.part`/`.sha256`).
 * @param ageMs 마지막 수정 시각으로부터 지금까지 지난 시간(ms).
 */
data class CleanupCandidate(val path: String, val name: String, val ageMs: Long)

/** [planCleanup]의 결과: 지울 경로 목록과, `Store.lastInstallRequestedApkPath`를 비워도 되는지. */
data class CleanupPlan(val pathsToDelete: List<String>, val clearInstallRequestedFlag: Boolean)

/**
 * 순수 함수: 릴리스 계약의 "앱 시작 시 정리" 규칙을 후보 목록에 적용한다. 우선순위:
 * 1. 설치 인텐트를 이미 띄운 적 있는 파일(나이 무관, 최우선 — 더 들고 있을 이유가 없음)
 * 2. `.part` 조각은 [partMaxAgeMs]보다 오래된 것만
 * 3. `.sha256` 조각은(이 클라이언트는 원래 로컬에 남기지 않지만, 방어적으로) 나이 무관 전부
 * 4. 그 외(완전히 받아 둔 APK 등)는 [apkMaxAgeMs]보다 오래된 것만
 *
 * `installRequestedPath`가 비어 있지 않으면, 후보 목록에 있든 없든(이미 다른 수단으로 사라졌든)
 * 항상 `clearInstallRequestedFlag = true`를 돌려준다 — 추적을 영원히 들고 있을 이유가 없다.
 */
fun planCleanup(
    candidates: List<CleanupCandidate>,
    installRequestedPath: String,
    partMaxAgeMs: Long,
    apkMaxAgeMs: Long
): CleanupPlan {
    val toDelete = mutableListOf<String>()
    for (c in candidates) {
        when {
            installRequestedPath.isNotBlank() && c.path == installRequestedPath -> toDelete += c.path
            c.name.endsWith(".part", ignoreCase = true) -> if (c.ageMs > partMaxAgeMs) toDelete += c.path
            c.name.endsWith(".sha256", ignoreCase = true) -> toDelete += c.path
            c.ageMs > apkMaxAgeMs -> toDelete += c.path
        }
    }
    return CleanupPlan(toDelete, clearInstallRequestedFlag = installRequestedPath.isNotBlank())
}

/**
 * 자가 업데이트 전체 흐름의 단일 상태 머신. UI는 이 타입 하나만 구독하면 idle 부터 설치 직전까지
 * 전 과정을 표현할 수 있다 (요청된 계약: idle/checking/available/downloading/verifying/
 * readyToInstall/upToDate/failed).
 */
sealed class UpdateFlowState {
    object Idle : UpdateFlowState()
    object Checking : UpdateFlowState()
    data class Available(val release: ReleaseInfo) : UpdateFlowState()
    data class Downloading(val bytesRead: Long, val totalBytes: Long) : UpdateFlowState() {
        val percent: Int get() = DownloadState.Progress(bytesRead, totalBytes).percent
    }
    data class Verifying(val filePath: String) : UpdateFlowState()
    data class ReadyToInstall(val filePath: String) : UpdateFlowState()
    data class UpToDate(val currentVersion: String) : UpdateFlowState()
    data class Failed(val code: UpdateErrorCode, val message: String) : UpdateFlowState()
}

/**
 * 순수 함수: GitHub Releases 조회 결과 + 캐시된 직전 응답(304 대비) + 현재 설치된 버전을 보고
 * [UpdateFlowState] 하나로 판단한다. 안드로이드 API(Context/Handler 등)에 전혀 의존하지 않아
 * 단위 테스트가 가능하다 — 실제 네트워크/스레딩은 UpdateManager 가 호출부에서 담당한다.
 *
 * @param cachedJsonForNotModified 304 Not Modified 응답을 받았을 때 다시 파싱해 쓸, 직전에 캐시해 둔
 *   원본 JSON. 비어 있는데 304 가 오면(캐시가 없는데 서버가 304 를 줄 리는 없지만 방어적으로) INVALID_RESPONSE.
 */
fun toFlowState(
    fetch: ReleaseFetchResult,
    currentVersionName: String,
    currentVersionCode: Int,
    cachedJsonForNotModified: String = ""
): UpdateFlowState {
    fun decide(release: ReleaseInfo): UpdateFlowState {
        if (release.tagName.isBlank()) return UpdateFlowState.Failed(UpdateErrorCode.INVALID_RESPONSE, "릴리스 정보를 읽을 수 없어요.")
        val newer = VersionCompare.isNewer(currentVersionName, currentVersionCode, release.versionName, null)
        return if (newer) UpdateFlowState.Available(release) else UpdateFlowState.UpToDate(currentVersionName)
    }
    return when (fetch) {
        is ReleaseFetchResult.Success -> decide(fetch.release)
        ReleaseFetchResult.NotModified -> {
            if (cachedJsonForNotModified.isBlank()) {
                UpdateFlowState.Failed(UpdateErrorCode.INVALID_RESPONSE, "캐시된 릴리스 정보가 없어요. 다시 확인해 주세요.")
            } else {
                decide(ReleaseInfo.fromJson(cachedJsonForNotModified))
            }
        }
        is ReleaseFetchResult.HttpError -> UpdateFlowState.Failed(
            UpdateErrorCode.forHttpStatus(fetch.code), ApkDownloader.httpErrorMessage(fetch.code)
        )
        is ReleaseFetchResult.NetworkError -> UpdateFlowState.Failed(UpdateErrorCode.NETWORK, fetch.message)
    }
}
