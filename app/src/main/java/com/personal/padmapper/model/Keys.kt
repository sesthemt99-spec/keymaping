package com.personal.padmapper.model

/**
 * 키 ID 체계
 *  - 0..767  : 리눅스 EV_KEY 코드 그대로 (게임패드 버튼, 키보드 키, 마우스 버튼)
 *  - 1000~   : 가상 버튼 (십자키 HAT, 아날로그 트리거)
 */
object Keys {
    const val HAT_LEFT = 1000
    const val HAT_RIGHT = 1001
    const val HAT_UP = 1002
    const val HAT_DOWN = 1003
    const val TRIG_L = 1010
    const val TRIG_R = 1011

    private val names = mapOf(
        // 게임패드
        304 to "A / ✕", 305 to "B / ○", 307 to "X / □", 308 to "Y / △",
        306 to "C", 309 to "Z",
        310 to "LB / L1", 311 to "RB / R1", 312 to "LT / L2", 313 to "RT / R2",
        314 to "Select / Share", 315 to "Start / Options", 316 to "홈 / 가이드",
        317 to "L3 (왼스틱 클릭)", 318 to "R3 (오른스틱 클릭)",
        544 to "십자 ↑", 545 to "십자 ↓", 546 to "십자 ←", 547 to "십자 →",
        HAT_LEFT to "십자 ←", HAT_RIGHT to "십자 →", HAT_UP to "십자 ↑", HAT_DOWN to "십자 ↓",
        TRIG_L to "LT / L2", TRIG_R to "RT / R2",
        // 마우스
        272 to "마우스 왼쪽", 273 to "마우스 오른쪽", 274 to "마우스 휠 클릭",
        275 to "마우스 옆버튼 1", 276 to "마우스 옆버튼 2",
        // 키보드
        1 to "Esc", 14 to "Backspace", 15 to "Tab", 28 to "Enter", 29 to "왼쪽 Ctrl",
        42 to "왼쪽 Shift", 54 to "오른쪽 Shift", 56 to "왼쪽 Alt", 57 to "Space",
        58 to "CapsLock", 41 to "` (물결)", 97 to "오른쪽 Ctrl", 100 to "오른쪽 Alt",
        103 to "↑", 108 to "↓", 105 to "←", 106 to "→",
        12 to "-", 13 to "=", 26 to "[", 27 to "]", 39 to ";", 40 to "'", 43 to "\\",
        51 to ",", 52 to ".", 53 to "/",
        102 to "Home", 107 to "End", 104 to "PageUp", 109 to "PageDown", 110 to "Insert", 111 to "Delete"
    )

    private val letters = mapOf(
        16 to "Q", 17 to "W", 18 to "E", 19 to "R", 20 to "T", 21 to "Y", 22 to "U", 23 to "I", 24 to "O", 25 to "P",
        30 to "A", 31 to "S", 32 to "D", 33 to "F", 34 to "G", 35 to "H", 36 to "J", 37 to "K", 38 to "L",
        44 to "Z", 45 to "X", 46 to "C", 47 to "V", 48 to "B", 49 to "N", 50 to "M",
        2 to "1", 3 to "2", 4 to "3", 5 to "4", 6 to "5", 7 to "6", 8 to "7", 9 to "8", 10 to "9", 11 to "0"
    )

    fun name(k: Int): String {
        if (k == 0) return "미지정"
        names[k]?.let { return it }
        letters[k]?.let { return "키 $it" }
        if (k in 288..303) return "패드 버튼 ${k - 287}"
        if (k in 704..767) return "패드 추가 버튼 ${k - 703}"
        if (k in 59..68) return "F${k - 58}"
        if (k == 87) return "F11"
        if (k == 88) return "F12"
        return "키#$k"
    }

    /** 오버레이에 표시할 짧은 이름 */
    fun short(k: Int): String {
        if (k == 0) return "?"
        letters[k]?.let { return it }
        return when (k) {
            304 -> "A"; 305 -> "B"; 307 -> "X"; 308 -> "Y"
            310 -> "LB"; 311 -> "RB"; 312, TRIG_L -> "LT"; 313, TRIG_R -> "RT"
            314 -> "SEL"; 315 -> "STA"; 316 -> "HOME"; 317 -> "L3"; 318 -> "R3"
            544, HAT_UP -> "↑"; 545, HAT_DOWN -> "↓"; 546, HAT_LEFT -> "←"; 547, HAT_RIGHT -> "→"
            272 -> "M1"; 273 -> "M2"; 274 -> "M3"; 275 -> "M4"; 276 -> "M5"
            57 -> "SPC"; 42 -> "SHF"; 29 -> "CTL"; 56 -> "ALT"; 15 -> "TAB"; 1 -> "ESC"; 28 -> "ENT"
            in 288..303 -> "B${k - 287}"
            in 704..767 -> "X${k - 703}"
            else -> name(k).take(4)
        }
    }

    fun isMouse(k: Int) = k in 272..279
    fun isGamepad(k: Int) = k in 288..318 || k in 544..547 || k in 704..767 || k >= 1000
    fun isKeyboard(k: Int) = k in 1..255
}
