package com.personal.padmapper.update

import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * 인증 토큰 없이 공개 GitHub Releases API를 조회한다.
 * (java.net만 사용 — 안드로이드 API 비의존, JVM 단위 테스트에서도 import는 가능하다.
 *  실제 네트워크 호출 자체는 단위 테스트 대상이 아니다.)
 */
object GithubReleaseApi {
    private const val USER_AGENT = "PadMapper-UpdateChecker"

    fun latestReleaseUrl(owner: String, repo: String): String =
        "https://api.github.com/repos/$owner/$repo/releases/latest"

    fun fetchLatestRelease(
        owner: String,
        repo: String,
        connectTimeoutMs: Int = ApkDownloader.CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = ApkDownloader.READ_TIMEOUT_MS
    ): ReleaseFetchResult {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(latestReleaseUrl(owner, repo)).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                // 인증 헤더(Authorization)는 의도적으로 넣지 않는다 — 공개 저장소를 토큰 없이 조회.
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", USER_AGENT)
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                ReleaseFetchResult.Success(ReleaseInfo.fromJson(body))
            } else {
                ReleaseFetchResult.HttpError(code)
            }
        } catch (t: Throwable) {
            val msg = when (t) {
                is UnknownHostException -> "인터넷에 연결돼 있지 않아요. 연결 상태를 확인해 주세요."
                is SocketTimeoutException -> "서버 응답이 없어요 (시간 초과). 잠시 후 다시 시도해 주세요."
                else -> t.message ?: t.javaClass.simpleName
            }
            ReleaseFetchResult.NetworkError(msg)
        } finally {
            conn?.disconnect()
        }
    }
}
