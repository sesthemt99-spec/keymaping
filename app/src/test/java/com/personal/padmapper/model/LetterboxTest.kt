package com.personal.padmapper.model

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [Letterbox] 는 화면공유/미러링 중 생기는 여백(레터박스)을 뺀 "유효 영역" 기준으로 정규화
 * 좌표를 픽셀로 매핑하는 순수 로직이다. margin=0 이면 기존(화면 전체) 동작과 완전히 같아야
 * 하고, margin>0 이면 양 끝 좌표가 여백만큼 안쪽으로 밀려 들어와야 한다.
 */
class LetterboxTest {

    @Test
    fun zeroMarginBehavesLikeFullScreen() {
        assertEquals(0f, Letterbox.map(0f, 1920f, 0f), 0.001f)
        assertEquals(1920f, Letterbox.map(1f, 1920f, 0f), 0.001f)
        assertEquals(960f, Letterbox.map(0.5f, 1920f, 0f), 0.001f)
    }

    @Test
    fun marginInsetsBothEdgesEqually() {
        // 10% 여백이면 왼쪽 끝(정규화 0)은 화면의 10% 지점, 오른쪽 끝(정규화 1)은 90% 지점이어야 한다
        val full = 2000f
        assertEquals(200f, Letterbox.map(0f, full, 0.10f), 0.001f)
        assertEquals(1800f, Letterbox.map(1f, full, 0.10f), 0.001f)
    }

    @Test
    fun centerStaysAtCenterRegardlessOfMargin() {
        val full = 1920f
        assertEquals(960f, Letterbox.map(0.5f, full, 0f), 0.001f)
        assertEquals(960f, Letterbox.map(0.5f, full, 0.1f), 0.001f)
        assertEquals(960f, Letterbox.map(0.5f, full, 0.2f), 0.001f)
    }

    @Test
    fun resultNeverLeavesFullScreenBounds() {
        val full = 1200f
        for (ratio in listOf(0f, 0.05f, 0.1f, 0.2f, 0.3f, 0.49f)) {
            for (x in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                val mapped = Letterbox.map(x, full, ratio)
                assert(mapped in 0f..full) { "margin=$ratio x=$x -> $mapped 가 화면 범위를 벗어남" }
            }
        }
    }

    @Test
    fun outOfRangeMarginIsClampedForSafety() {
        // 0.5 이상(또는 음수) 같은 비정상 값이 들어와도 역전되거나 음수 폭이 되면 안 된다
        val full = 1000f
        val a = Letterbox.map(0f, full, 0.9f)
        val b = Letterbox.map(1f, full, 0.9f)
        assert(a < b) { "여백 비율이 비정상이어도 왼쪽<오른쪽 순서는 유지돼야 한다: a=$a b=$b" }
        assert(a in 0f..full && b in 0f..full)
    }

    // ───────────────────── 경계값(0.0/1.0) 입력이 "0으로 뭉개지지" 않는지 ─────────────────────

    @Test
    fun outOfRangeNormalizedInputIsClampedNotLeftUnbounded() {
        // 손상된 JSON 백업 등으로 0..1 범위를 벗어난 정규화 좌표가 들어와도(음수, 1 초과)
        // 화면 밖(음수) 픽셀이나 유효 영역 밖으로 새지 않고 0..1 로 눌러 담은 것과 같은 결과를 내야 한다
        val full = 1000f
        assertEquals(Letterbox.map(0f, full, 0.1f), Letterbox.map(-0.5f, full, 0.1f), 0.001f)
        assertEquals(Letterbox.map(1f, full, 0.1f), Letterbox.map(1.5f, full, 0.1f), 0.001f)
    }

    @Test
    fun normalizedZeroDoesNotCollapseToZeroPixelWhenMarginIsPositive() {
        // margin>0 인데 정규화 0 이 픽셀 0 으로 뭉개지면(= 여백을 무시한 것) 좌표가 레터박스 쪽으로
        // 밀려버린다 — 여백이 있으면 왼쪽 끝은 반드시 margin 픽셀만큼 안쪽이어야 한다
        val full = 1920f
        val mapped = Letterbox.map(0f, full, 0.1f)
        assert(mapped > 0f) { "여백이 있는데도 정규화 0 이 픽셀 0 으로 뭉개짐: $mapped" }
        assertEquals(192f, mapped, 0.001f)
    }

    @Test
    fun zeroOrNegativeFullCollapsesSafelyToZeroInsteadOfNegativeOrNaN() {
        // 화면 크기를 아직 못 읽은 경우(0) 나, 손상된 값(음수)이 들어와도 음수 픽셀이나 NaN 이 아니라
        // 안전하게 0 을 돌려줘야 한다
        assertEquals(0f, Letterbox.map(0.5f, 0f, 0.1f), 0.001f)
        assertEquals(0f, Letterbox.map(0.5f, -100f, 0.1f), 0.001f)
    }

    // ───────────────────────────── 역변환(unmap) ─────────────────────────────

    @Test
    fun unmapIsExactInverseOfMapAcrossMarginsAndBoundaries() {
        // 편집기에서 손가락으로 끈 화면 픽셀 좌표를 다시 정규화 좌표로 되돌릴 때(unmap) 쓰는
        // 역변환이다. map 으로 만든 픽셀을 다시 unmap 하면 원래 정규화 좌표로 정확히 복원돼야
        // 한다 — 그래야 여백 보정이 켜져 있어도 끌어 놓은 자리와 저장되는 좌표가 어긋나지 않는다.
        val full = 1920f
        for (ratio in listOf(0f, 0.03f, 0.1f, 0.3f, 0.49f)) {
            for (n in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                val pixel = Letterbox.map(n, full, ratio)
                val back = Letterbox.unmap(pixel, full, ratio)
                assertEquals("margin=$ratio n=$n 왕복 변환 불일치", n, back, 0.001f)
            }
        }
    }

    @Test
    fun unmapClampsOutOfBoundsPixelsIntoZeroToOneRange() {
        // 여백 바깥쪽(레터박스 영역)을 손가락으로 눌렀을 때도 정규화 좌표가 0..1 범위를 벗어나지
        // 않아야 한다(화면 밖으로 끌려나가는 버튼 방지)
        val full = 1000f
        assertEquals(0f, Letterbox.unmap(-500f, full, 0.1f), 0.001f)
        assertEquals(1f, Letterbox.unmap(1500f, full, 0.1f), 0.001f)
        assertEquals(0f, Letterbox.unmap(50f, full, 0.1f), 0.001f) // 여백(100px) 안쪽 = 정규화 0 쪽으로 눌림
    }

    @Test
    fun unmapOfZeroOrNegativeFullReturnsCenterInsteadOfCrashingOrNaN() {
        // 0으로 나누기를 피하면서도, 화면 밖(0/1 쏠림)보다 안전한 중앙값(0.5)을 돌려준다
        assertEquals(0.5f, Letterbox.unmap(100f, 0f, 0.1f), 0.001f)
        assertEquals(0.5f, Letterbox.unmap(100f, -50f, 0.1f), 0.001f)
    }
}
