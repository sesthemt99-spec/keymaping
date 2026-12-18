package com.personal.padmapper.model

/**
 * 화면공유/미러링 중 생기는 레터박스(상하/좌우 여백) 보정을 위한 순수 좌표 변환.
 *
 * 외부 모니터나 화면공유 창에 검은/흰 여백이 생기면, 실제 게임이 그려지는 "유효 영역"은 화면
 * 전체보다 작아진다. 버튼/매크로의 정규화 좌표(0..1, 레이아웃에 저장된 값)를 화면 "전체" 크기에
 * 곱해서 픽셀로 바꾸던 기존 방식 대신, 이 함수로 "여백을 뺀 유효 영역" 안으로 매핑하면 좌표가
 * 여백 쪽으로 밀리지 않는다.
 *
 * [ui.Core.ConfigBuilder.build]가 버튼/매크로 좌표 계산에 쓰고, 같은 margin 비율(픽셀로 환산한
 * 값)이 엔진으로도 전달되어 [MapperEngine]의 실시간 시점(AIM) 드래그 경계 클램프([AimDrag])에도
 * 똑같이 적용된다 — 정적 좌표와 동적 드래그 좌표가 항상 같은 유효 영역을 기준으로 삼는다.
 */
object Letterbox {
    /**
     * @param normalized 0..1 정규화 좌표(레이아웃에 저장된 값)
     * @param full 화면 전체 크기(픽셀), 가로면 w, 세로면 h
     * @param marginRatio 여백 비율(0..0.5 미만). 0 이면 기존과 동일하게 화면 전체를 그대로 쓴다.
     * @return 유효 영역 안으로 매핑된 픽셀 좌표
     */
    fun map(normalized: Float, full: Float, marginRatio: Float): Float {
        val r = marginRatio.coerceIn(0f, 0.49f)
        val margin = full * r
        val effective = full - 2f * margin
        return margin + normalized * effective
    }
}
