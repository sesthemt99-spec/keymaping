package com.personal.padmapper.engine

/** 매크로 실행 방식 */
enum class MacroMode {
    /** 누르면 등록된 지점을 순서대로 한 번 훑고 끝난다 */
    SEQUENCE,
    /** 누르고 있는 동안 반복한다 (연타/연사) */
    REPEAT,
    /** 한 번 누르면 시작하고, 다시 누르면 멈춘다 */
    TOGGLE
}

/** 매크로 한 단계: 누를 지점과 시간(ms) */
data class MacroStepSpec(val x: Float, val y: Float, val hold: Long, val delay: Long)

/**
 * 매크로(연타/토글/시퀀스) 상태 머신.
 *
 * 실제 터치 주입은 onDown/onUp 콜백으로만 이뤄지고, 시간도 호출자가 주는 `now` 로만 진행한다.
 * 그래서 안드로이드(SystemClock, 실제 터치 주입) 없이 일반 JVM 단위 테스트로 전체 타이밍을
 * 그대로 검증할 수 있다. 키 타입 [K]는 보통 매핑을 소유한 컨트롤 자체(식별자)를 쓴다.
 */
class MacroScheduler<K> {
    private class Run(val steps: List<MacroStepSpec>, val mode: MacroMode) {
        var stepIndex = 0
        var phaseDown = true   // 현재 대기 중인 게 down 인지 up 인지
        var dueAt = 0L
        var ptr = -1
    }

    private val runs = LinkedHashMap<K, Run>()

    fun isRunning(key: K): Boolean = runs.containsKey(key)
    fun isEmpty(): Boolean = runs.isEmpty()
    fun activeCount(): Int = runs.size

    /**
     * 버튼이 눌렸을 때 호출한다. `steps` 가 비어 있으면 아무 일도 하지 않는다.
     * TOGGLE 모드에서 이미 실행 중이면 멈추고(true), 그 외에는 새로 시작한다(false).
     * SEQUENCE/REPEAT 가 이미 실행 중일 때의 재입력(키 반복 등)은 무시한다.
     */
    fun press(key: K, now: Long, steps: List<MacroStepSpec>, mode: MacroMode, onUp: (Int) -> Unit): Boolean {
        if (steps.isEmpty()) return false
        val existing = runs[key]
        if (mode == MacroMode.TOGGLE && existing != null) {
            if (existing.ptr >= 0) onUp(existing.ptr)
            runs.remove(key)
            return true
        }
        if (existing != null) return false
        runs[key] = Run(steps, mode).apply { dueAt = now }
        return false
    }

    /** 버튼을 뗐을 때 호출한다. REPEAT 모드만 멈춘다(연사는 누르고 있는 동안만). */
    fun release(key: K, onUp: (Int) -> Unit) {
        val r = runs[key] ?: return
        if (r.mode != MacroMode.REPEAT) return
        if (r.ptr >= 0) onUp(r.ptr)
        runs.remove(key)
    }

    /** 매핑이 바뀌거나 매핑이 꺼질 때 강제로 멈춘다. */
    fun stop(key: K, onUp: (Int) -> Unit) {
        val r = runs.remove(key) ?: return
        if (r.ptr >= 0) onUp(r.ptr)
    }

    fun stopAll(onUp: (Int) -> Unit) {
        runs.values.forEach { if (it.ptr >= 0) onUp(it.ptr) }
        runs.clear()
    }

    /**
     * `now` 시각까지 도달한 실행을 한 단계씩 진행한다.
     * onDown(x, y) 는 실제 터치를 내리고 포인터 id 를 돌려줘야 한다.
     */
    fun tick(now: Long, onDown: (Float, Float) -> Int, onUp: (Int) -> Unit) {
        val it = runs.entries.iterator()
        while (it.hasNext()) {
            val r = it.next().value
            if (now < r.dueAt) continue
            val step = r.steps[r.stepIndex]
            if (r.phaseDown) {
                r.ptr = onDown(step.x, step.y)
                r.dueAt = now + step.hold.coerceAtLeast(1)
                r.phaseDown = false
            } else {
                if (r.ptr >= 0) onUp(r.ptr)
                r.ptr = -1
                r.dueAt = now + step.delay.coerceAtLeast(0)
                r.phaseDown = true
                r.stepIndex++
                if (r.stepIndex >= r.steps.size) {
                    if (r.mode == MacroMode.SEQUENCE) { it.remove(); continue }
                    r.stepIndex = 0
                }
            }
        }
    }
}
