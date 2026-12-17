package com.personal.padmapper.engine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [EngineConfig] 는 순수 JSON 파서라 Context 없이 테스트할 수 있다.
 * 여기서는 이번에 추가한 "오버레이 숨기기/보이기" 전용 단축키(overlayToggleKeys)에 집중한다.
 */
class EngineConfigTest {

    @Test
    fun defaultOverlayToggleKeysIsF11() {
        val cfg = EngineConfig("")
        assertArrayEquals(intArrayOf(87), cfg.overlayToggleKeys)
    }

    @Test
    fun parsesOverlayToggleKeysFromJson() {
        val cfg = EngineConfig("""{"overlayToggleKeys":[87,90]}""")
        assertArrayEquals(intArrayOf(87, 90), cfg.overlayToggleKeys)
    }

    @Test
    fun overlayToggleKeysDefaultsWhenAbsentFromJson() {
        // 다른 필드만 있고 overlayToggleKeys 가 없는 구버전 설정 JSON 이어도 기본값(F11)을 유지해야 한다
        val cfg = EngineConfig("""{"toggleKeys":[316,88],"deadzone":0.2}""")
        assertArrayEquals(intArrayOf(87), cfg.overlayToggleKeys)
    }

    @Test
    fun overlayToggleKeysIndependentFromToggleKeys() {
        val cfg = EngineConfig("""{"toggleKeys":[316,88],"overlayToggleKeys":[90]}""")
        assertArrayEquals(intArrayOf(316, 88), cfg.toggleKeys)
        assertArrayEquals(intArrayOf(90), cfg.overlayToggleKeys)
    }

    // ───────────────────────── screenW (화면 폭) ─────────────────────────
    // 원스휴먼 360도 회전 버그 수정: 엔진이 화면 "높이"(h)만 알고 "폭"(w)은 전혀 읽지 않아서
    // 시점 드래그 좌표를 화면 경계 안으로 클램프할 방법이 없었다. ConfigBuilder 는 JSON 최상위에
    // "w" 를 항상 넣어 보내므로(ui/Core.kt), 엔진도 이를 읽어서 AimDrag 의 경계 클램프에 쓴다.

    @Test
    fun parsesScreenWidthFromJson() {
        val cfg = EngineConfig("""{"w":1920,"h":1080}""")
        assertEquals(1920f, cfg.screenW, 0.001f)
        assertEquals(1080f, cfg.screenH, 0.001f)
    }

    @Test
    fun screenWidthDefaultsWhenAbsentFromJson() {
        val cfg = EngineConfig("""{"h":1080}""")
        assertEquals(1920f, cfg.screenW, 0.001f)
    }

    @Test
    fun screenWidthDefaultsForEmptyConfig() {
        val cfg = EngineConfig("")
        assertEquals(1920f, cfg.screenW, 0.001f)
        assertEquals(1080f, cfg.screenH, 0.001f)
    }
}
