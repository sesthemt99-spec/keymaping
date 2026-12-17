package com.personal.padmapper.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class AnalogMathTest {

    @Test fun deadzoneSwallowsSmallInput() {
        val (x, y) = AnalogMath.deadzone(0.05f, 0.05f, 0.15f)
        assertEquals(0f, x, 0f); assertEquals(0f, y, 0f)
    }

    @Test fun deadzoneAtExactBoundaryIsZero() {
        val (x, y) = AnalogMath.deadzone(0.15f, 0f, 0.15f)
        assertEquals(0f, x, 0f); assertEquals(0f, y, 0f)
    }

    @Test fun deadzonePassesThroughJustOutsideBoundary() {
        val (x, y) = AnalogMath.deadzone(0.2f, 0f, 0.15f)
        assertEquals(0.2f, x, 1e-4f); assertEquals(0f, y, 1e-4f)
    }

    @Test fun deadzonePreservesDirection() {
        val (x, y) = AnalogMath.deadzone(0.3f, 0.4f, 0f) // 3-4-5 triangle, magnitude 0.5
        assertEquals(0.3f, x, 1e-4f); assertEquals(0.4f, y, 1e-4f)
    }

    @Test fun deadzoneClampsOvershoot() {
        // 입력이 1.0 을 넘는 경우(장치 보정 오차 등)에도 단위원을 넘지 않는다
        val (x, y) = AnalogMath.deadzone(2f, 0f, 0.1f)
        assertEquals(1f, x, 1e-4f); assertEquals(0f, y, 1e-4f)
        assertEquals(1f, hypot(x, y), 1e-4f)
    }

    @Test fun deadzoneZeroInputStaysZero() {
        val (x, y) = AnalogMath.deadzone(0f, 0f, 0.15f)
        assertEquals(0f, x, 0f); assertEquals(0f, y, 0f)
    }

    @Test fun aimCurveZeroInsideDeadzone() {
        val (x, y) = AnalogMath.aimCurve(0.1f, 0f, 0.15f)
        assertEquals(0f, x, 0f); assertEquals(0f, y, 0f)
    }

    @Test fun aimCurveIsSlowNearDeadzoneAndFastAtEdge() {
        val dz = 0.2f
        val near = AnalogMath.aimCurve(0.3f, 0f, dz)   // s = (0.3-0.2)/0.8 = 0.125 -> curve = 0.015625
        val far = AnalogMath.aimCurve(1.0f, 0f, dz)    // s = 1.0 -> curve = 1.0
        assertEquals(0.015625f, near.first, 1e-4f)
        assertEquals(1f, far.first, 1e-4f)
        assertTrue("가장자리 쪽 출력이 데드존 근처보다 커야 한다", far.first > near.first)
    }

    @Test fun aimCurveNeverExceedsUnitMagnitude() {
        val (x, y) = AnalogMath.aimCurve(1f, 1f, 0.1f) // 입력 크기 sqrt(2), 정규화됨
        assertTrue(hypot(x, y) <= 1f + 1e-4f)
    }

    @Test fun digitalVectorSingleDirection() {
        val (x, y) = AnalogMath.digitalVector(up = true, down = false, left = false, right = false)
        assertEquals(0f, x, 0f); assertEquals(-1f, y, 0f)
    }

    @Test fun digitalVectorDiagonalIsNormalized() {
        val (x, y) = AnalogMath.digitalVector(up = true, down = false, left = false, right = true)
        assertEquals(1f, hypot(x, y), 1e-4f)
        assertTrue(x > 0f && y < 0f)
    }

    @Test fun digitalVectorOpposingKeysCancel() {
        val (x, y) = AnalogMath.digitalVector(up = true, down = true, left = true, right = true)
        assertEquals(0f, x, 0f); assertEquals(0f, y, 0f)
    }

    @Test fun digitalVectorNoKeysIsZero() {
        val (x, y) = AnalogMath.digitalVector(up = false, down = false, left = false, right = false)
        assertEquals(0f, x, 0f); assertEquals(0f, y, 0f)
    }
}
