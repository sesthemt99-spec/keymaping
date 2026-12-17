package com.personal.padmapper.model

/**
 * 프로필/배치는 "기준 화면"(처음 그 배치가 쓰였던 화면)에서 만들어진 정규화 좌표(0~1 비율)를
 * 저장한다. 태블릿 ↔ 폰 ↔ PC/외부 디스플레이처럼 화면 해상도와 가로세로 비율이 전혀 다른 기기로
 * 옮겨 가면, 단순히 가로/세로를 각각 독립적으로 늘리기만 해서는(x*w, y*h) 문제가 생긴다:
 *  - 조이스틱/시점 영역이 타원으로 늘어나 보이거나
 *  - 화면비가 많이 다른 기기에서 버튼이 중앙에서 과도하게 멀어지거나
 *  - 가로 ↔ 세로 모드가 바뀌면 오른쪽 끝에 있던 버튼이 화면 밖으로 밀려나거나
 *  - 버튼 크기(반지름)를 감안하지 않아 화면 경계에 걸쳐 잘리는 문제가 생긴다.
 *
 * 이 파일은 그 보정을 위한 순수 코틀린 로직만 담는다(안드로이드 프레임워크 의존성 없음) — 그래서
 * JVM 단위 테스트로 폰/소형 태블릿/대형 태블릿/와이드 외부 화면 등 다양한 조합을 검증할 수 있다.
 * 실제 안드로이드 화면 정보(Screen.Info 등)는 UI 레이어(ui/Core.kt)에서 [ScreenSize]로 변환해서
 * 넘겨준다.
 */
object ScreenCalibration {

    /** 화면 하나의 크기(px). 가로/세로 값만으로 비율과 방향을 계산하는 순수 값 객체. */
    data class ScreenSize(val w: Int, val h: Int) {
        // 0 이하 값이 들어오면(읽기 실패 등) 예외로 전체 기능이 죽지 않도록 안전하게 1로 보정한다 —
        // 이 값은 오버레이 서비스 경로에서도 쓰이므로 크래시보다는 "보정을 건너뛰는" 쪽이 안전하다.
        val safeW: Int get() = w.coerceAtLeast(1)
        val safeH: Int get() = h.coerceAtLeast(1)
        val isPortrait: Boolean get() = safeH > safeW
        val shortSide: Float get() = minOf(safeW, safeH).toFloat()
        val longSide: Float get() = maxOf(safeW, safeH).toFloat()
    }

    /**
     * 기준 화면(ref)과 현재 화면(cur)의 종횡비 차이를 반영해서 좌표(0~1 비율)를 옮긴다(경계 보정은
     * 하지 않음 — [clampToBounds] 가 따로 담당). 핵심 아이디어는 "중심(0.5,0.5)으로부터의 거리를
     * 화면의 짧은 변 기준으로 유지"하는 것 — 짧은 변은 보통 기기를 쥐었을 때 엄지가 실제로 닿는
     * 물리적 범위를 좌우하므로, 화면이 더 넓어져도(외부 모니터 등) 버튼이 쓸데없이 더 멀리 밀려나지
     * 않고, 화면이 좁아져도(폰) 버튼이 중앙에서 벗어나 잘리지 않는다.
     *
     * 가로 ↔ 세로 방향이 기준과 다르면, x/y 를 맞바꿔서 "오른쪽 끝" ↔ "아래쪽 끝"처럼 방향 전환 시
     * 자연스러운 자리로 재배치한다(화면을 90도 돌린 것과 같은 효과).
     */
    fun aspectAdjust(x: Float, y: Float, ref: ScreenSize, cur: ScreenSize): Pair<Float, Float> {
        val swap = ref.isPortrait != cur.isPortrait
        val sx = if (swap) y else x
        val sy = if (swap) x else y
        // sx/sy 가 "원래 어느 축(가로/세로)에서 왔는지"에 맞는 ref 쪽 길이를 써야 한다 — 맞바꿈이
        // 일어났으면 sx 는 원래 y(세로) 값이었으므로 ref.safeH 를, sy 는 원래 x(가로) 값이었으므로
        // ref.safeW 를 기준으로 삼는다. 이 대응이 어긋나면 가로↔세로를 두 번 왕복했을 때 원래
        // 좌표로 복원되지 않는다(아래 round-trip 단위 테스트로 보장).
        val refExtentX = if (swap) ref.safeH else ref.safeW
        val refExtentY = if (swap) ref.safeW else ref.safeH

        val refShort = ref.shortSide
        // 중심에서 "짧은 변" 단위로 환산한 오프셋 (화면비가 같으면 이 값은 사실상 원래 좌표를 그대로
        // 복원하는 변환이 된다 — 아래 calibrate() 의 단위 테스트로 보장)
        val offX = (sx - 0.5f) * (refExtentX / refShort)
        val offY = (sy - 0.5f) * (refExtentY / refShort)

        val curShort = cur.shortSide
        val nx = 0.5f + offX * (curShort / cur.safeW)
        val ny = 0.5f + offY * (curShort / cur.safeH)
        return nx to ny
    }

    /**
     * 컨트롤 크기(size, 짧은 변 대비 비율)를 현재 화면의 가로/세로 각각에 대한 "여백 비율"로
     * 환산한다. 이 여백만큼 중심 쪽으로 좌표를 당겨주면(= [clampToBounds]) 버튼이 화면 경계
     * 밖으로 잘려나가지 않는다. 0.5 를 넘지 않게 제한해서(화면보다 큰 버튼이어도) 최소/최대 범위가
     * 뒤집히는 일은 없게 한다.
     */
    fun marginFor(size: Float, cur: ScreenSize): Pair<Float, Float> {
        val mx = (size * cur.shortSide / cur.safeW).coerceIn(0f, 0.5f)
        val my = (size * cur.shortSide / cur.safeH).coerceIn(0f, 0.5f)
        return mx to my
    }

    /** 좌표(0~1)를 [여백, 1-여백] 범위 안으로 당긴다. 화면 경계 보정 전용의 아주 단순한 로직. */
    fun clampToBounds(x: Float, y: Float, marginX: Float, marginY: Float): Pair<Float, Float> {
        return x.coerceIn(marginX, 1f - marginX) to y.coerceIn(marginY, 1f - marginY)
    }

    /**
     * 좌표 하나를 기준 화면(ref)에서 현재 화면(cur)에 맞게 전체 보정한다.
     * ref 가 null 이면(아직 기준 화면 정보가 기록되지 않은 배치 — 예: 이전 버전 데이터) 종횡비 보정은
     * 건너뛰고 경계 보정만 적용한다(기존 동작을 거의 그대로 유지하면서, 화면 밖으로 잘리는 것만 막는
     * 안전망 역할).
     */
    fun calibrate(x: Float, y: Float, size: Float, ref: ScreenSize?, cur: ScreenSize): Pair<Float, Float> {
        val (ax, ay) = if (ref != null) aspectAdjust(x, y, ref, cur) else x to y
        val (mx, my) = marginFor(size, cur)
        return clampToBounds(ax, ay, mx, my)
    }

    /**
     * 배치(Layout) 전체를 보정한 "새 복사본"을 만든다 — 원본은 절대 건드리지 않는다. 버튼/스틱/시점
     * 좌표뿐 아니라 매크로의 각 지점(step) 좌표도 함께 보정한다(매크로 지점은 독립된 크기 개념이
     * 없으므로 size=0 으로 취급 — 화면 안쪽으로만 당겨준다).
     */
    fun calibrateLayout(layout: Layout, ref: ScreenSize?, cur: ScreenSize): Layout {
        val out = layout.copyDeep()
        for (c in out.controls) {
            val (nx, ny) = calibrate(c.x, c.y, c.size, ref, cur)
            c.x = nx; c.y = ny
            if (c.type == CType.MACRO) {
                for (s in c.steps) {
                    val (sx, sy) = calibrate(s.x, s.y, 0f, ref, cur)
                    s.x = sx; s.y = sy
                }
            }
        }
        return out
    }
}
