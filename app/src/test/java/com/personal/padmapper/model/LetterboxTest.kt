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
}
