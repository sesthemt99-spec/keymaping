package com.personal.padmapper.update

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * GitHub Releases 자산(APK, 체크섬 파일)을 인증 헤더 없이 내려받는다.
 * 파일 I/O 와 네트워크만 쓰고(java.net/java.io), 안드로이드 API 는 쓰지 않아 순수 JVM 테스트가 가능하다.
 */
object ApkDownloader {
    private const val USER_AGENT = "KeySync-UpdateChecker"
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
     * 순수 함수: 다운로드 중 발생한 예외를 에러 코드로 분류한다(실제 I/O 는 하지 않음 — 단위 테스트
     * 가능). "No space left on device" 류 메시지는 저장 공간 부족으로, 나머지 IOException 은
     * "연결이 끊김"(이어받기로 재시도 가능)으로, 그 외 알려진 네트워크 예외는 네트워크로 분류한다.
     */
    fun classifyIOException(t: Throwable): UpdateErrorCode = when {
        t is UnknownHostException || t is SocketTimeoutException -> UpdateErrorCode.NETWORK
        t is IOException && (t.message?.contains("space", ignoreCase = true) == true ||
            t.message?.contains("용량", ignoreCase = true) == true) -> UpdateErrorCode.STORAGE_FULL
        t is IOException -> UpdateErrorCode.DOWNLOAD_INTERRUPTED
        else -> UpdateErrorCode.UNKNOWN
    }

    /**
     * asset 을 destDir 아래로 내려받는다. onProgress 로 진행 상태를 알려준다.
     * 완성 파일이 이미 있고 크기가 같으면 재다운로드하지 않고 바로 Completed 를 돌려준다.
     *
     * 이어받기: 지난 시도의 `.part` 조각이 남아 있고 asset 의 전체 크기를 알고 있으면(asset.size > 0),
     * `Range: bytes=<이미 받은 크기>-` 헤더로 이어서 받는다. 서버가 범위 요청을 지원하지 않거나
     * (200 으로 전체를 다시 보냄) 이미 받은 크기가 이상하면(416 등) 처음부터 다시 받는다 — 항상
     * 안전한 쪽으로 대체(fallback)한다.
     *
     * 실패 시 임시(.part) 파일은 "연결이 끊김"으로 재시도 가능한 경우에 한해 남겨 두고(이어받기 대비),
     * 그 외(체크섬 불일치 등 신뢰할 수 없는 상태)에는 호출자가 지워야 한다. 반환값은 최종 상태
     * (Completed 또는 Failed)이다.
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
        // 이미 일부 받아 둔 조각이 있고, 전체 크기를 알고 있고, 그 조각이 전체보다 작으면 이어받기를
        // 시도한다. 그 외(전체 크기를 모르거나, 조각이 이미 전체 이상이면) 안전하게 처음부터 다시 받는다.
        val resumeFrom = if (asset.size > 0 && tmpFile.exists() && tmpFile.length() in 1 until asset.size) {
            tmpFile.length()
        } else {
            tmpFile.delete() // 이어받을 수 없는 조각은 미리 정리
            0L
        }

        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(asset.downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                if (resumeFrom > 0L) setRequestProperty("Range", "bytes=$resumeFrom-")
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
            }
            val code = conn.responseCode
            val append = when (code) {
                HttpURLConnection.HTTP_PARTIAL -> true // 206 — 서버가 이어받기를 받아들임
                HttpURLConnection.HTTP_OK -> false // 200 — 서버가 범위 요청을 무시하고 전체를 다시 보냄
                else -> {
                    // 416(Range Not Satisfiable) 등 — 이어받기를 포기하고 조각을 지운 뒤 실패 처리.
                    // 호출자가 재시도하면 resumeFrom=0 으로 처음부터 다시 받게 된다.
                    tmpFile.delete()
                    val failed = DownloadState.Failed(httpErrorMessage(code), UpdateErrorCode.forHttpStatus(code))
                    onProgress(failed)
                    return failed
                }
            }
            if (!append) tmpFile.delete() // 200 으로 전체가 다시 온 경우, 이전 조각을 버리고 새로 받는다
            val alreadyRead = if (append) resumeFrom else 0L
            val total = if (asset.size > 0) asset.size else (alreadyRead + conn.contentLengthLong)
            var read = alreadyRead
            conn.inputStream.use { input ->
                java.io.FileOutputStream(tmpFile, append).use { output ->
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
            val errCode = classifyIOException(t)
            // 네트워크 불안정/연결 끊김은 다음 시도에서 이어받을 수 있도록 .part 를 남긴다.
            // 저장 공간 부족만은 예외 — 공간을 비우기 전까지는 다시 받아도 또 실패할 뿐이고,
            // 쓰다 만 .part 자체가 디스크를 더 차지하고 있을 이유가 없어 바로 지운다.
            if (errCode == UpdateErrorCode.STORAGE_FULL) tmpFile.delete()
            val failed = DownloadState.Failed(networkErrorMessage(t), errCode)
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
