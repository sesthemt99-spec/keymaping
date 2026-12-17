package com.personal.padmapper.engine

import kotlin.math.hypot

/**
 * 아날로그 스틱 입력에 데드존·감도 곡선을 적용하는 순수 계산.
 * 안드로이드 의존성이 없어서 일반 JVM 단위 테스트로 검증한다.
 */
object AnalogMath {

    /** 두 값이 뭉치는 작은 오차 허용치 */
    private const val EPS = 1e-6f

    /**
     * 선형 데드존: 중심에서 [deadzone] 반경 안쪽 입력은 0으로 버리고,
     * 그 밖은 방향은 유지한 채 크기만 1.0을 넘지 않도록 정규화한다.
     * 이동 스틱(WASD 포함)에 쓴다.
     */
    fun deadzone(x: Float, y: Float, deadzone: Float): Pair<Float, Float> {
        val dz = deadzone.coerceIn(0f, 0.95f)
        var m = hypot(x, y)
        if (m <= dz + EPS || m == 0f) return 0f to 0f
        var nx = x; var ny = y
        if (m > 1f) { nx /= m; ny /= m; m = 1f }
        return nx to ny
    }

    /**
     * 조준용 데드존 + 제곱 곡선: 데드존 바로 바깥은 느리게, 끝까지 밀면 빠르게 움직이도록
     * s(0..1)를 s² 로 재매핑한다. 미세 조준이 쉬워진다.
     * 반환값은 방향 단위벡터 × 곡선 적용된 세기(0..1)이며, 그대로 속도(초당 이동량)에 곱해 쓴다.
     */
    fun aimCurve(x: Float, y: Float, deadzone: Float): Pair<Float, Float> {
        val dz = deadzone.coerceIn(0f, 0.95f)
        val m = hypot(x, y)
        if (m < dz + EPS) return 0f to 0f
        val s = ((m - dz) / (1f - dz)).coerceIn(0f, 1f)
        val curve = s * s
        return (x / m * curve) to (y / m * curve)
    }

    /** 네 방향 디지털 입력(WASD 등)을 -1..1 벡터로 합성하고 대각선 이동 시 크기를 정규화한다. */
    fun digitalVector(up: Boolean, down: Boolean, left: Boolean, right: Boolean): Pair<Float, Float> {
        var x = 0f; var y = 0f
        if (up) y -= 1f
        if (down) y += 1f
        if (left) x -= 1f
        if (right) x += 1f
        val len = hypot(x, y)
        if (len > 0f) { x /= len; y /= len }
        return x to y
    }
}
