package com.personal.padmapper.engine

import org.junit.Assert.assertArrayEquals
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
}
