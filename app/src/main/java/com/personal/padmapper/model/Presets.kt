package com.personal.padmapper.model

/** 장르별 기본 배치. 좌표는 가로 화면 기준 비율이며, 편집기에서 게임에 맞게 옮겨 쓰면 된다. */
object Presets {
    val names = listOf("빈 배치", "FPS / 슈팅", "MOBA", "RPG / 액션", "레이싱", "격투")

    private fun tap(x: Float, y: Float, k: Int, k2: Int = 0, scene: Int = 0) =
        Control(CType.TAP, x, y, key = k, key2 = k2, size = 0.05f, scene = scene)

    private fun stick(x: Float, y: Float, src: String, r: Float = 0.11f) =
        Control(CType.STICK, x, y, source = src, size = r, scene = -1)

    private fun aim(x: Float, y: Float, src: String, sens: Float = 1f) =
        Control(CType.AIM, x, y, source = src, size = 0.22f, sens = sens, scene = -1)

    fun build(index: Int): Layout {
        val c = mutableListOf<Control>()
        when (index) {
            1 -> { // FPS
                c += stick(0.16f, 0.70f, Src.LEFT); c += stick(0.16f, 0.70f, Src.WASD)
                c += aim(0.68f, 0.40f, Src.RIGHT, 1.2f); c += aim(0.68f, 0.40f, Src.MOUSE, 1.0f)
                c += tap(0.86f, 0.58f, Keys.TRIG_R, 272)   // 발사
                c += tap(0.92f, 0.42f, Keys.TRIG_L, 273)   // 조준
                c += tap(0.90f, 0.80f, 304, 57)            // 점프
                c += tap(0.80f, 0.86f, 305, 29)            // 앉기
                c += tap(0.94f, 0.66f, 307, 19)            // 재장전
                c += tap(0.72f, 0.12f, 308, 2)             // 무기 교체
                c += tap(0.60f, 0.88f, 310, 34)            // 수류탄
                c += tap(0.66f, 0.88f, 311, 18)            // 상호작용
                c += tap(0.04f, 0.08f, 315, 1)             // 메뉴
                c += tap(0.92f, 0.10f, 314, 50)            // 지도
            }
            2 -> { // MOBA
                c += stick(0.15f, 0.72f, Src.LEFT); c += stick(0.15f, 0.72f, Src.WASD)
                c += tap(0.88f, 0.80f, 304, 57)            // 기본 공격
                c += tap(0.74f, 0.84f, 307, 16)            // 스킬 1
                c += tap(0.76f, 0.66f, 308, 18)            // 스킬 2
                c += tap(0.84f, 0.56f, 305, 19)            // 스킬 3(궁)
                c += tap(0.60f, 0.88f, 310, 33)            // 스펠 1
                c += tap(0.66f, 0.88f, 311, 34)            // 스펠 2
                c += tap(0.52f, 0.88f, Keys.TRIG_L, 48)    // 귀환
                c += tap(0.45f, 0.88f, Keys.TRIG_R, 49)    // 회복
                c += tap(0.94f, 0.10f, 315, 1)
            }
            3 -> { // RPG / 액션
                c += stick(0.16f, 0.70f, Src.LEFT); c += stick(0.16f, 0.70f, Src.WASD)
                c += aim(0.65f, 0.40f, Src.RIGHT, 1.0f)
                c += tap(0.88f, 0.78f, 304, 272)           // 공격
                c += tap(0.94f, 0.62f, 305, 57)            // 회피
                c += tap(0.78f, 0.88f, 307, 16)            // 스킬 1
                c += tap(0.74f, 0.70f, 308, 18)            // 스킬 2
                c += tap(0.82f, 0.56f, Keys.TRIG_R, 19)    // 궁극기
                c += tap(0.60f, 0.88f, 310, 49)            // 포션
                c += tap(0.66f, 0.88f, 311, 33)            // 상호작용
                c += tap(0.04f, 0.08f, 315, 1)
                c += tap(0.94f, 0.08f, 314, 50)
            }
            4 -> { // 레이싱
                c += tap(0.08f, 0.75f, Keys.HAT_LEFT, 30)  // 좌
                c += tap(0.20f, 0.75f, Keys.HAT_RIGHT, 32) // 우
                c += stick(0.14f, 0.72f, Src.LEFT, 0.08f)
                c += tap(0.90f, 0.72f, Keys.TRIG_R, 17)    // 가속
                c += tap(0.78f, 0.80f, Keys.TRIG_L, 31)    // 브레이크
                c += tap(0.80f, 0.55f, 304, 57)            // 부스트
                c += tap(0.68f, 0.85f, 305, 42)            // 드리프트
                c += tap(0.94f, 0.08f, 315, 1)
            }
            5 -> { // 격투
                c += stick(0.16f, 0.70f, Src.LEFT); c += stick(0.16f, 0.70f, Src.WASD)
                c += tap(0.75f, 0.80f, 307, 36)            // 약손
                c += tap(0.83f, 0.70f, 308, 37)            // 강손
                c += tap(0.83f, 0.88f, 304, 49)            // 약발
                c += tap(0.91f, 0.78f, 305, 50)            // 강발
                c += tap(0.92f, 0.60f, 311, 38)            // 특수
                c += tap(0.70f, 0.64f, 310, 35)            // 가드
                c += tap(0.94f, 0.08f, 315, 1)
            }
        }
        return Layout(mutableListOf("장면 1"), c)
    }
}
