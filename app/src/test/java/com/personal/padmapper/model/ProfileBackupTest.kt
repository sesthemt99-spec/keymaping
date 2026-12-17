package com.personal.padmapper.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileBackupTest {

    private fun sampleProfiles(): List<Profile> {
        val p1 = Profile(id = "a", name = "FPS", pkg = "com.example.fps", deadzone = 0.2f)
        p1.layouts["*"] = Layout(controls = mutableListOf(Control(type = CType.TAP, key = 304)))
        val p2 = Profile(id = "b", name = "원스휴먼 사본")
        p2.notes = "메모"
        p2.tags = mutableListOf("오픈월드")
        p2.layouts["*"] = GamePresets.byKey("once_human")!!.build()
        return listOf(p1, p2)
    }

    @Test fun exportThenParseRoundTripsAllProfiles() {
        val profiles = sampleProfiles()
        val json = ProfileBackup.export(profiles, 1_700_000_000_000L)
        val back = ProfileBackup.parse(json)
        assertEquals(2, back!!.size)
        assertEquals("FPS", back[0].name)
        assertEquals("com.example.fps", back[0].pkg)
        assertEquals(0.2f, back[0].deadzone, 1e-6f)
        assertEquals("원스휴먼 사본", back[1].name)
        assertEquals("메모", back[1].notes)
        assertEquals(listOf("오픈월드"), back[1].tags)
        assertTrue(back[1].layouts["*"]!!.controls.isNotEmpty())
    }

    @Test fun parseReturnsNullForUnrelatedJson() {
        assertNull(ProfileBackup.parse("""{"hello":"world"}"""))
    }

    @Test fun parseReturnsNullForGarbageText() {
        assertNull(ProfileBackup.parse("이건 JSON 이 아니에요"))
    }

    @Test fun parseSkipsMalformedEntriesButKeepsGoodOnes() {
        val good = Profile(id = "a", name = "좋은 프로필").toJson()
        val json = """{"padmapperBackup":1,"profiles":[$good, {"no_id_field": true}]}"""
        val back = ProfileBackup.parse(json)
        // id 가 없는 두 번째 항목은 건너뛰고, 첫 번째는 살아남아야 한다
        assertEquals(1, back!!.size)
        assertEquals("좋은 프로필", back[0].name)
    }

    @Test fun parseReturnsEmptyListWhenProfilesArrayIsEmpty() {
        val back = ProfileBackup.parse("""{"padmapperBackup":1,"profiles":[]}""")
        assertEquals(0, back!!.size)
    }
}
