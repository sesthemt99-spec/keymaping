package com.personal.padmapper.update

import java.io.File
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * GitHub Releases 자산(APK, 체크섬 파일)을 인증 헤더 없이 내려받는다.
 * 파일 I/O 와 네트워크만 쓰고(java.net/java.io), 안드로이드 API 는 쓰지 않아 순수 JVM 테스트가 가능하다.
 */
object ApkDownloader {
    private const val USER_AGENT = "PadMapper-UpdateChecker"
    const val CONNECT_TIMEOUT_MS = 15_000
    const val READ_TIMEOUT_MS = 15_000

    /** 다운로드 파일 이름에 안전하지 않은 문자를 치환한다 (경로 조작 방지 포함) */
    fun sanitizedName(asset: ReleaseAsset): String =
        asset.name.ifBlank { "update.apk" }.replace(Regex("[^A-Za-z0-9._-]"), "_")

    /** 이미 같은 이름/크기로 완전히 받아둔 파일이 있는지 (중복 다운로드 방지) */
    fun isAlreadyDownloaded(file: File, expectedSize: Long): Boolean =
        expectedSize > 0L && file.exists() && file.length() == expectedSize

    fun httpErrorMessage(code: Int): String = when (code) {
        403 -> "GitHub API 요청 한도를 초과했어요 (403 Rate Limit). 잠시 후 다시 시도해 주세요."
        429 -> "요청이 너무 많아요 (429). 잠시 후 다시 시도해 주세요."
        404 -> "다운로드할 파일을 찾지 못했어요 (404)."
        in 500..599 -> "GitHub 서버에 일시적인 문제가 있어요 ($code). 잠시 후 다시 시도해 주세요."
        else -> "다운로드에 실패했어요 (HTTP $code)."
    }

    fun networkErrorMessage(t: Throwable): String = when (t) {
        is UnknownHostException -> "인터넷에 연결돼 있지 않아요. 연결 상태를 확인해 주세요."
        is SocketTimeoutException -> "서버 응답이 없어요 (시간 초과). 잠시 후 다시 시도해 주세요."
        else -> "다운로드 중 오류가 발생했어요: ${t.message ?: t.javaClass.simpleName}"
    }

    /**
     * asset 을 destDir 아래로 내려받는다. onProgress 로 진행 상태를 알려준다.
     * 완성 파일이 이미 있고 크기가 같으면 재다운로드하지 않고 바로 Completed 를 돌려준다.
     * 실패 시 임시(.part) 파일은 정리한다. 반환값은 최종 상태(Completed 또는 Failed)이다.
     */
    fun download(asset: ReleaseAsset, destDir: File, onProgress: (DownloadState) -> Unit): DownloadState {
        destDir.mkdirs()
        val finalFile = File(destDir, sanitizedName(asset))
        if (isAlreadyDownloaded(finalFile, asset.size)) {
            val done = DownloadState.Completed(finalFile.absolutePath)
            onProgress(done)
            return done
        }
        val tmpFile = File(destDir, sanitizedName(asset) + ".part")
        tmpFile.delete() // 이전에 실패하고 남은 임시 파일 정리

        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(asset.downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
            }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                val failed = DownloadState.Failed(httpErrorMessage(code))
                onProgress(failed)
                return failed
            }
            val total = if (asset.size > 0) asset.size else conn.contentLengthLong
            var read = 0L
            conn.inputStream.use { input ->
                tmpFile.outputStream().use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        read += n
                        onProgress(DownloadState.Progress(read, total))
                    }
                }
            }
            finalFile.delete()
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }
            val done = DownloadState.Completed(finalFile.absolutePath)
            onProgress(done)
            done
        } catch (t: Throwable) {
            tmpFile.delete()
            val failed = DownloadState.Failed(networkErrorMessage(t))
            onProgress(failed)
            failed
        } finally {
            conn?.disconnect()
        }
    }

    /** 체크섬 파일처럼 작은 텍스트 자산을 내려받는다. 실패하면 null (체크섬 없이 진행할 수 있도록). */
    fun fetchTextQuiet(url: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) null
            else conn.inputStream.bufferedReader().use { it.readText() }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
