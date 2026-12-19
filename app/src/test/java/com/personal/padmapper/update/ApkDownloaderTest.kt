package com.personal.padmapper.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ApkDownloaderTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun asset(name: String, size: Long = 100L) =
        ReleaseAsset(name = name, downloadUrl = "https://example.invalid/$name", size = size)

    @Test fun sanitizedNameKeepsSafeCharacters() {
        assertEquals("padmapper-v1.8.0.apk", ApkDownloader.sanitizedName(asset("padmapper-v1.8.0.apk")))
    }

    @Test fun sanitizedNameStripsPathTraversalAndUnsafeChars() {
        val sanitized = ApkDownloader.sanitizedName(asset("../../etc/passwd"))
        assertFalse("경로 구분자가 남아있으면 안 됨", sanitized.contains("/"))
        assertEquals(".._.._etc_passwd", sanitized)
        assertEquals("app_name_.apk", ApkDownloader.sanitizedName(asset("app name!.apk")))
    }

    @Test fun sanitizedNameFallsBackWhenBlank() {
        assertEquals("update.apk", ApkDownloader.sanitizedName(asset("")))
    }

    @Test fun isAlreadyDownloadedTrueWhenSizeMatches() {
        val f = tmp.newFile("existing.apk")
        f.writeBytes(ByteArray(2048))
        assertTrue(ApkDownloader.isAlreadyDownloaded(f, 2048L))
    }

    @Test fun isAlreadyDownloadedFalseWhenSizeDiffers() {
        val f = tmp.newFile("partial.apk")
        f.writeBytes(ByteArray(10))
        assertFalse(ApkDownloader.isAlreadyDownloaded(f, 2048L))
    }

    @Test fun isAlreadyDownloadedFalseWhenFileMissing() {
        val f = tmp.root.resolve("missing.apk")
        assertFalse(ApkDownloader.isAlreadyDownloaded(f, 100L))
    }

    @Test fun isAlreadyDownloadedFalseWhenExpectedSizeUnknown() {
        // 서버가 크기를 안 줘서 0/음수인 경우, "이미 받음"으로 섣불리 판단하지 않는다 (항상 재검증)
        val f = tmp.newFile("x.apk")
        f.writeBytes(ByteArray(10))
        assertFalse(ApkDownloader.isAlreadyDownloaded(f, 0L))
    }

    @Test fun httpErrorMessagesAreDistinctAndMentionCode() {
        assertTrue(ApkDownloader.httpErrorMessage(403).contains("403"))
        assertTrue(ApkDownloader.httpErrorMessage(429).contains("429"))
        assertTrue(ApkDownloader.httpErrorMessage(404).contains("404"))
        assertTrue(ApkDownloader.httpErrorMessage(500).contains("500"))
        assertTrue(ApkDownloader.httpErrorMessage(418).contains("418"))
    }

    @Test fun networkErrorMessagesDescribeCommonFailures() {
        assertTrue(ApkDownloader.networkErrorMessage(UnknownHostException()).contains("인터넷"))
        assertTrue(ApkDownloader.networkErrorMessage(SocketTimeoutException()).contains("시간 초과"))
        assertTrue(ApkDownloader.networkErrorMessage(RuntimeException("boom")).contains("boom"))
    }

    // ───────────────────────────── classifyIOException ─────────────────────────────

    @Test fun classifiesUnknownHostAndTimeoutAsNetwork() {
        assertEquals(UpdateErrorCode.NETWORK, ApkDownloader.classifyIOException(UnknownHostException()))
        assertEquals(UpdateErrorCode.NETWORK, ApkDownloader.classifyIOException(SocketTimeoutException()))
    }

    @Test fun classifiesOutOfSpaceIOExceptionAsStorageFull() {
        val t = java.io.IOException("No space left on device")
        assertEquals(UpdateErrorCode.STORAGE_FULL, ApkDownloader.classifyIOException(t))
    }

    @Test fun classifiesKoreanOutOfSpaceMessageAsStorageFull() {
        val t = java.io.IOException("저장 용량이 부족합니다")
        assertEquals(UpdateErrorCode.STORAGE_FULL, ApkDownloader.classifyIOException(t))
    }

    @Test fun classifiesOtherIOExceptionAsDownloadInterrupted() {
        val t = java.io.IOException("Connection reset")
        assertEquals(UpdateErrorCode.DOWNLOAD_INTERRUPTED, ApkDownloader.classifyIOException(t))
    }

    @Test fun classifiesNonIOExceptionAsUnknown() {
        assertEquals(UpdateErrorCode.UNKNOWN, ApkDownloader.classifyIOException(RuntimeException("boom")))
    }
}
