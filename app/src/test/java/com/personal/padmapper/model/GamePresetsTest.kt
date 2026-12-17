package com.personal.padmapper.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamePresetsTest {

    @Test fun hasOnceHumanAndDiablo4AndPetitPlanetPresets() {
        val titles = GamePresets.all.map { it.title }
        assertTrue(titles.any { it.contains("원스휴먼") })
        assertTrue(titles.any { it.contains("디아블로") })
        assertTrue(titles.any { it.contains("쁘띠 플래닛") })
        assertEquals(3, GamePresets.all.size)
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
        // 쁘띠 플래닛은 타이밍이 중요한 농사/낚시/채집·회전 조작 위주라 의도적으로 매크로가 없다 — 따로 검증한다
        for (p in GamePresets.all.filter { it.key != "petit_planet" }) {
            val macros = p.build().controls.filter { it.type == CType.MACRO }
            assertTrue("${p.title}: REPEAT 매크로 예시가 없음", macros.any { it.macroMode == MacroModeKind.REPEAT })
            assertTrue("${p.title}: TOGGLE 매크로 예시가 없음", macros.any { it.macroMode == MacroModeKind.TOGGLE })
            // 매크로는 최소 한 지점 이상 누를 좌표가 있어야 실제로 동작한다
            macros.forEach { assertTrue(it.steps.isNotEmpty()) }
        }
    }

    @Test fun petitPlanetHasNoMacrosByDesign() {
        val preset = GamePresets.byKey("petit_planet")
        assertNotNull(preset)
        val macros = preset!!.build().controls.filter { it.type == CType.MACRO }
        assertTrue("쁘띠 플래닛은 타이밍 조작을 방해하지 않도록 매크로가 없어야 함", macros.isEmpty())
    }

    @Test fun petitPlanetKeyBindingsDoNotConflictWithGlobalShortcuts() {
        // 전역 기본 단축키: 매핑 ON/OFF(패드 홈=316, F12=88), 오버레이 숨기기(F11=87), 마우스 조준 전환(`=41)
        val reserved = setOf(316, 88, 87, 41)
        val preset = GamePresets.byKey("petit_planet")
        assertNotNull(preset)
        val keys = preset!!.build().controls.flatMap { listOf(it.key, it.key2) }.filter { it != 0 }
        keys.forEach { k ->
            assertTrue("쁘띠 플래닛 키 바인딩($k)이 전역 단축키와 겹침", k !in reserved)
        }
    }

    @Test fun petitPlanetHasExpectedControlScheme() {
        val lay = GamePresets.byKey("petit_planet")!!.build()
        fun hasKey(k: Int) = lay.controls.any { it.key == k || it.key2 == k }
        assertTrue("WASD 이동 스틱 없음", lay.controls.any { it.type == CType.STICK && it.source == Src.WASD })
        assertTrue("Shift(대시/스프린트) 없음", hasKey(42))
        assertTrue("Space(점프/건너기) 없음", hasKey(57))
        assertTrue("M1 좌클릭(주 도구 액션) 없음", hasKey(272))
        assertTrue("F(상호작용/줍기/대화) 없음", hasKey(33))
        assertTrue("Tab(도구 휠) 없음", hasKey(15))
        assertTrue("T(정밀 모드 전환) 없음", hasKey(20))
        assertTrue("Q(회전 반시계) 없음", hasKey(16))
        assertTrue("E(회전 시계) 없음", hasKey(18))
        assertTrue("=(줌 인) 없음", hasKey(13))
        assertTrue("-(줌 아웃) 없음", hasKey(12))
        assertTrue("J(임무 노트) 없음", hasKey(36))
        assertTrue("Esc(메뉴/나가기) 없음", hasKey(1))
        assertTrue("시점/마우스 AIM 컨트롤 없음", lay.controls.any { it.type == CType.AIM })
    }

    @Test fun onceHumanKeyBindingsDoNotConflictWithGlobalShortcuts() {
        // 전역 기본 단축키: 매핑 ON/OFF(패드 홈=316, F12=88), 오버레이 숨기기(F11=87), 마우스 조준 전환(`=41)
        val reserved = setOf(316, 88, 87, 41)
        val preset = GamePresets.byKey("once_human")
        assertNotNull(preset)
        val keys = preset!!.build().controls.flatMap { listOf(it.key, it.key2) }.filter { it != 0 }
        keys.forEach { k ->
            assertTrue("원스휴먼 키 바인딩($k)이 전역 단축키와 겹침", k !in reserved)
        }
    }

    @Test fun onceHumanHasNoDuplicateKeyBindingsAcrossDifferentControls() {
        // 같은 컨트롤 안에서 key/key2 가 같은 건 괜찮지만(같은 버튼의 대체 입력), 서로 다른
        // 컨트롤이 같은 key 또는 같은 key2 를 쓰면 입력 하나로 두 버튼이 동시에 눌리게 된다.
        val controls = GamePresets.byKey("once_human")!!.build().controls
        val keys = controls.map { it.key }.filter { it != 0 }
        val key2s = controls.map { it.key2 }.filter { it != 0 }
        assertEquals("같은 key(게임패드 코드)를 쓰는 서로 다른 컨트롤이 있음", keys.size, keys.distinct().size)
        assertEquals("같은 key2(키보드/마우스 코드)를 쓰는 서로 다른 컨트롤이 있음", key2s.size, key2s.distinct().size)
    }

    @Test fun onceHumanHasExpandedControlScheme() {
        val lay = GamePresets.byKey("once_human")!!.build()
        fun hasKey(k: Int) = lay.controls.any { it.key == k || it.key2 == k }
        // 이동/자세
        assertTrue("WASD 이동 스틱 없음", lay.controls.any { it.type == CType.STICK && it.source == Src.WASD })
        assertTrue("Space(점프) 없음", hasKey(57))
        assertTrue("Shift(질주) 없음", hasKey(42))
        assertTrue("C(웅크리기) 없음", hasKey(46))
        assertTrue("Z(엎드리기) 없음", hasKey(44))
        assertTrue("왼쪽 Alt(회피/구르기) 없음", hasKey(56))
        // 전투/무기
        assertTrue("마우스 좌클릭(사격) 없음", hasKey(272))
        assertTrue("마우스 우클릭(조준) 없음", hasKey(273))
        assertTrue("R(재장전) 없음", hasKey(19))
        assertTrue("1(주무기 1) 없음", hasKey(2))
        assertTrue("2(주무기 2) 없음", hasKey(3))
        assertTrue("3(근접무기) 없음", hasKey(4))
        assertTrue("4(회복약/활성제) 없음", hasKey(5))
        assertTrue("G(전술 아이템/투척물) 없음", hasKey(34))
        assertTrue("Q(크래들 특수 스킬) 없음", hasKey(16))
        // 상호작용/탐험
        assertTrue("F(상호작용/루팅) 없음", hasKey(33))
        assertTrue("Tab(스캔) 없음", hasKey(15))
        assertTrue("V(탈것 호출) 없음", hasKey(47))
        assertTrue("마우스 휠 클릭(빠른 메뉴/무기 휠) 없음", hasKey(274))
        // UI/메뉴
        assertTrue("I(인벤토리/배낭) 없음", hasKey(23))
        assertTrue("M(지도) 없음", hasKey(50))
        assertTrue("J(퀘스트/임무) 없음", hasKey(36))
        assertTrue("B(건설/빌드 모드) 없음", hasKey(48))
        assertTrue("Esc(설정/메뉴) 없음", hasKey(1))
        assertTrue("시점/마우스 AIM 컨트롤 없음", lay.controls.any { it.type == CType.AIM })
    }

    @Test fun petitPlanetNotesMentionTargetDeviceAndBackupGuidance() {
        val preset = GamePresets.byKey("petit_planet")
        assertNotNull(preset)
        val n = preset!!.notes
        assertTrue("대상 기기(Y700) 안내가 없음", n.contains("Y700"))
        assertTrue("해상도(3040×1904) 안내가 없음", n.contains("3040"))
        assertTrue("배치 편집기 미세 조정 안내가 없음", n.contains("배치 편집기"))
        assertTrue("백업 안내가 없음", n.contains("백업"))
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
