package com.personal.padmapper.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionCompareTest {

    @Test fun partsStripsLeadingV() {
        assertEquals(listOf(1, 7, 0), VersionCompare.parts("v1.7.0"))
        assertEquals(listOf(1, 7, 0), VersionCompare.parts("V1.7.0"))
        assertEquals(listOf(1, 7, 0), VersionCompare.parts("1.7.0"))
    }

    @Test fun partsIgnoresPrereleaseAndBuildMetadata() {
        assertEquals(listOf(1, 7, 0), VersionCompare.parts("1.7.0-rc1"))
        assertEquals(listOf(1, 7, 0), VersionCompare.parts("1.7.0+build42"))
    }

    @Test fun partsOfBlankIsZero() {
        assertEquals(listOf(0), VersionCompare.parts(""))
        assertEquals(listOf(0), VersionCompare.parts("v"))
    }

    @Test fun compareNewerPatch() {
        assertTrue(VersionCompare.compare("1.7.1", "1.7.0") > 0)
    }

    @Test fun compareNewerMinor() {
        assertTrue(VersionCompare.compare("1.8.0", "1.7.9") > 0)
    }

    @Test fun compareNewerMajor() {
        assertTrue(VersionCompare.compare("2.0.0", "1.99.99") > 0)
    }

    @Test fun compareEqual() {
        assertEquals(0, VersionCompare.compare("1.7.0", "v1.7.0"))
    }

    @Test fun compareShorterVersionTreatsMissingPartsAsZero() {
        // "1.7" == "1.7.0"
        assertEquals(0, VersionCompare.compare("1.7", "1.7.0"))
        assertTrue(VersionCompare.compare("1.7.1", "1.7") > 0)
    }

    @Test fun isNewerBasic() {
        assertTrue(VersionCompare.isNewer(current = "1.6", candidate = "v1.7.0"))
        assertFalse(VersionCompare.isNewer(current = "1.7.0", candidate = "v1.7.0"))
        assertFalse(VersionCompare.isNewer(current = "1.7.0", candidate = "v1.6.9"))
    }

    @Test fun isNewerWithVersionCodeTieBreaker() {
        // 버전 이름이 같으면 versionCode 로 한 번 더 가른다
        assertTrue(VersionCompare.isNewer("1.7.0", 8, "1.7.0", 9))
        assertFalse(VersionCompare.isNewer("1.7.0", 9, "1.7.0", 8))
        // 후보 versionCode 를 모르면(null) 이름만으로 판단 — 이름이 같으면 "더 새 버전 아님"
        assertFalse(VersionCompare.isNewer("1.7.0", 8, "1.7.0", null))
    }

    @Test fun isNewerVersionNameTakesPriorityOverVersionCode() {
        // 이름이 더 높으면 versionCode 와 무관하게 새 버전
        assertTrue(VersionCompare.isNewer("1.7.0", 100, "1.8.0", 1))
    }
}
