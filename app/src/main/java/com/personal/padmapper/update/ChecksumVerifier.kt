package com.personal.padmapper.update

import java.io.File
import java.security.MessageDigest

/** 다운로드한 APK 파일의 SHA-256 체크섬을 계산/검증한다. 순수 JVM API만 사용(안드로이드 비의존). */
object ChecksumVerifier {

    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * `sha256sum` 출력 형식("<64자리 해시>  파일명") 이나 해시만 단독으로 있는 텍스트,
     * 또는 릴리스 설명문처럼 다른 글도 섞여 있는 텍스트 어디서든 첫 번째 64자리 16진수를 뽑는다.
     */
    fun parseChecksumText(text: String): String? =
        Regex("\\b([0-9a-fA-F]{64})\\b").find(text)?.groupValues?.get(1)?.lowercase()

    fun matches(file: File, expectedHex: String): Boolean {
        val expected = expectedHex.trim().lowercase()
        if (expected.length != 64) return false
        return sha256(file).equals(expected, ignoreCase = true)
    }
}
