package com.personal.padmapper.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * K2er (com.k2tap.master) 키매핑 JSON → 패드매퍼 프로필 변환.
 * K2er 는 Android/data/com.k2tap.master/files/keymaps/<패키지>/user*.json 에 배치를 저장한다.
 * 좌표는 화면 대비 퍼센트(0~100).
 */
object K2erImport {

    class Result(val profile: Profile, val converted: Int, val skipped: List<String>, val aimToggleKeys: Set<Int>)

    /** 안드로이드 KeyEvent 이름 → 리눅스 키 코드(패드매퍼 키 ID) */
    private val keyMap: Map<String, Int> by lazy {
        val m = HashMap<String, Int>()
        val letters = mapOf(
            'Q' to 16, 'W' to 17, 'E' to 18, 'R' to 19, 'T' to 20, 'Y' to 21, 'U' to 22, 'I' to 23, 'O' to 24, 'P' to 25,
            'A' to 30, 'S' to 31, 'D' to 32, 'F' to 33, 'G' to 34, 'H' to 35, 'J' to 36, 'K' to 37, 'L' to 38,
            'Z' to 44, 'X' to 45, 'C' to 46, 'V' to 47, 'B' to 48, 'N' to 49, 'M' to 50
        )
        letters.forEach { (c, v) -> m["KEYCODE_$c"] = v }
        for (i in 1..9) m["KEYCODE_$i"] = i + 1
        m["KEYCODE_0"] = 11
        for (i in 1..10) m["KEYCODE_F$i"] = 58 + i
        m["KEYCODE_F11"] = 87; m["KEYCODE_F12"] = 88
        m += mapOf(
            "KEYCODE_ESCAPE" to 1, "KEYCODE_MINUS" to 12, "KEYCODE_EQUALS" to 13, "KEYCODE_DEL" to 14,
            "KEYCODE_TAB" to 15, "KEYCODE_LEFT_BRACKET" to 26, "KEYCODE_RIGHT_BRACKET" to 27, "KEYCODE_ENTER" to 28,
            "KEYCODE_CTRL_LEFT" to 29, "KEYCODE_SEMICOLON" to 39, "KEYCODE_APOSTROPHE" to 40, "KEYCODE_GRAVE" to 41,
            "KEYCODE_SHIFT_LEFT" to 42, "KEYCODE_BACKSLASH" to 43, "KEYCODE_COMMA" to 51, "KEYCODE_PERIOD" to 52,
            "KEYCODE_SLASH" to 53, "KEYCODE_SHIFT_RIGHT" to 54, "KEYCODE_ALT_LEFT" to 56, "KEYCODE_SPACE" to 57,
            "KEYCODE_CAPS_LOCK" to 58, "KEYCODE_CTRL_RIGHT" to 97, "KEYCODE_ALT_RIGHT" to 100,
            "KEYCODE_MOVE_HOME" to 102, "KEYCODE_DPAD_UP" to 103, "KEYCODE_PAGE_UP" to 104, "KEYCODE_DPAD_LEFT" to 105,
            "KEYCODE_DPAD_RIGHT" to 106, "KEYCODE_MOVE_END" to 107, "KEYCODE_DPAD_DOWN" to 108, "KEYCODE_PAGE_DOWN" to 109,
            "KEYCODE_INSERT" to 110, "KEYCODE_FORWARD_DEL" to 111,
            // 마우스
            "BUTTON_PRIMARY" to 272, "BUTTON_SECONDARY" to 273, "BUTTON_TERTIARY" to 274,
            "BUTTON_BACK" to 275, "BUTTON_FORWARD" to 276,
            // 게임패드
            "KEYCODE_BUTTON_A" to 304, "KEYCODE_BUTTON_B" to 305, "KEYCODE_BUTTON_X" to 307, "KEYCODE_BUTTON_Y" to 308,
            "KEYCODE_BUTTON_L1" to 310, "KEYCODE_BUTTON_R1" to 311, "KEYCODE_BUTTON_L2" to Keys.TRIG_L,
            "KEYCODE_BUTTON_R2" to Keys.TRIG_R, "KEYCODE_BUTTON_SELECT" to 314, "KEYCODE_BUTTON_START" to 315,
            "KEYCODE_BUTTON_MODE" to 316, "KEYCODE_BUTTON_THUMBL" to 317, "KEYCODE_BUTTON_THUMBR" to 318
        )
        m
    }

    fun key(name: String?): Int {
        if (name.isNullOrBlank()) return 0
        keyMap[name]?.let { return it }
        // 패드 십자키 (키보드 방향키와 구분이 안 되는 경우 대비)
        return when (name) {
            "KEYCODE_DPAD_CENTER" -> 28
            else -> 0
        }
    }

    private fun keyOf(o: JSONObject?): Int = key(o?.optString("keyName"))

    private fun shortcuts(m: JSONObject): List<Int> {
        val a = m.optJSONArray("shortcuts") ?: return emptyList()
        return (0 until a.length()).map { keyOf(a.optJSONObject(it)) }.filter { it != 0 }
    }

    private fun pos(m: JSONObject): Pair<Float, Float> {
        val p = m.optJSONObject("position") ?: return 0.5f to 0.5f
        return (p.optDouble("x", 50.0) / 100.0).toFloat().coerceIn(0f, 1f) to
            (p.optDouble("y", 50.0) / 100.0).toFloat().coerceIn(0f, 1f)
    }

    /** K2er 반경 값 → 패드매퍼 크기(화면 짧은 변 대비 비율) */
    private fun radius(v: Double, def: Float): Float =
        if (v <= 0.0) def else (v / 250.0).toFloat().coerceIn(0.03f, 0.45f)

    fun convert(appName: String, pkg: String, slot: String, json: String): Result? {
        val root = try { JSONObject(json) } catch (_: Throwable) { return null }
        val scenes = root.optJSONArray("scenes") ?: return null
        if (scenes.length() == 0) return null

        val lay = Layout(mutableListOf(), mutableListOf())
        val skipped = mutableListOf<String>()
        val aimToggle = HashSet<Int>()
        var converted = 0

        for (si in 0 until scenes.length()) {
            val s = scenes.getJSONObject(si)
            lay.sceneNames += s.optString("sceneName").ifBlank { "장면 ${si + 1}" }
            val maps = s.optJSONArray("mappings") ?: JSONArray()
            for (i in 0 until maps.length()) {
                val m = maps.getJSONObject(i)
                val type = m.optString("mappingType")
                val (x, y) = pos(m)
                val keys = shortcuts(m)
                when (type) {
                    "Tap", "Button" -> {
                        if (keys.isEmpty()) { skipped += "$type (키 없음)"; continue }
                        lay.controls += Control(CType.TAP, x, y, key = keys[0], key2 = keys.getOrElse(1) { 0 },
                            size = 0.045f, scene = si)
                        converted++
                    }
                    "Dpad" -> {
                        val u = keyOf(m.optJSONObject("up")); val d = keyOf(m.optJSONObject("down"))
                        val l = keyOf(m.optJSONObject("left")); val r = keyOf(m.optJSONObject("right"))
                        lay.controls += Control(CType.STICK, x, y, source = Src.WASD,
                            keys = intArrayOf(if (u != 0) u else 17, if (d != 0) d else 31, if (l != 0) l else 30, if (r != 0) r else 32),
                            size = radius(m.optDouble("radius", 0.0), 0.11f), scene = si)
                        converted++
                    }
                    "Aiming", "FreeLook", "FreeLookStick", "AimingOnly" -> {
                        val sens = m.optJSONObject("sensitivity")?.optDouble("x", 1.0) ?: 1.0
                        lay.controls += Control(CType.AIM, x, y, source = Src.MOUSE,
                            size = radius(m.optDouble("radius", 0.0), 0.22f),
                            sens = sens.toFloat().coerceIn(0.2f, 4f), scene = si)
                        keyOf(m.optJSONObject("shortcut")).takeIf { it != 0 }?.let { aimToggle += it }
                        converted++
                    }
                    "Info", "Crosshair" -> Unit
                    else -> {
                        // 알 수 없는 종류: 위치와 키가 있으면 버튼으로 가져온다
                        if (keys.isNotEmpty()) {
                            lay.controls += Control(CType.TAP, x, y, key = keys[0], key2 = keys.getOrElse(1) { 0 },
                                size = 0.045f, scene = si, label = type)
                            converted++
                            skipped += "$type → 버튼으로 변환"
                        } else skipped += type
                    }
                }
            }
        }

        // 장면 전환 키 (K2er 는 장면마다 단축키가 있다)
        for (si in 0 until scenes.length()) {
            val k = keyOf(scenes.getJSONObject(si).optJSONObject("shortcut"))
            if (k != 0 && scenes.length() > 1) {
                lay.controls += Control(CType.SCENE, 0.08f + 0.06f * si, 0.05f, key = k, scene = -1, target = si, size = 0.035f)
                converted++
            }
        }

        val name = if (slot == "user") appName else "$appName ($slot)"
        val pr = Profile(UUID.randomUUID().toString(), "$name · K2er", pkg = if (slot == "user") pkg else "")
        pr.layouts["*"] = lay
        return Result(pr, converted, skipped, aimToggle)
    }

    /**
     * 엔진이 읽어온 K2er 폴더 묶음 JSON → 프로필 목록
     * 형식: {apps:[{packageName, appName}], keymaps:{pkg:{user:"...", user2:"..."}}}
     */
    fun convertBundle(bundle: String): List<Result> {
        val o = try { JSONObject(bundle) } catch (_: Throwable) { return emptyList() }
        val names = HashMap<String, String>()
        o.optJSONArray("apps")?.let { a ->
            for (i in 0 until a.length()) {
                val ap = a.getJSONObject(i)
                names[ap.optString("packageName")] = ap.optString("appName")
            }
        }
        val out = mutableListOf<Result>()
        val km = o.optJSONObject("keymaps") ?: return out
        for (pkg in km.keys()) {
            val slots = km.getJSONObject(pkg)
            for (slot in slots.keys().asSequence().sorted()) {
                convert(names[pkg] ?: pkg, pkg, slot, slots.getString(slot))?.let { out += it }
            }
        }
        return out
    }
}
