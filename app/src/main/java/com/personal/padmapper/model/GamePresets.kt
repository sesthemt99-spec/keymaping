package com.personal.padmapper.model

import java.util.UUID

/**
 * 내장 "게임 프리셋". [Presets](장르별 빈 배치)와 달리 특정 게임을 겨냥한 완성형 배치 + 설명 메모 +
 * 태그를 묶어서 제공한다.
 *
 * 원본은 보호된다: [build]는 호출할 때마다 새 [Control]/[MacroStep] 객체를 만들어서 반환하므로,
 * 사용자가 [toProfile]로 만든 사본을 아무리 고쳐도 이 object 안의 정의 자체는 바뀌지 않는다.
 * (좌표는 immutable val 로 선언돼 있고, build() 가 그때그때 새 리스트를 조립한다)
 */
object GamePresets {

    /** 내장 프리셋 한 개의 메타데이터 + 배치 생성기 */
    class Preset(
        val key: String,           // 안정적인 식별자 (분석/테스트용, 화면에는 title 을 보여준다)
        val title: String,
        val tags: List<String>,
        val notes: String,
        val build: () -> Layout
    )

    /** 내장 프리셋으로 새 프로필을 만든다. 항상 새 id/새 사본이라 원본에는 영향이 없다 */
    fun toProfile(p: Preset): Profile {
        val pr = Profile(UUID.randomUUID().toString(), p.title)
        pr.layouts["*"] = p.build()
        pr.notes = p.notes
        pr.tags = p.tags.toMutableList()
        return pr
    }

    fun byKey(key: String): Preset? = all.firstOrNull { it.key == key }

    // ───────────────────────── 공용 빌더 헬퍼 (Presets.kt 와 같은 스타일) ─────────────────────────

    private fun tap(x: Float, y: Float, k: Int, k2: Int = 0, label: String = "", scene: Int = -1) =
        Control(CType.TAP, x, y, key = k, key2 = k2, size = 0.05f, scene = scene, label = label)

    private fun stick(x: Float, y: Float, src: String, r: Float = 0.11f) =
        Control(CType.STICK, x, y, source = src, size = r, scene = -1)

    private fun aim(x: Float, y: Float, src: String, sens: Float = 1f) =
        Control(CType.AIM, x, y, source = src, size = 0.22f, sens = sens, scene = -1)

    private fun macro(
        x: Float, y: Float, k: Int, k2: Int, mode: String, label: String,
        hold: Int, delay: Int, vararg points: Pair<Float, Float>
    ) = Control(
        CType.MACRO, x, y, key = k, key2 = k2, size = 0.055f, scene = -1,
        macroMode = mode, label = label,
        steps = points.map { (sx, sy) -> MacroStep(sx, sy, hold, delay) }.toMutableList()
    )

    // ───────────────────────── 1) 원스휴먼 (Once Human) ─────────────────────────

    private val onceHuman = Preset(
        key = "once_human",
        title = "원스휴먼 (Once Human)",
        tags = listOf("원스휴먼", "오픈월드", "서바이벌", "슈터", "3인칭/1인칭"),
        notes = "조준(시점) 원은 화면 비율에 민감해요. 태블릿을 세로로 돌리거나 외부 모니터(HDMI)로 전환하면 " +
            "화면 모드별로 배치가 따로 저장되니, 처음 그 모드로 들어갔을 때 조준 범위(시점 원)와 이동 스틱 위치, " +
            "그리고 늘어난 버튼들이 서로 겹치지 않는지 한 번만 손보면 돼요. 데스크톱 모드(해상도 낮음)처럼 " +
            "화면이 좁아지면 특히 오른쪽 전투 버튼 묶음(사격·조준·재장전·근접무기·회복약)이 손가락과 겹치기 " +
            "쉬우니 화면 가장자리로 더 벌리는 걸 추천해요.\n\n" +
            "기본 전투 키만으로는 실제 플레이에 부족해서, 이번에 아래 세부 키들을 모두 추가했어요:\n" +
            "• 이동/자세 — 웅크리기(C), 엎드리기(Z), 회피/구르기(왼쪽 Alt)\n" +
            "• 전투/무기 — 근접무기(3), 회복약/활성제(4), 크래들 특수 스킬(Q)\n" +
            "• 상호작용/탐험 — 스캔(Tab), 탈것 호출(V), 빠른 메뉴/무기 휠(마우스 휠 클릭)\n" +
            "• UI/메뉴 — 인벤토리/배낭(I), 퀘스트/임무(J), 건설/빌드 모드(B), 설정/메뉴(Esc)\n" +
            "모든 버튼은 전역 단축키인 매핑 ON/OFF(패드 홈/F12)·오버레이 숨기기(F11)·마우스 조준 전환(`)와 " +
            "겹치지 않도록 확인해서 배치했어요. 기존 연사 보조(REPEAT)·채집 유지(TOGGLE) 매크로 예시도 그대로 " +
            "남아있어요(이번에 늘어난 버튼들과 겹치지 않도록 내부적으로 트리거 코드만 다시 정리했어요).\n\n" +
            "무기 모듈(총열/탄창 등) 교체는 '인벤토리/배낭' 버튼으로 열고 화면을 직접 터치해서 고르면 돼요(이 " +
            "앱은 메뉴 내부까지 대신 눌러주진 않아요). 버튼이 많아져서 복잡하게 느껴지면, 안 쓰는 버튼은 배치 " +
            "편집기에서 지우거나 위치를 옮겨서 자신에게 맞게 단순화해도 좋아요.",
        build = {
            val c = mutableListOf<Control>()
            // 이동 / 카메라
            c += stick(0.16f, 0.72f, Src.LEFT); c += stick(0.16f, 0.72f, Src.WASD)
            c += aim(0.66f, 0.40f, Src.RIGHT, 1.1f); c += aim(0.66f, 0.40f, Src.MOUSE, 1.0f)

            // ── 전투 핵심 (기존 유지) ──
            c += tap(0.90f, 0.58f, Keys.TRIG_R, 272, "사격")                 // 좌클릭 발사
            c += tap(0.94f, 0.40f, Keys.TRIG_L, 273, "조준(ADS)")            // 우클릭 조준
            c += tap(0.92f, 0.80f, 304, 57, "점프")                         // Space
            c += tap(0.70f, 0.90f, 317, 42, "질주")                         // Shift (누르는 동안 유지)
            c += tap(0.82f, 0.88f, 305, 46, "웅크리기")                      // C
            c += tap(0.96f, 0.66f, 307, 19, "재장전")                       // R
            c += tap(0.76f, 0.14f, 308, 2, "주무기 1")                      // 1
            c += tap(0.84f, 0.14f, 306, 3, "주무기 2")                      // 2
            c += tap(0.68f, 0.70f, 311, 33, "상호작용 / 루팅")              // F
            c += tap(0.60f, 0.88f, 310, 34, "전술 아이템 / 투척물")         // G
            c += tap(0.60f, 0.14f, 309, 23, "인벤토리 / 배낭 (무기 모듈 포함)") // I
            c += tap(0.08f, 0.08f, 314, 48, "건설 / 빌드 모드")             // B
            c += tap(0.08f, 0.88f, 315, 50, "지도")                         // M

            // ── 이동/자세 확장 ──
            c += tap(0.50f, 0.90f, Keys.HAT_DOWN, 44, "엎드리기")           // Z
            c += tap(0.28f, 0.50f, 318, 56, "회피 / 구르기")                // 왼쪽 Alt

            // ── 전투/무기 확장 ──
            c += tap(0.84f, 0.72f, 312, 4, "근접무기")                      // 3
            c += tap(0.74f, 0.80f, 313, 5, "회복약 / 활성제")               // 4
            c += tap(0.92f, 0.14f, Keys.HAT_LEFT, 16, "크래들 특수 스킬")    // Q

            // ── 상호작용/탐험 확장 ──
            c += tap(0.40f, 0.30f, Keys.HAT_UP, 15, "스캔")                 // Tab
            c += tap(0.42f, 0.52f, Keys.HAT_RIGHT, 47, "탈것 호출")         // V
            c += tap(0.36f, 0.14f, 0, 274, "빠른 메뉴 / 무기 휠")           // 마우스 휠 클릭

            // ── UI/메뉴 확장 ──
            c += tap(0.08f, 0.46f, 0, 36, "퀘스트 / 임무")                  // J
            c += tap(0.97f, 0.05f, 0, 1, "설정 / 메뉴")                     // Esc

            // 연타(REPEAT): 반자동 무기 연사 보조 — 버튼을 누르고 있는 동안 사격 지점을 빠르게 반복 탭
            c += macro(
                0.90f, 0.58f, 0, 51, MacroModeKind.REPEAT, "연사 보조(REPEAT)",
                hold = 40, delay = 50, 0.90f to 0.58f
            )
            // 토글(TOGGLE): 채집/정제 등 "누르고 있어야 하는" 상호작용을 한 번 눌러서 유지, 다시 누르면 멈춤
            c += macro(
                0.68f, 0.56f, 0, 52, MacroModeKind.TOGGLE, "채집 유지(TOGGLE)",
                hold = 600, delay = 150, 0.68f to 0.70f
            )
            Layout(mutableListOf("기본"), c)
        }
    )

    // ───────────────────────── 2) 디아블로 4 (Diablo 4) ─────────────────────────

    private val diablo4 = Preset(
        key = "diablo4",
        title = "디아블로 4 (Diablo 4)",
        tags = listOf("디아블로4", "ARPG", "핵앤슬래시"),
        notes = "디아블로 4는 스킬 쿨타임과 광역 판정이 중요해서, 스킬 버튼은 엄지가 바로 닿는 화면 아래쪽에 " +
            "모여 있어요. 외부 모니터(HDMI)나 데스크톱 모드로 전환하면 화면 비율이 달라지니, 그 모드에서 처음 " +
            "한 번 스킬 버튼 줄의 간격만 손가락 폭에 맞게 조절해 주세요. 궁극기는 실수로 누르지 않도록 다른 " +
            "버튼과 떨어뜨려 뒀어요. 포션(회복)은 전투 중 자주 쓰니 엄지 안쪽 가까운 자리에 뒀어요.",
        build = {
            val c = mutableListOf<Control>()
            // 이동 / 시점(스킬 조준용 커서)
            c += stick(0.16f, 0.72f, Src.LEFT); c += stick(0.16f, 0.72f, Src.WASD)
            c += aim(0.62f, 0.42f, Src.RIGHT, 1.0f); c += aim(0.62f, 0.42f, Src.MOUSE, 1.0f)
            // 핵심 전투 배치
            c += tap(0.84f, 0.80f, 307, 272, "기본 공격")                   // 좌클릭
            c += tap(0.92f, 0.66f, 304, 57, "회피")                         // Space
            c += tap(0.70f, 0.86f, 310, 2, "스킬 1")                        // 1
            c += tap(0.76f, 0.70f, 311, 3, "스킬 2")                        // 2
            c += tap(0.82f, 0.56f, Keys.TRIG_L, 4, "스킬 3 (방어기)")       // 3
            c += tap(0.88f, 0.44f, Keys.TRIG_R, 19, "궁극기")               // R — 다른 스킬과 거리를 둠
            c += tap(0.58f, 0.88f, 305, 16, "물약")                         // Q
            c += tap(0.50f, 0.88f, 308, 33, "상호작용 / 루팅")              // F
            c += tap(0.42f, 0.88f, 306, 45, "탈것 소환/하차")               // Z
            c += tap(0.08f, 0.08f, 314, 23, "인벤토리")                     // I
            c += tap(0.92f, 0.08f, 315, 50, "지도")                         // M
            // 연타(REPEAT): 기본 공격 자동 연타(원거리/연속 캐스팅 빌드 보조)
            c += macro(
                0.84f, 0.80f, 312, 51, MacroModeKind.REPEAT, "기본공격 연타(REPEAT)",
                hold = 35, delay = 40, 0.84f to 0.80f
            )
            // 토글(TOGGLE): 스킬1→스킬2 2연속 콤보를 토글로 반복 캐스팅(회전 베기류 빌드 보조)
            c += macro(
                0.73f, 0.60f, 313, 52, MacroModeKind.TOGGLE, "스킬 콤보 반복(TOGGLE)",
                hold = 120, delay = 90, 0.70f to 0.86f, 0.76f to 0.70f
            )
            Layout(mutableListOf("기본"), c)
        }
    )

    // ───────────────────────── 3) 쁘띠 플래닛 (Petit Planet) ─────────────────────────

    private val petitPlanet = Preset(
        key = "petit_planet",
        title = "쁘띠 플래닛 (Petit Planet)",
        tags = listOf("쁘띠플래닛", "힐링 시뮬레이션", "농사·수집", "낚시", "데코레이션", "레노버 리전 Y700", "태블릿 가로"),
        notes = "**새 기준(v2) 배치예요.** 레노버 리전 Y700 5세대(8.8인치, 16:10, 가로 3040×1904) 등 태블릿 " +
            "가로 모드를 기준으로, 우측 하단 액션 클러스터(A/SPC 점프, L3/SHF 대시, Y/T 모드 전환, Z/E 회전(시계), " +
            "RB/F 상호작용·줍기, RT/M1 도구 사용)와 좌측 이동(WASD/왼스틱)은 그대로 유지했어요. " +
            "대신 **C/Q(가구 반시계 회전)는 화면 중앙에 뜨는 '줍기' 팝업과 겹치지 않도록 액션 클러스터 " +
            "오른쪽 바깥(화면 가장자리)으로 따로 떼어냈고**, 우측 도구/휠(LB/TAB 도구 휠, 카메라 줌 +/-)과 " +
            "우측 상단 SEL/ESC(가방), 좌측 상단 STA/J(퀘스트)는 게임 아이콘·텍스트와 겹치지 않도록 화면 " +
            "가장자리 쪽으로 더 붙이고 버튼 사이 간격도 넉넉하게 안전 마진을 줬어요. " +
            "**낚시 전용 키**도 추가했어요 — 캐스팅/도구 사용은 기존 RT/M1 버튼을 그대로 쓰고(새 버튼 아님), " +
            "입질이 왔을 때 당기기/채기를 돕는 B/G 버튼, 그리고 연속으로 당겨야 하는 구간에서 누르고 있는 " +
            "동안 빠르게 반복 탭해 주는 연타(REPEAT) 매크로(V) 예시를 넣었어요. 도구 전환은 기존 LB/TAB " +
            "도구 휠을 그대로 써요. " +
            "좌클릭(도구 사용)과 시점/커서는 기존 조준(AIM) 컨트롤로 들어오고, 기본 전역 단축키인 매핑 " +
            "ON/OFF(F12)·오버레이 숨기기(F11)·마우스 조준 전환(`)·패드 홈(가이드)과 겹치는 키는 새 버튼을 " +
            "포함해서 하나도 쓰지 않았어요 — 화면공유 중 F11로 오버레이(떠있는 버튼)를 숨긴 상태에서도 매핑 " +
            "자체는 그대로 동작해요. " +
            "외부 모니터·화면공유 창에 검은/흰 여백(레터박스)이 생겨서 버튼이 밀려 보이면, 메인 화면 " +
            "'터치 대상 화면' 아래에 있는 '여백 보정 바꾸기'에서 여백 크기를 골라 주세요 — 이 프리셋을 " +
            "포함한 모든 버튼·매크로 좌표와 시점 드래그가 그 여백을 뺀 유효 영역 안으로 자동으로 다시 " +
            "계산돼요. " +
            "좌표는 Y700 5세대의 3040×1904 가로 화면을 기준으로 잡은 초안이라, 다른 기기/해상도·데스크톱 " +
            "모드·외부 모니터에서는 버튼이 손가락/아이콘과 살짝 어긋날 수 있어요 — 그 화면 모드로 처음 " +
            "들어갔을 때 배치 편집기에서 한 번 버튼 위치를 직접 보면서 미세 조정해 주세요. " +
            "이 프리셋 자체를 고치고 싶으면 프로필 메뉴의 '복제'로 사본을 만들어 수정하면 원본은 그대로 " +
            "남고, 위치를 다듬은 뒤에는 설정의 '⇪ 백업 내보내기'로 JSON을 내보내 두면(여러 기기로 옮기거나 " +
            "실수로 지웠을 때) 그 조정값을 그대로 복원할 수 있어요.",
        build = {
            val c = mutableListOf<Control>()
            // 이동 스틱 (좌측 하단) — 유지
            c += stick(0.14f, 0.73f, Src.LEFT); c += stick(0.14f, 0.73f, Src.WASD)
            // 시점·마우스 (우측 중앙~하단의 빈 영역) — 유지. `(물결) 키로 마우스 조준 ↔ 커서를
            // 오가는 전역 단축키와 그대로 맞물려 동작해요.
            c += aim(0.56f, 0.50f, Src.RIGHT, 1.0f); c += aim(0.56f, 0.50f, Src.MOUSE, 1.0f)

            // ── 우측 하단 액션 클러스터 (A/SPC, L3/SHF, Y/T, Z/E, RB/F, RT/M1) — 기존 그대로 유지 ──
            c += tap(0.88f, 0.56f, Keys.TRIG_R, 272, "도구 사용 / 낚시 캐스팅 (RT · 좌클릭)")
            c += tap(0.77f, 0.59f, 311, 33, "상호작용 / 줍기 / 대화 (RB · F)")
            c += tap(0.88f, 0.71f, 304, 57, "점프 / 건너기 (A · Space)")
            c += tap(0.79f, 0.82f, 317, 42, "대시 / 스프린트 (L3 · Shift, 누르는 동안 유지)")
            c += tap(0.71f, 0.73f, 308, 20, "정밀 농사/페인트 모드 전환 (Y · T)")
            c += tap(0.75f, 0.65f, 309, 18, "가구/오브젝트 회전 — 시계 (Z · E)")

            // C/Q(반시계 회전)는 화면 중앙의 '줍기' 팝업 및 액션 클러스터와 겹치지 않도록 오른쪽
            // 바깥 가장자리로 따로 떼어냈어요.
            c += tap(0.95f, 0.65f, 306, 16, "가구/오브젝트 회전 — 반시계 (C · Q, 중앙 팝업과 겹치지 않게 분리)")

            // ── 우측 도구/휠(LB/TAB, 줌 +/-) · 우측 상단 SEL/ESC(가방) · 좌측 상단 STA/J(퀘스트) ──
            // 게임 아이콘/텍스트와 겹치지 않도록 화면 가장자리 쪽으로 더 붙이고, 서로 간격도 넓혔어요.
            c += tap(0.95f, 0.42f, 310, 15, "도구 휠 / 낚시대 ↔ 다른 도구 전환 (LB · Tab)")
            c += tap(0.96f, 0.14f, Keys.HAT_UP, 13, "카메라 줌 인 (+)")
            c += tap(0.96f, 0.22f, Keys.HAT_DOWN, 12, "카메라 줌 아웃 (-)")
            c += tap(0.97f, 0.06f, 314, 1, "가방 / 인벤토리 (SEL · Esc)")
            c += tap(0.04f, 0.16f, 315, 36, "퀘스트 / 임무 노트 (START · J)")

            // ── 낚시 전용 조작 ──
            // 캐스팅/도구 사용은 위 RT/M1(도구 사용) 버튼을 그대로 재사용해요(새 버튼 아님).
            c += tap(0.80f, 0.42f, 305, 34, "입질 포착 · 당기기/채기 보조 (낚시, B · G)")
            // 연타(REPEAT): 연속으로 당겨야 하는 구간에서 누르고 있는 동안 같은 자리를 빠르게 반복 탭
            c += macro(
                0.58f, 0.82f, 0, 47, MacroModeKind.REPEAT, "연타 보조 — 낚시 연속 당기기 (V)",
                hold = 45, delay = 55, 0.58f to 0.82f
            )
            Layout(mutableListOf("기본"), c)
        }
    )

    val all: List<Preset> = listOf(onceHuman, diablo4, petitPlanet)
}
