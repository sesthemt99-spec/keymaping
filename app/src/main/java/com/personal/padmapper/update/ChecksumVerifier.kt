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

/** [ChecksumVerifier] 의 판정 결과 — "검증 통과 전에는 절대 설치하지 않는다"는 원칙의 계약. */
sealed class ChecksumOutcome {
    object Verified : ChecksumOutcome()
    data class Rejected(val reason: String) : ChecksumOutcome()
}

/**
 * 순수 함수: 체크섬 비교 결과(이미 계산된 값)만 보고 설치 가능 여부를 판단한다.
 * **기대 체크섬이 없는 경우(`expected == null`)도 반드시 거부한다** — 체크섬 자산/릴리스 설명에
 * 체크섬이 없다고 해서 검증을 건너뛰고 설치를 허용하면 안 된다("`.sha256` 검증 통과 전에는
 * 설치 인텐트를 절대 호출하지 않는다"는 요구사항의 핵심).
 */
fun evaluateChecksum(expected: String?, matches: Boolean): ChecksumOutcome = when {
    expected == null -> ChecksumOutcome.Rejected(
        "이 릴리스에는 체크섬(.sha256) 정보가 없어서 안전하게 설치할 수 없어요. 릴리스 담당자에게 체크섬 파일 업로드를 요청해 주세요."
    )
    !matches -> ChecksumOutcome.Rejected(
        "체크섬이 일치하지 않아 다운로드 파일을 삭제했어요. 다시 시도해 주세요."
    )
    else -> ChecksumOutcome.Verified
}
