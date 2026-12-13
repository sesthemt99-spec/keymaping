package com.personal.padmapper.engine

import android.system.Os
import java.io.File
import java.math.BigInteger

class AbsRange(var min: Int, var max: Int)

class DevInfo(
    val name: String,
    val path: String,
    val kind: Int,
    val hasRx: Boolean,
    val abs: Map<Int, AbsRange>,
    val touchpad: Boolean = false
) {
    val isPad get() = kind and KIND_PAD != 0
    val isKbd get() = kind and KIND_KBD != 0
    val isMouse get() = kind and KIND_MOUSE != 0

    fun kindLabel(): String {
        val l = mutableListOf<String>()
        if (isPad) l += "게임패드"
        if (isKbd) l += "키보드"
        if (isMouse) l += if (touchpad) "터치패드(마우스)" else "마우스"
        return l.joinToString("+")
    }

    companion object {
        const val KIND_PAD = 1
        const val KIND_KBD = 2
        const val KIND_MOUSE = 4
    }
}

/** /proc/bus/input/devices 를 읽어서 게임패드/키보드/마우스를 찾는다 (shell 권한에서 실행). */
object InputDevices {
    private val wordBits: Int by lazy {
        try { if (Os.uname().machine.contains("64")) 64 else 32 } catch (_: Throwable) { 64 }
    }

    private fun bitmap(s: String?): BigInteger {
        if (s.isNullOrBlank()) return BigInteger.ZERO
        val digits = wordBits / 4
        val sb = StringBuilder()
        for (w in s.trim().split(Regex("\\s+"))) sb.append(w.padStart(digits, '0'))
        return try { BigInteger(sb.toString(), 16) } catch (_: Throwable) { BigInteger.ZERO }
    }

    private val absCache = HashMap<String, Map<Int, AbsRange>>()

    /** getevent -p 로 아날로그 축의 실제 범위를 읽는다 */
    private fun absRanges(path: String, name: String): Map<Int, AbsRange> {
        val ck = "$path|$name"  // 다시 꽂으면 같은 eventN 번호를 다른 장치가 쓸 수 있다
        absCache[ck]?.let { return it }
        val map = HashMap<Int, AbsRange>()
        try {
            val p = Runtime.getRuntime().exec(arrayOf("getevent", "-p", path))
            val out = p.inputStream.bufferedReader().readText()
            p.waitFor()
            val re = Regex("([0-9a-f]{4})\\s*:\\s*value\\s+(-?\\d+),\\s*min\\s+(-?\\d+),\\s*max\\s+(-?\\d+)")
            for (m in re.findAll(out)) {
                val code = m.groupValues[1].toInt(16)
                map[code] = AbsRange(m.groupValues[3].toInt(), m.groupValues[4].toInt())
            }
        } catch (_: Throwable) { }
        absCache[ck] = map
        return map
    }

    private fun anyBit(b: BigInteger, r: IntRange) = r.any { b.testBit(it) }

    /** 인식된 장치만 (게임패드/키보드/마우스) */
    /** /dev/input 목록 (허브 연결/해제 감지용) */
    fun nodeList(): String = try { java.io.File("/dev/input").list()?.sorted()?.joinToString(",") ?: "" } catch (_: Throwable) { "" }

    /**
     * USB 진단: 허브 뒤에 연결된 장치까지 모두 나열하고, 입력 장치로 등록됐는지 확인한다.
     * 반환: [{id, name, event, driver}] + typec 역할
     */
    fun usbReport(): org.json.JSONObject {
        val out = org.json.JSONObject()
        val arr = org.json.JSONArray()
        try {
            val script = """
                for d in /sys/bus/usb/devices/*; do
                  [ -f ${'$'}d/idVendor ] || continue
                  c=${'$'}(cat ${'$'}d/bDeviceClass 2>/dev/null)
                  [ "${'$'}c" = "09" ] && continue
                  v=${'$'}(cat ${'$'}d/idVendor):${'$'}(cat ${'$'}d/idProduct)
                  m=${'$'}(cat ${'$'}d/manufacturer 2>/dev/null)
                  p=${'$'}(cat ${'$'}d/product 2>/dev/null)
                  e=${'$'}(ls -d ${'$'}d/*/input/input*/event* ${'$'}d/*/*/input/input*/event* 2>/dev/null | sed 's#.*/##' | tr '\n' ' ')
                  dr=""
                  for i in ${'$'}d/*:*; do [ -e ${'$'}i/driver ] && dr="${'$'}dr ${'$'}(basename ${'$'}(readlink ${'$'}i/driver))"; done
                  echo "${'$'}v|${'$'}m|${'$'}p|${'$'}e|${'$'}dr"
                done
                echo "ROLE|${'$'}(cat /sys/class/typec/port*/data_role 2>/dev/null | tr '\n' ' ')"
            """.trimIndent()
            val pr = Runtime.getRuntime().exec(arrayOf("sh", "-c", script))
            val text = pr.inputStream.bufferedReader().readText()
            pr.waitFor()
            for (line in text.lines()) {
                if (line.isBlank()) continue
                val f = line.split("|")
                if (f[0] == "ROLE") { out.put("role", f.getOrElse(1) { "" }.trim()); continue }
                if (f.size < 5) continue
                arr.put(org.json.JSONObject()
                    .put("id", f[0]).put("name", "${f[1]} ${f[2]}".trim().ifEmpty { f[0] })
                    .put("event", f[3].trim()).put("driver", f[4].trim()))
            }
        } catch (_: Throwable) { }
        out.put("usb", arr)
        return out
    }

    fun scan(force: Set<String> = emptySet()): List<DevInfo> = scanAll(force).filter { it.kind != 0 }

    /** 모든 입력 장치 (인식 안 된 것은 kind = 0). force: 게임패드로 강제 사용할 장치 이름 */
    fun scanAll(force: Set<String> = emptySet()): List<DevInfo> {
        // 1) getevent -p : Android 16 에서도 shell 권한으로 동작
        var raws = try {
            val p = Runtime.getRuntime().exec(arrayOf("getevent", "-p"))
            val text = p.inputStream.bufferedReader().readText()
            p.waitFor()
            DeviceParser.parseGetevent(text)
        } catch (_: Throwable) { emptyList() }
        // 2) 예전 방식 (/proc) — getevent 가 없는 기기용
        if (raws.isEmpty()) raws = procDevices()
        return raws.map { d ->
            val (kind, touchpad) = DeviceParser.classify(d, force)
            DevInfo(d.name, d.path, kind, d.abs.testBit(3), d.ranges, touchpad)
        }
    }

    private fun procDevices(): List<RawDev> {
        val text = try { File("/proc/bus/input/devices").readText() } catch (_: Throwable) { return emptyList() }
        val out = mutableListOf<RawDev>()
        for (block in text.split(Regex("\\n\\s*\\n"))) {
            var name = ""; var handlers = ""
            val b = HashMap<String, String>()
            for (line in block.lines()) {
                when {
                    line.startsWith("N: Name=") -> name = line.removePrefix("N: Name=").trim('"', ' ')
                    line.startsWith("H: Handlers=") -> handlers = line.removePrefix("H: Handlers=")
                    line.startsWith("B: ") -> {
                        val kv = line.removePrefix("B: ").split("=", limit = 2)
                        if (kv.size == 2) b[kv[0]] = kv[1]
                    }
                }
            }
            val ev = Regex("event\\d+").find(handlers)?.value ?: continue
            val path = "/dev/input/$ev"
            val abs = bitmap(b["ABS"])
            val ranges = if (abs.bitLength() > 0) absRanges(path, name) else emptyMap()
            out += RawDev(name, path, bitmap(b["KEY"]), abs, bitmap(b["REL"]), bitmap(b["PROP"]), ranges)
        }
        return out
    }
}
