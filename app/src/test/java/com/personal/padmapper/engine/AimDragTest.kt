package com.personal.padmapper.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * [AimDrag] 는 "원스휴먼 360도 카메라 회전이 끝까지 안 되거나 끊기는" 버그의 원인이었던
 * - 재중심화(recenter) 뒤에도 반경을 다시 넘을 수 있던 "스텝 제한 없음" 문제
 * - 화면 밖 좌표가 그대로 나갈 수 있던 "경계 클램프 없음" 문제
 * 를 고친 순수 로직이다. 여기서는 일반 이동, 재중심화 트리거, 큰 델타(빠른 플릭)에서도 반경을
 * 넘지 않는지, 화면 경계를 벗어나지 않는지, 그리고 긴 연속 회전(여러 번의 재중심화)에서도
 * 방향이 끊기지 않고 누적되는지를 검증한다.
 */
class AimDragTest {

    private val cx = 1000f
    private val cy = 500f
    private val r = 200f
    private val screenW = 1920f
    private val screenH = 1200f

    @Test
    fun smallMoveWithinRadiusDoesNotRecenter() {
        val step = AimDrag.next(cx, cy, cx, cy, dx = 10f, dy = 5f, r = r, screenW = screenW, screenH = screenH)
        assertFalse(step.recenter)
        assertEquals(cx + 10f, step.x, 0.001f)
        assertEquals(cy + 5f, step.y, 0.001f)
    }

    @Test
    fun continuousMoveAccumulatesUntilRadiusExceeded() {
        // 반경(200) 안에서는 매번 같은 방향으로 계속 누적돼야 한다 (중간에 끊기면 안 됨)
        var px = cx; var py = cy
        var recenters = 0
        repeat(10) {
            val step = AimDrag.next(px, py, cx, cy, dx = 15f, dy = 0f, r = r, screenW = screenW, screenH = screenH)
            if (step.recenter) recenters++
            px = step.x; py = step.y
        }
        // 15*10=150 < 200 이므로 이 구간에서는 한 번도 재중심화가 없어야 한다
        assertEquals(0, recenters)
        assertEquals(cx + 150f, px, 0.001f)
    }

    @Test
    fun exceedingRadiusTriggersRecenterAroundCenter() {
        // 이미 반경 끝 근처(cx+195)에 있는 상태에서 조금 더 이동하면 반경을 넘는다
        val px = cx + 195f; val py = cy
        val step = AimDrag.next(px, py, cx, cy, dx = 20f, dy = 0f, r = r, screenW = screenW, screenH = screenH)
        assertTrue(step.recenter)
        // 재중심화 후에는 "중심 + 이번 델타" 가 된다 (반경 안이므로 그대로)
        assertEquals(cx + 20f, step.x, 0.001f)
        assertEquals(cy, step.y, 0.001f)
    }

    @Test
    fun hugeSingleDeltaAfterRecenterIsClampedToRadius_notLeftOutsideAgain() {
        // 버그 재현 조건: 빠른 플릭처럼 한 번에 반경(200)보다 훨씬 큰 델타(500)가 들어오는 경우,
        // 예전 코드는 재중심화를 하고도 중심+델타(500) 를 그대로 써서 다시 반경 밖 좌표가 나갔다.
        val px = cx + 195f; val py = cy
        val step = AimDrag.next(px, py, cx, cy, dx = 500f, dy = 0f, r = r, screenW = screenW, screenH = screenH)
        assertTrue(step.recenter)
        val dist = hypot((step.x - cx).toDouble(), (step.y - cy).toDouble())
        assertTrue("재중심화 후 좌표가 여전히 반경을 넘으면 안 된다: dist=$dist", dist <= r + 0.01)
        // 방향(이 경우 +x)은 그대로 유지돼야 한다 — 회전 방향이 뒤집히면 안 됨
        assertTrue(step.x > cx)
    }

    @Test
    fun hugeDiagonalDeltaPreservesDirectionRatio() {
        val px = cx; val py = cy
        val step = AimDrag.next(px, py, cx, cy, dx = 300f, dy = 400f, r = r, screenW = screenW, screenH = screenH)
        assertTrue(step.recenter)
        // dx:dy = 3:4 비율이 유지돼야 한다(방향 보존)
        val ex = step.x - cx; val ey = step.y - cy
        assertEquals(3f / 4f, ex / ey, 0.01f)
        val dist = hypot(ex.toDouble(), ey.toDouble())
        assertTrue(dist <= r + 0.01)
    }

    @Test
    fun coordinateNeverLeavesScreenBoundsEvenNearEdge() {
        // 컨트롤 중심이 화면 오른쪽 가장자리 바로 앞에 있고, 반경이 화면을 넘어가는 경우
        val edgeCx = screenW - 10f
        val step = AimDrag.next(edgeCx, cy, edgeCx, cy, dx = 500f, dy = 0f, r = 400f, screenW = screenW, screenH = screenH)
        assertTrue(step.x <= screenW)
        assertTrue(step.x >= 0f)
    }

    @Test
    fun coordinateClampedOnNormalMoveToo_notOnlyOnRecenter() {
        // 재중심화가 전혀 트리거되지 않아도(반경이 아주 크면) 화면 밖으로는 못 나가야 한다
        val step = AimDrag.next(px = 5f, py = 5f, cx = 5f, cy = 5f, dx = -100f, dy = -100f, r = 10000f, screenW = screenW, screenH = screenH)
        assertFalse(step.recenter)
        assertTrue(step.x >= 0f)
        assertTrue(step.y >= 0f)
    }

    @Test
    fun negativeOrZeroRadiusDisablesRecenterButStillClampsToScreen() {
        val step = AimDrag.next(cx, cy, cx, cy, dx = 100000f, dy = 0f, r = 0f, screenW = screenW, screenH = screenH)
        assertFalse(step.recenter)
        assertTrue(step.x <= screenW)
    }

    @Test
    fun longContinuousSpinInOneDirectionNeverStallsOrReversesDirection() {
        // 360도를 돌리는 상황을 흉내: 한 방향(+x)으로 작은 델타를 아주 많이 반복해서 넣는다.
        // 재중심화가 여러 번 일어나도, 가장 최근 위치는 항상 "중심 기준 +x 쪽" 이어야 하고
        // (방향이 뒤집히거나 멈추지 않고) 매 스텝 x 가 감소하는 일이 없어야 한다(끊김/역주행 없음).
        var px = cx; var py = cy
        var recenters = 0
        var prevAbsX = px
        repeat(500) {
            val step = AimDrag.next(px, py, cx, cy, dx = 12f, dy = 3f, r = r, screenW = screenW, screenH = screenH)
            if (step.recenter) {
                recenters++
                // 재중심화 직후에도 이동 방향(+x, +y)은 그대로 유지돼야 한다
                assertTrue(step.x > cx)
                assertTrue(step.y > cy)
            } else {
                // 재중심화가 아니면 이전 위치보다 항상 전진(끊기지 않음)
                assertTrue(step.x >= prevAbsX)
            }
            px = step.x; py = step.y
            prevAbsX = px
        }
        // 500번 * 12px = 6000px 이동량이면 반경 200짜리 원을 여러 번 다시 눌러야 하므로
        // 재중심화가 실제로 여러 번 일어났어야 한다(그렇지 않으면 테스트가 의미 없음)
        assertTrue("재중심화가 한 번도 안 일어남 — 테스트 전제가 깨짐", recenters > 5)
    }

    // ─────────────── 화면공유/미러링 레터박스 여백(viewMargin) 클램프 ───────────────
    // 외부 모니터·화면공유 창에 여백이 생기면 실제 활성 영역이 화면 전체보다 작아진다.
    // viewMarginX/Y 는 그 여백(픽셀)을 알려줘서, 시점 드래그 좌표가 여백 쪽으로 밀리거나
    // 화면 경계를 넘지 않고 "유효 영역" 안에서만 움직이도록 추가로 클램프한다.

    @Test
    fun letterboxMarginKeepsCoordinateInsideEffectiveArea_notFullScreen() {
        // 오른쪽으로 아주 크게 이동해도, 오른쪽에 150px 여백(레터박스)이 있다면 그 여백 안으로는
        // 못 들어가야 한다 (화면 끝까지는 가도 여백 쪽으로는 밀리면 안 됨)
        val step = AimDrag.next(
            px = cx, py = cy, cx = cx, cy = cy, dx = 100000f, dy = 0f, r = 10000f,
            screenW = screenW, screenH = screenH, viewMarginX = 150f, viewMarginY = 0f
        )
        assertTrue("여백(150px) 안으로 밀려 들어감: x=${step.x}", step.x <= screenW - 150f + 0.01f)
    }

    @Test
    fun letterboxMarginAppliesToBothSidesSymmetrically() {
        val lo = AimDrag.next(cx, cy, cx, cy, dx = -100000f, dy = 0f, r = 10000f, screenW = screenW, screenH = screenH, viewMarginX = 150f, viewMarginY = 0f)
        val hi = AimDrag.next(cx, cy, cx, cy, dx = 100000f, dy = 0f, r = 10000f, screenW = screenW, screenH = screenH, viewMarginX = 150f, viewMarginY = 0f)
        assertTrue(lo.x >= 150f - 0.01f)
        assertTrue(hi.x <= screenW - 150f + 0.01f)
    }

    @Test
    fun letterboxMarginAppliesDuringRecenterToo_notOnlyPlainClamp() {
        // 재중심화가 트리거되는 큰 델타에서도 여백 클램프가 함께 적용돼야 한다
        val px = cx + 195f; val py = cy
        val step = AimDrag.next(
            px, py, cx, cy, dx = 500f, dy = 0f, r = r,
            screenW = screenW, screenH = screenH, viewMarginX = screenW / 2f - 50f, viewMarginY = 0f
        )
        assertTrue(step.recenter)
        assertTrue(step.x <= screenW - (screenW / 2f - 50f) + 0.01f)
    }

    @Test
    fun zeroViewMarginMatchesPreviousFullScreenBehavior() {
        // viewMarginX/Y 기본값(0)은 레터박스 보정이 생기기 전과 완전히 동일해야 한다(회귀 없음)
        val withDefault = AimDrag.next(cx, cy, cx, cy, dx = 50f, dy = 30f, r = r, screenW = screenW, screenH = screenH)
        val withExplicitZero = AimDrag.next(cx, cy, cx, cy, dx = 50f, dy = 30f, r = r, screenW = screenW, screenH = screenH, viewMarginX = 0f, viewMarginY = 0f)
        assertEquals(withDefault.x, withExplicitZero.x, 0.001f)
        assertEquals(withDefault.y, withExplicitZero.y, 0.001f)
    }

    @Test
    fun negativeViewMarginDoesNotDisableScreenBoundClamp() {
        // viewMarginX/Y 는 항상 0 이상이어야 한다(EngineConfig.viewMargin 이 0..0.49 로 이미 눌러
        // 담으므로 정상 경로에서는 음수가 들어올 수 없지만, 방어적으로 한 번 더 막아야 한다) —
        // 음수가 그대로 쓰이면 lo/hi 계산이 뒤집혀 화면 경계 클램프 자체가 사실상 사라진다.
        val step = AimDrag.next(
            px = cx, py = cy, cx = cx, cy = cy, dx = 1_000_000f, dy = 1_000_000f, r = -1f,
            screenW = screenW, screenH = screenH, viewMarginX = -500f, viewMarginY = -500f
        )
        assert(step.x in 0f..screenW) { "음수 viewMarginX 로 화면 경계 클램프가 무력화됨: ${step.x}" }
        assert(step.y in 0f..screenH) { "음수 viewMarginY 로 화면 경계 클램프가 무력화됨: ${step.y}" }
    }
}
