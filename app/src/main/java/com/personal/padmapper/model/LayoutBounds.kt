package com.personal.padmapper.model

/**
 * 레이아웃의 컨트롤들을 전부 담는 "최소 사각형"을 계산한다. 안드로이드에 의존하지 않는 순수 로직이라
 * JVM 단위 테스트로 검증할 수 있다.
 *
 * 쓰이는 곳: 플레이 중 배치 표시(HUD) 오버레이 창을 예전처럼 화면 전체(MATCH_PARENT)로 띄우는 대신,
 * 실제 버튼들이 있는 영역만큼만 창을 띄우기 위해서다. 일부 게임(특히 안티치트가 있는 온라인 게임)은
 * 화면 전체를 덮는 투명 오버레이 창이 떠 있으면 PC 화면공유/미러링이 멈추거나 검게 나오는 경우가
 * 있는데, 창 크기 자체를 줄이면 그런 문제를 줄일 수 있다.
 */
object LayoutBounds {
    data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width: Float get() = (right - left).coerceAtLeast(0f)
        val height: Float get() = (bottom - top).coerceAtLeast(0f)
    }

    /**
     * @param controls 레이아웃의 컨트롤 목록
     * @param scene 지금 보여줄 장면 (-1 이면 모든 장면 대상이라는 뜻이 아니라, 컨트롤 쪽의 scene == -1 인
     *              "모든 장면 공통" 컨트롤만 걸러내는 기준값으로 쓰인다 — HudView 는 항상 scene 0 기준으로 그린다)
     * @param w, h 화면 전체 크기(px). 컨트롤 좌표(0~1 비율)를 픽셀로 바꾸는 데 쓴다
     * @param pad 각 컨트롤 주변에 더해줄 여백(px) — 라벨 텍스트, 매크로 지점 번호 등을 위한 공간
     * @param radiusOf 컨트롤 하나의 그려지는 반지름(px)을 구하는 함수. 실제로 화면에 그릴 때 쓰는
     *                 반지름 계산과 같은 값을 쓰기 위해 호출자가 넘겨준다 (그래야 잘리지 않는다)
     * @param marginRatio 화면공유/미러링 레터박스 여백 비율(0..0.49). 기본값 0 이면 기존과 동일하게
     *   화면 전체를 그대로 쓴다. 0 보다 크면 [Letterbox.map]과 같은 유효 영역 기준으로 좌표를 계산해서,
     *   HUD/편집기에 그려지는 바운딩 박스가 실제 터치 주입 좌표([ui.Core.ConfigBuilder.build])와
     *   항상 같은 기준을 쓰게 한다.
     * @return 컨트롤이 하나도 없으면 null. 아니면 화면 범위(0..w, 0..h) 안으로 잘라낸 사각형
     */
    fun compute(
        controls: List<Control>, scene: Int, w: Float, h: Float, pad: Float,
        marginRatio: Float = 0f, radiusOf: (Control) -> Float
    ): Rect? {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE
        var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        var any = false

        fun expand(cx: Float, cy: Float, rad: Float) {
            any = true
            l = minOf(l, cx - rad); t = minOf(t, cy - rad)
            r = maxOf(r, cx + rad); b = maxOf(b, cy + rad)
        }

        for (c in controls) {
            if (c.scene != -1 && c.scene != scene) continue
            expand(Letterbox.map(c.x, w, marginRatio), Letterbox.map(c.y, h, marginRatio), radiusOf(c) + pad)
            if (c.type == CType.MACRO) for (s in c.steps) {
                expand(Letterbox.map(s.x, w, marginRatio), Letterbox.map(s.y, h, marginRatio), pad)
            }
        }
        if (!any) return null
        return Rect(
            l.coerceIn(0f, w), t.coerceIn(0f, h),
            r.coerceIn(0f, w), b.coerceIn(0f, h)
        )
    }
}
