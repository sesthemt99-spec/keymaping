package com.personal.padmapper.engine

/**
 * 게임패드/키보드/마우스 장치 하나를 지금 열어야 하는지, 그리고 독점(grab — 다른 앱/시스템이 같은
 * 입력을 받지 못하게 가로채는 것)해야 하는지 결정하는 순수 판단 로직. [MapperEngine.syncReaders] 가
 * 장치마다 반복하던 if문들을 여기로 분리해서, 안드로이드/evdev 의존성 없이 JVM 단위 테스트로
 * 검증할 수 있게 했다.
 *
 * 이 로직 자체는 버그가 없었다 — 실제 버그는 "매핑을 켤 때마다 [MapperEngine] 의 mouseAim(마우스
 * 조준/커서 모드) 상태가 항상 '조준 모드'로 초기화돼야 하는데, 그러지 않고 이전 세션에서 커서
 * 모드로 전환해 둔 값이 그대로 남아있던 것"이었다. [decide] 아래 테스트의 "커서 모드로 남아있으면
 * 마우스를 열지 않는다" 케이스가 바로 그 증상을 재현한다 — 매핑을 켤 때 mouseAim 을 true 로
 * 리셋하지 않으면 이 함수가 항상 grab=false 를 돌려주고, 그래서 마우스 시점이 바로 동작하지 않는다.
 */
object DeviceGrabPolicy {
    data class Decision(val open: Boolean, val grab: Boolean)

    fun decide(
        isPad: Boolean, isKbd: Boolean, isMouse: Boolean,
        enabled: Boolean, learning: Boolean,
        usesKeyboard: Boolean, usesMouse: Boolean, mouseAim: Boolean
    ): Decision {
        var open = false
        var grab = false
        if (isPad) {
            open = true
            if (enabled || learning) grab = true
        }
        if (isKbd) {
            open = true
            if ((enabled && usesKeyboard) || learning) grab = true
        }
        if (isMouse) {
            if (enabled && usesMouse && mouseAim) { open = true; grab = true }
            else if (learning) open = true
        }
        return Decision(open, grab)
    }
}
