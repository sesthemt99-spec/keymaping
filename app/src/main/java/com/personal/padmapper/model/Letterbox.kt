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
 *
 * [ui.EditorOverlay]의 배치 편집기와 [ui.MapperService]의 플레이 중 배치 표시(HUD)도 이 객체의
 * [map]으로 그려서, 여백이 있을 때 "보이는 위치"와 "실제로 터치가 주입되는 위치"가 항상 일치하도록
 * 맞춘다. 편집기에서 손가락으로 끌 때는 반대 방향 변환인 [unmap]으로 화면 픽셀 좌표를 다시 정규화
 * 좌표로 되돌린다 — 그래야 여백이 있는 상태에서 버튼을 끌어 놓은 자리와, 저장 후 실제로 그 버튼이
 * 다시 그려지는 자리가 어긋나지 않는다(역변환 round-trip).
 */
object Letterbox {
    /**
     * @param normalized 0..1 정규화 좌표(레이아웃에 저장된 값). 범위를 벗어난 값(손상된 JSON
     *   백업 등)이 들어와도 0..1 로 눌러 담아서 안전하게 처리한다.
     * @param full 화면 전체 크기(픽셀), 가로면 w, 세로면 h. 0 이하(아직 화면 정보를 못 읽은 경우 등)면
     *   계산을 생략하고 0 을 돌려준다 — 나눗셈이 없는 수식이라 NaN/Infinity 는 나지 않지만, 음수
     *   full 이 들어오면 결과가 화면 밖(음수) 픽셀이 될 수 있어 방어적으로 막는다.
     * @param marginRatio 여백 비율(0..0.49). 0 이면 기존과 동일하게 화면 전체를 그대로 쓴다. 0.5 이상은
     *   유효 영역이 0 이하로 뭉개지므로 0.49 로 눌러 담는다.
     * @return 유효 영역 안으로 매핑된 픽셀 좌표
     */
    fun map(normalized: Float, full: Float, marginRatio: Float): Float {
        if (full <= 0f) return 0f
        val n = normalized.coerceIn(0f, 1f)
        val r = marginRatio.coerceIn(0f, 0.49f)
        val margin = full * r
        val effective = full - 2f * margin
        return margin + n * effective
    }

    /**
     * [map]의 역변환: 화면 픽셀 좌표를 다시 0..1 정규화 좌표로 되돌린다. 배치 편집기에서 손가락
     * 위치(픽셀)를 저장용 정규화 좌표로 바꿀 때 쓴다 — 이때도 같은 [marginRatio]를 넘겨야
     * [map]과 짝이 맞아 왕복 변환(map→unmap, unmap→map)이 원래 값을 복원한다.
     *
     * @param pixel 화면 픽셀 좌표(유효 영역 밖이어도 안전하게 0..1 로 눌러 담은 결과를 돌려준다)
     * @param full 화면 전체 크기(픽셀). 0 이하면 0.5(중앙)를 돌려준다 — 나누기 0을 피하면서도 화면
     *   밖(0 또는 1로 쏠림)보다 안전한 기본값이다.
     * @param marginRatio [map] 호출 때와 반드시 같은 값을 써야 한다.
     * @return 0..1 로 눌러 담은 정규화 좌표
     */
    fun unmap(pixel: Float, full: Float, marginRatio: Float): Float {
        if (full <= 0f) return 0.5f
        val r = marginRatio.coerceIn(0f, 0.49f)
        val margin = full * r
        val effective = full - 2f * margin
        if (effective <= 0f) return 0.5f
        return ((pixel - margin) / effective).coerceIn(0f, 1f)
    }
}
