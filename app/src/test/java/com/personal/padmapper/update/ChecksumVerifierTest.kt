package com.personal.padmapper.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.MessageDigest

class ChecksumVerifierTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test fun sha256MatchesKnownDigest() {
        val file = tmp.newFile("a.apk")
        val content = "hello padmapper".toByteArray()
        file.writeBytes(content)
        assertEquals(sha256Hex(content), ChecksumVerifier.sha256(file))
    }

    @Test fun matchesReturnsTrueForCorrectChecksum() {
        val file = tmp.newFile("b.apk")
        val content = ByteArray(50_000) { (it % 251).toByte() } // 버퍼 크기(8KB)보다 큰 파일로 청크 읽기 검증
        file.writeBytes(content)
        val expected = sha256Hex(content)
        assertTrue(ChecksumVerifier.matches(file, expected))
        assertTrue(ChecksumVerifier.matches(file, expected.uppercase())) // 대소문자 무관
    }

    @Test fun matchesReturnsFalseForWrongChecksum() {
        val file = tmp.newFile("c.apk")
        file.writeBytes("real content".toByteArray())
        val wrong = "0".repeat(64)
        assertFalse(ChecksumVerifier.matches(file, wrong))
    }

    @Test fun matchesRejectsMalformedExpectedHash() {
        val file = tmp.newFile("d.apk")
        file.writeBytes("x".toByteArray())
        assertFalse(ChecksumVerifier.matches(file, "not-a-hash"))
    }

    @Test fun parsesSha256sumStyleOutput() {
        val hash = "a".repeat(64)
        val text = "$hash  padmapper-v1.8.0.apk\n"
        assertEquals(hash, ChecksumVerifier.parseChecksumText(text))
    }

    @Test fun parsesHashEmbeddedInReleaseNotes() {
        val hash = "b".repeat(64)
        val text = "이번 릴리스는 자동 업데이트를 지원해요.\n\nSHA-256: $hash\n\n감사합니다."
        assertEquals(hash, ChecksumVerifier.parseChecksumText(text))
    }

    @Test fun parseChecksumTextReturnsNullWhenAbsent() {
        assertNull(ChecksumVerifier.parseChecksumText("체크섬 정보가 없는 평범한 릴리스 노트입니다."))
    }

    @Test fun parseChecksumTextIgnoresTooShortHexSequence() {
        assertNull(ChecksumVerifier.parseChecksumText("커밋 abc123def456 정도의 짧은 해시는 무시해야 함"))
    }

    // ───────────────────── evaluateChecksum: 검증 통과 전 설치 금지 원칙 ─────────────────────

    @Test fun evaluateChecksumVerifiedWhenExpectedExistsAndMatches() {
        assertEquals(ChecksumOutcome.Verified, evaluateChecksum(expected = "a".repeat(64), matches = true))
    }

    @Test fun evaluateChecksumRejectedWhenMismatched() {
        val outcome = evaluateChecksum(expected = "a".repeat(64), matches = false)
        assertTrue(outcome is ChecksumOutcome.Rejected)
    }

    @Test fun evaluateChecksumRejectedWhenExpectedIsMissing_neverSilentlyAllowsInstall() {
        // 핵심 요구사항: 체크섬 자산/설명 어디에도 체크섬이 없으면(expected == null) "검증 없이 통과"가
        // 아니라 반드시 거부해야 한다 — 설치 인텐트를 호출하기 전 마지막 방어선이다.
        val outcome = evaluateChecksum(expected = null, matches = true) // matches 값 자체가 무의미해야 함
        assertTrue("체크섬이 없으면 matches 값과 무관하게 항상 Rejected 여야 한다", outcome is ChecksumOutcome.Rejected)
    }
}
