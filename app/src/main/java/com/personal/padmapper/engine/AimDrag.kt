package com.personal.padmapper.engine

import kotlin.math.hypot

/**
 * 마우스 상대 이동(REL_X/REL_Y)을 "시점(aim)" 컨트롤의 터치 드래그 좌표로 변환하는 순수 로직.
 * 안드로이드 의존성이 없어서 단위 테스트가 가능하다.
 *
 * 배경: 실제 화면에서 손가락을 무한히 한 방향으로 끌 수 없기 때문에, 이 앱은 "손가락이 반경 r
 * 을 벗어나면 손을 떼고 중심에서 다시 누른다"는 방식으로 360도 무한 회전을 흉내 낸다([MapperEngine.moveAim]).
 * 이 재중심화(recenter) 자체는 정상 동작이지만, 기존 코드에는 두 가지 허점이 있었다:
 *
 * 1. **스텝(한 번에 들어오는 이동량) 제한이 없었다**: 재중심화를 한 뒤에도 그 결과 좌표가 다시
 *    반경 r 을 넘는지 전혀 검사하지 않았다. 마우스 감도가 높거나 빠르게 휙 돌리면 한 번의 REL
 *    이벤트에 담긴 이동량(dx, dy) 자체가 반경보다 커질 수 있는데, 이런 경우 재중심화 직후에도
 *    바로 반경 밖 좌표가 주입되고, 다음 이벤트에서도 계속 "반경을 벗어난 상태"로 남아 재중심화
 *    판정 자체가 불안정해졌다 — 빠르게 길게 돌릴수록(=360도를 완성하려 할수록) 더 자주 이 상태에
 *    빠져서 회전이 끊기거나 끝까지 돌지 않는 것처럼 느껴졌다.
 * 2. **화면 경계 클램프가 전혀 없었다**: 계산된 좌표가 실제 화면 폭/높이를 벗어나도 그대로 터치
 *    주입에 사용됐다. 시점 컨트롤이 화면 가장자리에 가깝게 배치된 비율/해상도에서는 화면 밖
 *    좌표가 주입되어 입력이 씹히거나 이상 동작할 수 있었다.
 *
 * 이 객체는 두 문제를 모두 고친, 재사용 가능한 "다음 드래그 좌표" 계산 함수를 제공한다.
 *
 * **화면공유/미러링 레터박스 보정**: 외부 모니터·화면공유 창에 검은/흰 여백(레터박스)이 생기면
 * 실제 게임이 그려지는 "유효 영역"이 화면 전체보다 작아진다. [viewMarginX]/[viewMarginY] 로
 * 그 여백(픽셀)을 알려주면, 시점 드래그 좌표가 여백 쪽으로 밀리거나 화면 경계를 넘지 않고
 * 유효 영역 안에서만 움직이도록 추가로 클램프한다. 기본값 0 이면 기존과 동일하게 화면 전체를
 * 유효 영역으로 본다.
 */
object AimDrag {

    /** 한 스텝 계산 결과 */
    data class Step(
        val x: Float,
        val y: Float,
        /** true 면 호출한 쪽에서 손가락을 떼고(center 에서) 다시 눌러야 한다 */
        val recenter: Boolean
    )

    /**
     * @param px, py 현재 손가락 위치(픽셀, 재중심화 전)
     * @param cx, cy 컨트롤 중심(픽셀)
     * @param dx, dy 이번 입력으로 더할 이동량(픽셀)
     * @param r 재중심화를 트리거하는 반경(픽셀). 0 이하면 재중심화를 하지 않는다(경계 클램프만 적용)
     * @param screenW, screenH 실제 화면 크기(픽셀) — 좌표가 화면 밖으로 나가지 않게 막는 안전 경계.
     *   0 이하로 주어지면 그 축은 클램프하지 않는다(테스트/미설정 방어용)
     * @param margin 화면 가장자리에서 얼마나 떨어뜨릴지(픽셀)
     * @param viewMarginX, viewMarginY 화면공유/미러링 레터박스 여백(픽셀). 각 축 양쪽에 동일하게
     *   적용된다 — 유효 영역은 [viewMarginX, screenW-viewMarginX] × [viewMarginY, screenH-viewMarginY].
     *   0(기본값)이면 여백 없이 화면 전체가 유효 영역이다(기존 동작과 동일).
     */
    fun next(
        px: Float, py: Float, cx: Float, cy: Float, dx: Float, dy: Float, r: Float,
        screenW: Float, screenH: Float, margin: Float = 1f,
        viewMarginX: Float = 0f, viewMarginY: Float = 0f
    ): Step {
        var nx = px + dx
        var ny = py + dy
        var recenter = false
        if (r > 0f && hypot(nx - cx, ny - cy) > r) {
            recenter = true
            // 재중심화 기준점은 컨트롤 중심이다. 이번 델타를 중심에 그대로 더하되, 델타 자체의
            // 길이가 반경보다 크면(빠른 플릭 등) 방향은 유지한 채 길이만 반경 안으로 눌러 담아서,
            // 재중심화 직후에도 다시 반경을 넘는 좌표가 나가지 않도록 한다.
            val mag = hypot(dx, dy)
            if (mag > r && mag > 0f) {
                val k = r / mag
                nx = cx + dx * k
                ny = cy + dy * k
            } else {
                nx = cx + dx
                ny = cy + dy
            }
        }
        // 여백 값은 항상 0 이상이어야 한다 — 호출자가 실수로(또는 손상된 설정으로) 음수를 넘기면
        // 아래 lo/hi 계산이 뒤집혀서 화면 경계 클램프 자체가 무력화될 수 있으므로 방어적으로 막는다.
        val vmx = viewMarginX.coerceAtLeast(0f)
        val vmy = viewMarginY.coerceAtLeast(0f)
        if (screenW > 0f) {
            val lo = (vmx + margin).coerceAtMost(screenW / 2f)
            val hi = (screenW - vmx - margin).coerceAtLeast(lo)
            nx = nx.coerceIn(lo, hi)
        }
        if (screenH > 0f) {
            val lo = (vmy + margin).coerceAtMost(screenH / 2f)
            val hi = (screenH - vmy - margin).coerceAtLeast(lo)
            ny = ny.coerceIn(lo, hi)
        }
        return Step(nx, ny, recenter)
    }
}
