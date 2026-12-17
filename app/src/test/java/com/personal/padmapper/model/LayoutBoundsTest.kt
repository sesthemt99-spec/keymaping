package com.personal.padmapper.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutBoundsTest {

    private val fixedRadius: (Control) -> Float = { 20f }

    @Test fun returnsNullWhenNoControls() {
        val r = LayoutBounds.compute(emptyList(), scene = 0, w = 1000f, h = 2000f, pad = 10f, radiusOf = fixedRadius)
        assertNull(r)
    }

    @Test fun boundsTightlyWrapASingleControlWithPaddingAndRadius() {
        val c = Control(type = CType.TAP, x = 0.5f, y = 0.5f)
        val r = LayoutBounds.compute(listOf(c), scene = 0, w = 1000f, h = 1000f, pad = 10f, radiusOf = fixedRadius)!!
        // 중심 (500,500), 반지름 20 + 여백 10 = 30
        assertEquals(470f, r.left, 1e-3f); assertEquals(470f, r.top, 1e-3f)
        assertEquals(530f, r.right, 1e-3f); assertEquals(530f, r.bottom, 1e-3f)
    }

    @Test fun boundsExpandToCoverAllControls() {
        val controls = listOf(
            Control(type = CType.TAP, x = 0.1f, y = 0.1f),
            Control(type = CType.TAP, x = 0.9f, y = 0.8f)
        )
        val r = LayoutBounds.compute(controls, scene = 0, w = 1000f, h = 1000f, pad = 0f, radiusOf = fixedRadius)!!
        assertEquals(80f, r.left, 1e-3f); assertEquals(80f, r.top, 1e-3f)
        assertEquals(920f, r.right, 1e-3f); assertEquals(820f, r.bottom, 1e-3f)
    }

    @Test fun ignoresControlsFromOtherScenes() {
        val controls = listOf(
            Control(type = CType.TAP, x = 0.1f, y = 0.1f, scene = 0),
            Control(type = CType.TAP, x = 0.9f, y = 0.9f, scene = 1) // 다른 장면 → 무시돼야 함
        )
        val r = LayoutBounds.compute(controls, scene = 0, w = 1000f, h = 1000f, pad = 0f, radiusOf = fixedRadius)!!
        assertTrue(r.right < 900f) // 0.9 지점은 포함되지 않아야 한다
    }

    @Test fun alwaysIncludesControlsMarkedForAllScenes() {
        val controls = listOf(Control(type = CType.STICK, x = 0.2f, y = 0.8f, scene = -1))
        val r = LayoutBounds.compute(controls, scene = 3, w = 1000f, h = 1000f, pad = 0f, radiusOf = fixedRadius)!!
        assertEquals(180f, r.left, 1e-3f)
    }

    @Test fun macroStepsExpandBoundsBeyondTheButtonItself() {
        val macro = Control(
            type = CType.MACRO, x = 0.1f, y = 0.1f,
            steps = mutableListOf(MacroStep(0.9f, 0.9f))
        )
        val r = LayoutBounds.compute(listOf(macro), scene = 0, w = 1000f, h = 1000f, pad = 5f, radiusOf = fixedRadius)!!
        // 매크로 지점(0.9,0.9)까지 포함해서 넓어져야 한다
        assertTrue(r.right > 800f)
        assertTrue(r.bottom > 800f)
    }

    @Test fun clampsToScreenEdgesWhenControlIsNearTheBorder() {
        val c = Control(type = CType.TAP, x = 0.0f, y = 0.0f)
        val r = LayoutBounds.compute(listOf(c), scene = 0, w = 500f, h = 500f, pad = 10f, radiusOf = fixedRadius)!!
        assertEquals(0f, r.left, 1e-3f) // 음수로 나가지 않고 화면 경계에서 잘림
        assertEquals(0f, r.top, 1e-3f)
    }

    @Test fun widthAndHeightAreNeverNegative() {
        val r = LayoutBounds.Rect(left = 100f, top = 100f, right = 50f, bottom = 50f) // 일부러 뒤집힌 값
        assertEquals(0f, r.width, 1e-3f)
        assertEquals(0f, r.height, 1e-3f)
    }
}
