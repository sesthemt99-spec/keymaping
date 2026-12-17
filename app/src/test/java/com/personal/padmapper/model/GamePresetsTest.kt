package com.personal.padmapper.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamePresetsTest {

    @Test fun hasOnceHumanAndDiablo4Presets() {
        val titles = GamePresets.all.map { it.title }
        assertTrue(titles.any { it.contains("원스휴먼") })
        assertTrue(titles.any { it.contains("디아블로") })
        assertEquals(2, GamePresets.all.size)
    }

    @Test fun everyPresetHasTagsAndNotesAndAtLeastOneControl() {
        for (p in GamePresets.all) {
            assertTrue("${p.title} 태그가 비어있음", p.tags.isNotEmpty())
            assertTrue("${p.title} 설명 메모가 비어있음", p.notes.isNotBlank())
            val lay = p.build()
            assertTrue("${p.title} 컨트롤이 비어있음", lay.controls.isNotEmpty())
        }
    }

    @Test fun everyPresetIncludesRepeatAndToggleMacroExamples() {
        for (p in GamePresets.all) {
            val macros = p.build().controls.filter { it.type == CType.MACRO }
            assertTrue("${p.title}: REPEAT 매크로 예시가 없음", macros.any { it.macroMode == MacroModeKind.REPEAT })
            assertTrue("${p.title}: TOGGLE 매크로 예시가 없음", macros.any { it.macroMode == MacroModeKind.TOGGLE })
            // 매크로는 최소 한 지점 이상 누를 좌표가 있어야 실제로 동작한다
            macros.forEach { assertTrue(it.steps.isNotEmpty()) }
        }
    }

    @Test fun buildReturnsFreshControlsEachTime_originalIsProtected() {
        val preset = GamePresets.all.first()
        val a = preset.build()
        val originalCount = a.controls.size

        // a 를 완전히 비우고 망가뜨려도, 다시 build() 하면 원본 그대로의 컨트롤 수가 나와야 한다
        a.controls.first().key = 999_999
        a.controls.clear()
        val b = preset.build()
        assertNotEquals("매번 같은 리스트 인스턴스를 돌려주면 안 됨 (원본 보호)",
            System.identityHashCode(a.controls), System.identityHashCode(b.controls))
        assertEquals(originalCount, b.controls.size)
    }

    @Test fun toProfileCreatesIndependentCopyWithNotesAndTags() {
        val preset = GamePresets.byKey("once_human")
        assertNotNull(preset)
        val pr = GamePresets.toProfile(preset!!)
        assertEquals(preset.title, pr.name)
        assertEquals(preset.tags, pr.tags)
        assertEquals(preset.notes, pr.notes)
        assertTrue(pr.layouts["*"]!!.controls.isNotEmpty())

        // 두 번 만들면 서로 다른 id 를 가진 완전히 다른 사본이어야 한다
        val pr2 = GamePresets.toProfile(preset)
        assertNotEquals(pr.id, pr2.id)
        pr.layouts["*"]!!.controls.clear()
        assertTrue("프로필을 고쳐도 다른 사본/원본에 영향이 없어야 함", pr2.layouts["*"]!!.controls.isNotEmpty())
    }

    @Test fun byKeyReturnsNullForUnknownKey() {
        assertEquals(null, GamePresets.byKey("no_such_preset"))
    }
}
