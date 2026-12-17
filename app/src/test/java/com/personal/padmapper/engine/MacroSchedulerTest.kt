package com.personal.padmapper.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MacroSchedulerTest {

    private fun step(hold: Long = 50, delay: Long = 80) = MacroStepSpec(0.5f, 0.5f, hold, delay)

    @Test fun sequenceRunsOnceThenStops() {
        val s = MacroScheduler<String>()
        val downs = ArrayList<Int>()
        val ups = ArrayList<Int>()
        var nextPtr = 0
        val onDown: (Float, Float) -> Int = { _, _ -> downs += nextPtr; nextPtr++ }
        val onUp: (Int) -> Unit = { ups += it }

        val steps = listOf(step(hold = 10, delay = 20), step(hold = 10, delay = 20))
        s.press("a", 0L, steps, MacroMode.SEQUENCE, onUp)
        assertTrue(s.isRunning("a"))

        s.tick(0L, onDown, onUp)   // step0 down
        assertEquals(1, downs.size)
        s.tick(10L, onDown, onUp) // step0 up, schedule step1 down at 30
        assertEquals(1, ups.size)
        s.tick(30L, onDown, onUp) // step1 down
        assertEquals(2, downs.size)
        s.tick(40L, onDown, onUp) // step1 up -> sequence finished, removed
        assertEquals(2, ups.size)
        assertFalse(s.isRunning("a"))
        assertTrue(s.isEmpty())

        // 더 이상 진행되지 않는다
        s.tick(1000L, onDown, onUp)
        assertEquals(2, downs.size)
        assertEquals(2, ups.size)
    }

    @Test fun repeatKeepsLoopingUntilReleased() {
        val s = MacroScheduler<String>()
        var downCount = 0
        val onDown: (Float, Float) -> Int = { _, _ -> downCount++; downCount }
        val onUp: (Int) -> Unit = { }

        s.press("x", 0L, listOf(step(hold = 10, delay = 10)), MacroMode.REPEAT, onUp)
        var t = 0L
        repeat(10) {
            s.tick(t, onDown, onUp)
            t += 10
        }
        assertTrue("연타는 release 전까지 여러 번 반복돼야 한다", downCount >= 3)
        assertTrue(s.isRunning("x"))

        s.release("x", onUp)
        assertFalse(s.isRunning("x"))
        val countAtRelease = downCount
        s.tick(t + 100, onDown, onUp)
        assertEquals("release 이후에는 더 이상 진행되지 않는다", countAtRelease, downCount)
    }

    @Test fun repeatIgnoresReleaseIsNotTriggeredBySequenceMode() {
        // SEQUENCE 는 release 로 멈추지 않는다 (끝까지 혼자 진행)
        val s = MacroScheduler<String>()
        s.press("a", 0L, listOf(step(hold = 10, delay = 10)), MacroMode.SEQUENCE) { }
        s.release("a") { }
        assertTrue("시퀀스는 release 로 멈추지 않는다", s.isRunning("a"))
    }

    @Test fun toggleStartsOnFirstPressAndStopsOnSecond() {
        val s = MacroScheduler<String>()
        var upCalled = false
        s.press("t", 0L, listOf(step()), MacroMode.TOGGLE) { upCalled = true }
        assertTrue(s.isRunning("t"))

        val stopped = s.press("t", 500L, listOf(step()), MacroMode.TOGGLE) { upCalled = true }
        assertTrue("두 번째 누름은 정지를 의미하는 true 를 반환해야 한다", stopped)
        assertFalse(s.isRunning("t"))
    }

    @Test fun toggleLiftsActivePointerWhenStopped() {
        val s = MacroScheduler<String>()
        val onDown: (Float, Float) -> Int = { _, _ -> 42 }
        s.press("t", 0L, listOf(step(hold = 1000, delay = 1000)), MacroMode.TOGGLE) { }
        s.tick(0L, onDown) { } // 포인터 42 다운, 아직 떼지 않음 (hold=1000)

        var liftedPtr = -1
        s.press("t", 1L, listOf(step(hold = 1000, delay = 1000)), MacroMode.TOGGLE) { liftedPtr = it }
        assertEquals("끄는 순간 눌려 있던 포인터를 떼야 한다", 42, liftedPtr)
    }

    @Test fun pressWithEmptyStepsDoesNothing() {
        val s = MacroScheduler<String>()
        val started = s.press("a", 0L, emptyList(), MacroMode.SEQUENCE) { }
        assertFalse(started)
        assertTrue(s.isEmpty())
    }

    @Test fun reinputWhileRunningIsIgnoredForSequenceAndRepeat() {
        val s = MacroScheduler<String>()
        s.press("a", 0L, listOf(step()), MacroMode.SEQUENCE) { }
        s.press("a", 1L, listOf(step()), MacroMode.SEQUENCE) { } // 무시돼야 함 (재시작하지 않음)
        assertEquals(1, s.activeCount())
        assertTrue(s.isRunning("a"))
    }

    @Test fun stopAllLiftsEveryActivePointer() {
        val s = MacroScheduler<String>()
        val onDown: (Float, Float) -> Int = { _, _ -> 7 }
        s.press("a", 0L, listOf(step(hold = 1000, delay = 1000)), MacroMode.TOGGLE) { }
        s.tick(0L, onDown) { }
        var lifted = -1
        s.stopAll { lifted = it }
        assertEquals(7, lifted)
        assertTrue(s.isEmpty())
    }
}
