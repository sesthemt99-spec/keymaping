package com.personal.padmapper.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DeviceGrabPolicy] 는 안드로이드/evdev 의존성이 없는 순수 로직이라 실제 버그(마우스 시점이
 * 매핑 시작 시 바로 동작하지 않던 문제)의 핵심 조건을 그대로 재현해서 검증할 수 있다.
 */
class DeviceGrabPolicyTest {

    private fun mouse(enabled: Boolean, learning: Boolean, usesMouse: Boolean, mouseAim: Boolean) =
        DeviceGrabPolicy.decide(
            isPad = false, isKbd = false, isMouse = true,
            enabled = enabled, learning = learning,
            usesKeyboard = false, usesMouse = usesMouse, mouseAim = mouseAim
        )

    @Test fun mouseIsGrabbedAssoonAsEnabledWithAimModeOn() {
        // 핵심 회귀 테스트: 매핑이 켜져 있고(enabled), 프로필이 마우스를 쓰고(usesMouse), 조준
        // 모드(mouseAim=true)면 — 다른 어떤 추가 동작 없이, 시작하자마자 바로 마우스를 열고
        // 독점해야 한다.
        val d = mouse(enabled = true, learning = false, usesMouse = true, mouseAim = true)
        assertTrue("마우스가 열려야 함", d.open)
        assertTrue("마우스를 독점(grab)해야 함", d.grab)
    }

    @Test fun mouseIsNotGrabbedWhenStuckInCursorModeFromPreviousSession() {
        // 바로 이 조건이 실제 버그였다: 이전 세션에서 "조준 ↔ 커서 전환"으로 mouseAim 이 false 로
        // 남아있는 채 매핑을 다시 켜면, 이 값이 리셋되지 않는 한 마우스가 전혀 열리지 않는다 —
        // 그래서 MapperEngine.setEnabledInternal() 이 매핑을 켤 때마다 mouseAim 을 true 로
        // 리셋하도록 고쳤다 (이 테스트는 "리셋하지 않으면 여전히 깨져 있다"는 것을 보여준다).
        val d = mouse(enabled = true, learning = false, usesMouse = true, mouseAim = false)
        assertFalse("커서 모드로 남아있으면 마우스를 열면 안 됨(=버그 재현)", d.open)
        assertFalse(d.grab)
    }

    @Test fun mouseIsNotGrabbedWhenDisabled() {
        val d = mouse(enabled = false, learning = false, usesMouse = true, mouseAim = true)
        assertFalse(d.open); assertFalse(d.grab)
    }

    @Test fun mouseIsNotGrabbedWhenProfileDoesNotUseMouse() {
        val d = mouse(enabled = true, learning = false, usesMouse = false, mouseAim = true)
        assertFalse(d.open); assertFalse(d.grab)
    }

    @Test fun mouseIsOpenButNotGrabbedWhileLearning() {
        // 학습(버튼 지정) 모드에서는 마우스 이동 입력 자체는 보되(열기), 실제 터치 주입으로
        // 독점하지는 않는다 — 학습 다이얼로그가 떠 있는 동안 게임 화면에 실수로 터치가 가면 안 된다.
        val d = mouse(enabled = false, learning = true, usesMouse = true, mouseAim = true)
        assertTrue("학습 중엔 입력을 보기 위해 열어야 함", d.open)
        assertFalse("학습 중엔 독점하면 안 됨", d.grab)
    }

    @Test fun gamepadOpensAndGrabsWhenEnabledOrLearning() {
        val enabledOnly = DeviceGrabPolicy.decide(
            isPad = true, isKbd = false, isMouse = false,
            enabled = true, learning = false, usesKeyboard = false, usesMouse = false, mouseAim = true
        )
        assertTrue(enabledOnly.open); assertTrue(enabledOnly.grab)

        val learningOnly = DeviceGrabPolicy.decide(
            isPad = true, isKbd = false, isMouse = false,
            enabled = false, learning = true, usesKeyboard = false, usesMouse = false, mouseAim = true
        )
        assertTrue(learningOnly.open); assertTrue(learningOnly.grab)

        val neither = DeviceGrabPolicy.decide(
            isPad = true, isKbd = false, isMouse = false,
            enabled = false, learning = false, usesKeyboard = false, usesMouse = false, mouseAim = true
        )
        assertTrue("게임패드는 꺼져 있어도 입력 보기 위해 항상 열어둠", neither.open)
        assertFalse(neither.grab)
    }

    @Test fun keyboardGrabsOnlyWhenProfileUsesKeyboardAndEnabledOrLearning() {
        val usesKbdEnabled = DeviceGrabPolicy.decide(
            isPad = false, isKbd = true, isMouse = false,
            enabled = true, learning = false, usesKeyboard = true, usesMouse = false, mouseAim = true
        )
        assertTrue(usesKbdEnabled.open); assertTrue(usesKbdEnabled.grab)

        val notUsesKbd = DeviceGrabPolicy.decide(
            isPad = false, isKbd = true, isMouse = false,
            enabled = true, learning = false, usesKeyboard = false, usesMouse = false, mouseAim = true
        )
        assertTrue("키보드는 항상 열어둠(단축키 감지용)", notUsesKbd.open)
        assertFalse("프로필이 키보드를 안 쓰면 독점하지 않음", notUsesKbd.grab)
    }

    @Test fun allKindsClosedWhenNothingAppliesAndNotADeviceOfAnyKind() {
        val d = DeviceGrabPolicy.decide(
            isPad = false, isKbd = false, isMouse = false,
            enabled = true, learning = true, usesKeyboard = true, usesMouse = true, mouseAim = true
        )
        assertFalse(d.open); assertFalse(d.grab)
    }

    @Test fun decisionEqualsAndCopyWork() {
        val a = DeviceGrabPolicy.Decision(true, false)
        val b = DeviceGrabPolicy.Decision(true, false)
        assertEquals(a, b)
    }
}
