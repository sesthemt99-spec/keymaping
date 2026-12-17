package com.personal.padmapper.update

/** GitHub Releases API 조회 결과 (네트워크 실패/Rate Limit 도 명확한 상태로 표현) */
sealed class ReleaseFetchResult {
    data class Success(val release: ReleaseInfo) : ReleaseFetchResult()
    /** 403(Rate Limit), 404(릴리스 없음), 5xx 등 HTTP 오류 */
    data class HttpError(val code: Int) : ReleaseFetchResult()
    /** DNS 실패, 타임아웃, 기타 IOException 등 */
    data class NetworkError(val message: String) : ReleaseFetchResult()
}

/** 현재 설치된 버전과 비교한 뒤의 최종 판단 결과 (UI가 바로 쓰는 상태) */
sealed class UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Available(val release: ReleaseInfo) : UpdateCheckResult()
    data class Error(val message: String, val httpCode: Int? = null) : UpdateCheckResult()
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
    data class Failed(val message: String) : DownloadState()
}
