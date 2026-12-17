package com.personal.padmapper.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {

    @Test fun macroStepRoundTrips() {
        val s = MacroStep(0.25f, 0.75f, hold = 120, delay = 40)
        val back = MacroStep.fromJson(s.toJson())
        assertEquals(s.x, back.x, 1e-6f)
        assertEquals(s.y, back.y, 1e-6f)
        assertEquals(s.hold, back.hold)
        assertEquals(s.delay, back.delay)
    }

    @Test fun macroStepFromJsonFillsDefaultsWhenMissing() {
        val back = MacroStep.fromJson(JSONObject())
        assertEquals(0.5f, back.x, 1e-6f)
        assertEquals(0.5f, back.y, 1e-6f)
        assertEquals(50, back.hold)
        assertEquals(80, back.delay)
    }

    @Test fun macroStepClampsHoldAndDelayOnConstruction() {
        val tooSmall = MacroStep(0.5f, 0.5f, hold = -100, delay = -5)
        assertEquals(MacroLimits.MIN_HOLD_MS, tooSmall.hold)
        assertEquals(MacroLimits.MIN_DELAY_MS, tooSmall.delay)

        val tooBig = MacroStep(0.5f, 0.5f, hold = 999_999, delay = 999_999)
        assertEquals(MacroLimits.MAX_HOLD_MS, tooBig.hold)
        assertEquals(MacroLimits.MAX_DELAY_MS, tooBig.delay)
    }

    @Test fun macroStepClampsHoldAndDelayFromCorruptJson() {
        // 손으로 고치거나 다른 기기에서 가져온 백업처럼, UI를 거치지 않은 값도 항상 보정돼야 한다
        val o = JSONObject().put("x", 0.5).put("y", 0.5).put("hold", -1).put("delay", 50_000)
        val back = MacroStep.fromJson(o)
        assertEquals(MacroLimits.MIN_HOLD_MS, back.hold)
        assertEquals(MacroLimits.MAX_DELAY_MS, back.delay)
    }

    @Test fun macroStepClampsOnDirectAssignment() {
        val s = MacroStep(0.5f, 0.5f)
        s.hold = 0
        s.delay = -10
        assertEquals(MacroLimits.MIN_HOLD_MS, s.hold)
        assertEquals(MacroLimits.MIN_DELAY_MS, s.delay)
        s.hold = Int.MAX_VALUE
        assertEquals(MacroLimits.MAX_HOLD_MS, s.hold)
    }

    @Test fun macroStepClampsOutOfRangeCoordinates() {
        val s = MacroStep(-0.5f, 1.5f)
        assertEquals(0f, s.x, 1e-6f)
        assertEquals(1f, s.y, 1e-6f)
    }

    @Test fun controlRoundTripsAllFieldsIncludingMacro() {
        val c = Control(
            type = CType.MACRO, x = 0.1f, y = 0.9f, key = 304, key2 = 305,
            source = Src.RIGHT, keys = intArrayOf(1, 2, 3, 4), size = 0.08f, sens = 1.5f,
            scene = 1, target = 2, label = "연사 버튼",
            steps = mutableListOf(MacroStep(0.4f, 0.4f, 30, 60), MacroStep(0.6f, 0.6f, 40, 70)),
            macroMode = MacroModeKind.REPEAT
        )
        val back = Control.fromJson(c.toJson())
        assertEquals(c.type, back.type)
        assertEquals(c.x, back.x, 1e-6f); assertEquals(c.y, back.y, 1e-6f)
        assertEquals(c.key, back.key); assertEquals(c.key2, back.key2)
        assertEquals(c.source, back.source)
        assertTrue(c.keys.contentEquals(back.keys))
        assertEquals(c.size, back.size, 1e-6f); assertEquals(c.sens, back.sens, 1e-6f)
        assertEquals(c.scene, back.scene); assertEquals(c.target, back.target)
        assertEquals(c.label, back.label)
        assertEquals(c.macroMode, back.macroMode)
        assertEquals(2, back.steps.size)
        assertEquals(0.4f, back.steps[0].x, 1e-6f)
    }

    @Test fun controlFromJsonDefaultsMacroModeToSequenceWhenAbsent() {
        // 구버전 프로필(필드가 없던 시절)을 읽어도 깨지지 않아야 한다
        val o = Control(type = CType.TAP, key = 1).toJson()
        o.remove("macroMode")
        val back = Control.fromJson(o)
        assertEquals(MacroModeKind.SEQUENCE, back.macroMode)
    }

    @Test fun controlCopyDeepProducesIndependentCopy() {
        val c = Control(type = CType.TAP, x = 0.2f, y = 0.2f, key = 10)
        val copy = c.copyDeep()
        copy.x = 0.9f
        copy.key = 99
        assertEquals(0.2f, c.x, 1e-6f)
        assertEquals(10, c.key)
    }

    @Test fun layoutRoundTripsScenesAndControls() {
        val lay = Layout(
            sceneNames = mutableListOf("기본", "에임"),
            controls = mutableListOf(
                Control(type = CType.TAP, key = 1),
                Control(type = CType.STICK, source = Src.WASD)
            )
        )
        val back = Layout.fromJson(lay.toJson())
        assertEquals(lay.sceneNames, back.sceneNames)
        assertEquals(2, back.controls.size)
        assertEquals(CType.STICK, back.controls[1].type)
    }

    @Test fun layoutFromJsonFallsBackToDefaultSceneWhenEmpty() {
        val back = Layout.fromJson(JSONObject())
        assertEquals(listOf("장면 1"), back.sceneNames)
        assertTrue(back.controls.isEmpty())
    }

    @Test fun layoutRoundTripsReferenceScreenSize() {
        val lay = Layout(refW = 3040, refH = 1904)
        val back = Layout.fromJson(lay.toJson())
        assertEquals(3040, back.refW)
        assertEquals(1904, back.refH)
    }

    @Test fun layoutFromJsonDefaultsReferenceScreenSizeToZeroWhenAbsent() {
        // 이 기능 이전 버전에서 저장된 배치(refW/refH 필드가 아예 없음)를 읽어도 깨지지 않아야 하고,
        // "기준 화면 정보 없음"을 뜻하는 0 이 기본값이어야 한다(자동 화면비 보정이 건너뛰어짐).
        val o = Layout().toJson()
        o.remove("refW"); o.remove("refH")
        val back = Layout.fromJson(o)
        assertEquals(0, back.refW)
        assertEquals(0, back.refH)
    }

    @Test fun profileRoundTripsMultipleLayouts() {
        val p = Profile(id = "p1", name = "FPS 프로필", pkg = "com.example.game", deadzone = 0.2f, hudOpacity = 0.3f)
        p.layouts["1920x1080"] = Layout(controls = mutableListOf(Control(type = CType.TAP, key = 1)))
        p.layouts["2560x1440"] = Layout(controls = mutableListOf(Control(type = CType.TAP, key = 2)))

        val back = Profile.fromJson(p.toJson())
        assertEquals(p.id, back.id); assertEquals(p.name, back.name); assertEquals(p.pkg, back.pkg)
        assertEquals(p.deadzone, back.deadzone, 1e-6f); assertEquals(p.hudOpacity, back.hudOpacity, 1e-6f)
        assertEquals(2, back.layouts.size)
        assertEquals(1, back.layouts["1920x1080"]!!.controls[0].key)
        assertEquals(2, back.layouts["2560x1440"]!!.controls[0].key)
    }

    @Test fun profileLayoutForCreatesFromExistingWhenSigMissing() {
        val p = Profile(id = "p1", name = "n")
        p.layouts["a"] = Layout(controls = mutableListOf(Control(type = CType.TAP, key = 7)))
        val lay = p.layoutFor("b") // 새 화면 모드 → 기존 배치를 복사
        assertEquals(1, lay.controls.size)
        assertEquals(7, lay.controls[0].key)
        // 복사본이므로 독립적이어야 한다
        lay.controls[0].key = 999
        assertEquals(7, p.layouts["a"]!!.controls[0].key)
    }

    @Test fun profileLayoutForReturnsEmptyLayoutWhenNoneExist() {
        val p = Profile(id = "p1", name = "n")
        val lay = p.layoutFor("sig")
        assertTrue(lay.controls.isEmpty())
        assertEquals(listOf("장면 1"), lay.sceneNames)
    }

    @Test fun profileRoundTripsNotesAndTags() {
        val p = Profile(id = "p1", name = "원스휴먼")
        p.notes = "해상도별 조정 메모"
        p.tags = mutableListOf("오픈월드", "슈터")
        val back = Profile.fromJson(p.toJson())
        assertEquals(p.notes, back.notes)
        assertEquals(p.tags, back.tags)
    }

    @Test fun profileFromJsonDefaultsNotesAndTagsWhenAbsent() {
        // 1.7.x 이전 버전에서 저장된 프로필(필드가 없던 시절)을 읽어도 깨지지 않아야 한다
        val o = Profile(id = "p1", name = "n").toJson()
        o.remove("notes"); o.remove("tags")
        val back = Profile.fromJson(o)
        assertEquals("", back.notes)
        assertTrue(back.tags.isEmpty())
    }
}
