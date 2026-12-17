package com.personal.padmapper.model

import org.json.JSONArray
import org.json.JSONObject

/** 컨트롤 종류 */
object CType {
    const val TAP = "tap"          // 버튼 → 한 지점 터치(누르는 동안 유지)
    const val STICK = "stick"      // 스틱/WASD → 가상 조이스틱 드래그
    const val AIM = "aim"          // 오른쪽 스틱/마우스 → 시점(카메라) 드래그
    const val MACRO = "macro"      // 버튼 → 여러 지점 순서대로 터치
    const val SCENE = "scene"      // 버튼 → 다른 장면(배치)으로 전환
}

/** 스틱/시점 입력 소스 */
object Src {
    const val LEFT = "L"
    const val RIGHT = "R"
    const val WASD = "WASD"
    const val MOUSE = "MOUSE"
}

/** 매크로 실행 방식 (engine.MacroMode 와 1:1 대응되는 저장용 문자열) */
object MacroModeKind {
    const val SEQUENCE = "sequence"  // 누르면 한 번 훑고 끝
    const val REPEAT = "repeat"      // 누르고 있는 동안 반복(연타)
    const val TOGGLE = "toggle"      // 다시 누르면 멈춤
}

data class MacroStep(var x: Float, var y: Float, var hold: Int = 50, var delay: Int = 80) {
    fun toJson() = JSONObject().put("x", x.toDouble()).put("y", y.toDouble()).put("hold", hold).put("delay", delay)
    companion object {
        fun fromJson(o: JSONObject) = MacroStep(
            o.optDouble("x", 0.5).toFloat(), o.optDouble("y", 0.5).toFloat(),
            o.optInt("hold", 50), o.optInt("delay", 80)
        )
    }
}

/**
 * 하나의 화면 컨트롤. 좌표 x,y 는 화면 대비 비율(0~1).
 * size: 탭 버튼 표시 크기 / 스틱 반경 / 시점 영역 반경 (화면 짧은 변 대비 비율)
 */
data class Control(
    var type: String,
    var x: Float = 0.5f,
    var y: Float = 0.5f,
    var key: Int = 0,                 // TAP/MACRO/SCENE 의 트리거 키 (0 = 미지정)
    var key2: Int = 0,                // 보조 키 (예: 패드 버튼 + 키보드 키 동시 지정)
    var source: String = Src.LEFT,    // STICK/AIM
    var keys: IntArray = intArrayOf(17, 31, 30, 32), // WASD: 위, 아래, 왼쪽, 오른쪽
    var size: Float = 0.06f,
    var sens: Float = 1.0f,           // AIM 감도
    var scene: Int = 0,               // -1 = 모든 장면
    var target: Int = 0,              // SCENE 전환 대상
    var steps: MutableList<MacroStep> = mutableListOf(),
    var macroMode: String = MacroModeKind.SEQUENCE,
    var label: String = ""
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
            .put("type", type).put("x", x.toDouble()).put("y", y.toDouble())
            .put("key", key).put("key2", key2).put("source", source)
            .put("keys", JSONArray(keys.toList()))
            .put("size", size.toDouble()).put("sens", sens.toDouble())
            .put("scene", scene).put("target", target).put("macroMode", macroMode).put("label", label)
        val a = JSONArray(); steps.forEach { a.put(it.toJson()) }
        o.put("steps", a)
        return o
    }

    fun copyDeep(): Control = fromJson(toJson())

    companion object {
        fun fromJson(o: JSONObject): Control {
            val ka = o.optJSONArray("keys")
            val keys = if (ka != null && ka.length() == 4) IntArray(4) { ka.getInt(it) } else intArrayOf(17, 31, 30, 32)
            val sa = o.optJSONArray("steps")
            val steps = mutableListOf<MacroStep>()
            if (sa != null) for (i in 0 until sa.length()) steps.add(MacroStep.fromJson(sa.getJSONObject(i)))
            return Control(
                type = o.optString("type", CType.TAP),
                x = o.optDouble("x", 0.5).toFloat(), y = o.optDouble("y", 0.5).toFloat(),
                key = o.optInt("key", 0), key2 = o.optInt("key2", 0), source = o.optString("source", Src.LEFT), keys = keys,
                size = o.optDouble("size", 0.06).toFloat(), sens = o.optDouble("sens", 1.0).toFloat(),
                scene = o.optInt("scene", 0), target = o.optInt("target", 0), steps = steps,
                macroMode = o.optString("macroMode", MacroModeKind.SEQUENCE),
                label = o.optString("label", "")
            )
        }
    }
}

/** 한 화면 모드(해상도/배율)에서의 배치 */
data class Layout(
    var sceneNames: MutableList<String> = mutableListOf("장면 1"),
    var controls: MutableList<Control> = mutableListOf()
) {
    fun toJson(): JSONObject {
        val a = JSONArray(); controls.forEach { a.put(it.toJson()) }
        return JSONObject().put("scenes", JSONArray(sceneNames)).put("controls", a)
    }

    fun copyDeep(): Layout = fromJson(toJson())

    companion object {
        fun fromJson(o: JSONObject): Layout {
            val sn = mutableListOf<String>()
            val s = o.optJSONArray("scenes")
            if (s != null) for (i in 0 until s.length()) sn.add(s.getString(i))
            if (sn.isEmpty()) sn.add("장면 1")
            val cs = mutableListOf<Control>()
            val c = o.optJSONArray("controls")
            if (c != null) for (i in 0 until c.length()) cs.add(Control.fromJson(c.getJSONObject(i)))
            return Layout(sn, cs)
        }
    }
}

data class Profile(
    var id: String,
    var name: String,
    var pkg: String = "",              // 연결된 게임 패키지 (비어있으면 수동 선택용)
    var deadzone: Float = 0.15f,
    var hudOpacity: Float = 0.0f,      // 플레이 중 버튼 위치 표시 투명도 (0 = 숨김)
    var layouts: MutableMap<String, Layout> = mutableMapOf()
) {
    /** 현재 화면 모드의 배치. 없으면 가장 최근 다른 모드 배치를 복사해서 만든다. */
    fun layoutFor(sig: String): Layout {
        layouts[sig]?.let { return it }
        val base = layouts.values.firstOrNull()?.copyDeep() ?: Layout()
        layouts[sig] = base
        return base
    }

    fun toJson(): JSONObject {
        val l = JSONObject(); layouts.forEach { (k, v) -> l.put(k, v.toJson()) }
        return JSONObject().put("id", id).put("name", name).put("pkg", pkg)
            .put("deadzone", deadzone.toDouble()).put("hud", hudOpacity.toDouble()).put("layouts", l)
    }

    companion object {
        fun fromJson(o: JSONObject): Profile {
            val lm = mutableMapOf<String, Layout>()
            val l = o.optJSONObject("layouts")
            if (l != null) for (k in l.keys()) lm[k] = Layout.fromJson(l.getJSONObject(k))
            return Profile(
                o.getString("id"), o.optString("name", "프로필"), o.optString("pkg", ""),
                o.optDouble("deadzone", 0.15).toFloat(), o.optDouble("hud", 0.0).toFloat(), lm
            )
        }
    }
}
