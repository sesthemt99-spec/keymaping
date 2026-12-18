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
        // 쁘띠 플래닛(v2)은 낚시 연타 보조용 REPEAT 매크로 한 종류만 의도적으로 넣었다(TOGGLE은 없음) — 따로 검증한다
        for (p in GamePresets.all.filter { it.key != "petit_planet" }) {
            val macros = p.build().controls.filter { it.type == CType.MACRO }
            assertTrue("${p.title}: REPEAT 매크로 예시가 없음", macros.any { it.macroMode == MacroModeKind.REPEAT })
            assertTrue("${p.title}: TOGGLE 매크로 예시가 없음", macros.any { it.macroMode == MacroModeKind.TOGGLE })
            // 매크로는 최소 한 지점 이상 누를 좌표가 있어야 실제로 동작한다
            macros.forEach { assertTrue(it.steps.isNotEmpty()) }
        }
    }

    @Test fun petitPlanetHasExactlyOneFishingRepeatMacroAndNoToggle() {
        // v2: 농사/낚시/채집·회전 타이밍을 방해하지 않도록 TOGGLE은 여전히 넣지 않고, 낚시 연속
        // 당기기를 돕는 REPEAT 매크로 한 개만 예시로 추가했다.
        val preset = GamePresets.byKey("petit_planet")
        assertNotNull(preset)
        val macros = preset!!.build().controls.filter { it.type == CType.MACRO }
        assertTrue("TOGGLE 매크로가 있으면 안 됨(의도적으로 제외)", macros.none { it.macroMode == MacroModeKind.TOGGLE })
        val repeats = macros.filter { it.macroMode == MacroModeKind.REPEAT }
        assertEquals("낚시 연타 보조 REPEAT 매크로가 정확히 1개여야 함", 1, repeats.size)
        repeats.forEach { assertTrue("매크로에 누를 좌표가 없음", it.steps.isNotEmpty()) }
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
        // 우측 하단 액션 클러스터 (A/SPC, L3/SHF, Y/T, Z/E, RB/F, RT/M1) — 그대로 유지
        assertTrue("Shift(대시/스프린트, L3/SHF) 없음", hasKey(42))
        assertTrue("Space(점프/건너기, A/SPC) 없음", hasKey(57))
        assertTrue("M1 좌클릭(도구 사용/캐스팅, RT/M1) 없음", hasKey(272))
        assertTrue("F(상호작용/줍기/대화, RB/F) 없음", hasKey(33))
        assertTrue("T(정밀 모드 전환, Y/T) 없음", hasKey(20))
        assertTrue("E(회전 시계, Z/E) 없음", hasKey(18))
        // 우측 도구/휠(LB/TAB, 줌 +/-) · SEL/ESC(가방) · STA/J(퀘스트)
        assertTrue("Tab(도구 휠, LB/TAB) 없음", hasKey(15))
        assertTrue("=(줌 인, +) 없음", hasKey(13))
        assertTrue("-(줌 아웃, -) 없음", hasKey(12))
        assertTrue("Esc(가방, SEL/ESC) 없음", hasKey(1))
        assertTrue("J(퀘스트, STA/J) 없음", hasKey(36))
        // C/Q(회전 반시계) — 분리됐지만 키 바인딩 자체는 유지
        assertTrue("Q(회전 반시계, C/Q) 없음", hasKey(16))
        // 낚시 전용 추가 키
        assertTrue("G(입질 포착/당기기 보조, B/G) 없음", hasKey(34))
        assertTrue("V(낚시 연타 보조 REPEAT 매크로) 없음", hasKey(47))
        assertTrue("시점/마우스 AIM 컨트롤 없음", lay.controls.any { it.type == CType.AIM })
    }

    @Test fun petitPlanetCQRotationIsSeparatedFromCenterPopupAndActionCluster() {
        // C/Q(반시계 회전)는 화면 중앙의 '줍기' 팝업 및 액션 클러스터 본진과 겹치지 않도록
        // 화면 오른쪽 가장자리(x >= 0.9)로 분리돼 있어야 한다.
        val lay = GamePresets.byKey("petit_planet")!!.build()
        val ccw = lay.controls.first { it.key == 306 && it.key2 == 16 }
        assertTrue("C/Q 가 여전히 화면 중앙/액션 클러스터 쪽에 남아있음 (x=${ccw.x})", ccw.x >= 0.9f)
        // 시계 방향 회전(Z/E)과는 분명히 다른 자리여야 한다(겹치면 안 됨)
        val cw = lay.controls.first { it.key == 309 && it.key2 == 18 }
        assertTrue("C/Q 와 Z/E 가 너무 가까움", kotlin.math.hypot((ccw.x - cw.x).toDouble(), (ccw.y - cw.y).toDouble()) > 0.1)
    }

    @Test fun petitPlanetHasNoDuplicateKeyBindingsAcrossDifferentControls() {
        // onceHuman 과 같은 기준: 같은 컨트롤 안의 key/key2 중복은 괜찮지만, 서로 다른 컨트롤이
        // 같은 key 또는 같은 key2 를 쓰면 입력 하나로 두 버튼이 동시에 눌리게 된다.
        val controls = GamePresets.byKey("petit_planet")!!.build().controls
        val keys = controls.map { it.key }.filter { it != 0 }
        val key2s = controls.map { it.key2 }.filter { it != 0 }
        assertEquals("같은 key(게임패드 코드)를 쓰는 서로 다른 컨트롤이 있음", keys.size, keys.distinct().size)
        assertEquals("같은 key2(키보드/마우스 코드)를 쓰는 서로 다른 컨트롤이 있음", key2s.size, key2s.distinct().size)
    }

    // ───────── 레터박스/화면공유 여백 클램프와의 충돌 여부(요청 2, 3번) ─────────
    // ConfigBuilder.build()는 쁘띠 플래닛의 정규화 좌표(0..1)를 Letterbox.map()으로 픽셀 변환한다.
    // 여백 비율이 커져도(최대 0.49, UI가 실제로 노출하는 범위는 0..0.3) C/Q↔줍기 팝업/액션 클러스터
    // 분리, 도구 휠·가방·퀘스트의 가장자리 마진, 낚시 보조 키들이 서로 겹치거나 화면 밖/0으로
    // 뭉개지지 않아야 한다 — Letterbox.map 은 순서를 보존하는 선형 변환이므로 이론적으로는 항상
    // 유지돼야 하지만, 실제 프리셋 좌표로 직접 돌려서 회귀를 막는다.

    @Test fun petitPlanetPixelCoordinatesNeverLeaveScreenOrCollapseToZeroAtAnyMargin() {
        val controls = GamePresets.byKey("petit_planet")!!.build().controls
        val w = 3040f; val h = 1904f // CHANGELOG/노트에 기준으로 언급된 Y700 해상도
        for (margin in listOf(0f, 0.03f, 0.06f, 0.10f, 0.3f, 0.49f)) {
            for (c in controls) {
                val px = Letterbox.map(c.x, w, margin)
                val py = Letterbox.map(c.y, h, margin)
                assertTrue("margin=$margin 에서 ${c.key}/${c.key2} 의 x 픽셀이 화면 밖: $px", px in 0f..w)
                assertTrue("margin=$margin 에서 ${c.key}/${c.key2} 의 y 픽셀이 화면 밖: $py", py in 0f..h)
                if (margin > 0f) {
                    // 여백이 있으면 정규화 0/1 에 아주 가깝지 않은 이상 픽셀이 정확히 화면 끝(0 또는
                    // 전체 크기)으로 뭉개지면 안 된다 — 여백을 무시하고 과거 raw 변환을 쓰는 회귀 방지
                    if (c.x > 0.001f && c.x < 0.999f) assertTrue("x 가 뭉개짐(px=$px)", px > 0f && px < w)
                    if (c.y > 0.001f && c.y < 0.999f) assertTrue("y 가 뭉개짐(py=$py)", py > 0f && py < h)
                }
                for (step in c.steps) {
                    val spx = Letterbox.map(step.x, w, margin)
                    val spy = Letterbox.map(step.y, h, margin)
                    assertTrue("margin=$margin 에서 매크로 지점 x 가 화면 밖: $spx", spx in 0f..w)
                    assertTrue("margin=$margin 에서 매크로 지점 y 가 화면 밖: $spy", spy in 0f..h)
                }
            }
        }
    }

    @Test fun petitPlanetButtonSeparationSurvivesLetterboxMarginAtAnyRatio() {
        // Letterbox.map 은 각 축에 대해 순서를 보존하는 선형 변환이라, 정규화 좌표에서 떨어져 있던
        // 두 컨트롤은 margin 이 얼마든 픽셀 좌표에서도 서로 다른 자리를 유지해야 한다(겹쳐서 하나의
        // 입력으로 두 버튼이 동시에 눌리는 것을 방지).
        val controls = GamePresets.byKey("petit_planet")!!.build().controls
        val w = 3040f; val h = 1904f
        val ccw = controls.first { it.key == 306 && it.key2 == 16 } // C/Q (반시계)
        val cw = controls.first { it.key == 309 && it.key2 == 18 } // Z/E (시계)
        val bite = controls.first { it.key == 305 && it.key2 == 34 } // 입질 포착/당기기 보조
        val toolWheel = controls.first { it.key == 310 && it.key2 == 15 } // LB/TAB 도구 휠
        for (margin in listOf(0f, 0.03f, 0.1f, 0.3f, 0.49f)) {
            fun px(x: Float) = Letterbox.map(x, w, margin)
            fun py(y: Float) = Letterbox.map(y, h, margin)
            val dCcwCw = kotlin.math.hypot((px(ccw.x) - px(cw.x)).toDouble(), (py(ccw.y) - py(cw.y)).toDouble())
            assertTrue("margin=$margin 에서 C/Q 와 Z/E 가 겹칠 만큼 가까움: $dCcwCw", dCcwCw > 1.0)
            val dBiteToolWheel = kotlin.math.hypot(
                (px(bite.x) - px(toolWheel.x)).toDouble(), (py(bite.y) - py(toolWheel.y)).toDouble()
            )
            assertTrue("margin=$margin 에서 낚시 보조(B/G)와 도구 휠이 겹칠 만큼 가까움: $dBiteToolWheel", dBiteToolWheel > 1.0)
        }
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
