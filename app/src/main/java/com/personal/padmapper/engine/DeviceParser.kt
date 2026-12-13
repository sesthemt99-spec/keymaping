package com.personal.padmapper.engine

import java.math.BigInteger

/** 장치 하나의 원시 정보 (안드로이드 의존성 없음 → PC 에서 단위 테스트 가능) */
class RawDev(
    val name: String,
    val path: String,
    val key: BigInteger,
    val abs: BigInteger,
    val rel: BigInteger,
    val prop: BigInteger,
    val ranges: Map<Int, AbsRange>
)

object DeviceParser {
    private fun bits(codes: Collection<Int>): BigInteger {
        var b = BigInteger.ZERO
        for (c in codes) b = b.setBit(c)
        return b
    }

    /**
     * `getevent -p` 출력 파싱.
     * Android 16 부터 shell 이 /proc/bus/input/devices 를 읽을 수 없어서 이 방법을 쓴다.
     */
    fun parseGetevent(text: String): List<RawDev> {
        val out = mutableListOf<RawDev>()
        var path: String? = null
        var name = ""
        var key = mutableSetOf<Int>(); var abs = mutableSetOf<Int>(); var rel = mutableSetOf<Int>()
        var props = mutableSetOf<Int>()
        var ranges = HashMap<Int, AbsRange>()
        var section = ""

        fun flush() {
            val p = path ?: return
            out += RawDev(name, p, bits(key), bits(abs), bits(rel), bits(props), ranges)
        }

        val addRe = Regex("add device \\d+:\\s*(\\S+)")
        val secRe = Regex("^\\s*([A-Z]{2,4})\\s*\\(([0-9a-fA-F]{4})\\):(.*)$")
        val absRe = Regex("([0-9a-fA-F]{4})\\s*:\\s*value\\s+(-?\\d+),\\s*min\\s+(-?\\d+),\\s*max\\s+(-?\\d+)")
        val hexRe = Regex("\\b[0-9a-fA-F]{4}\\b")

        for (raw in text.lines()) {
            val line = raw.trimEnd('\r')
            addRe.find(line)?.let {
                flush()
                path = it.groupValues[1]; name = ""
                key = mutableSetOf(); abs = mutableSetOf(); rel = mutableSetOf(); props = mutableSetOf()
                ranges = HashMap(); section = ""
                return@let
            }
            if (path == null) continue
            val t = line.trim()
            when {
                t.startsWith("name:") -> { name = t.removePrefix("name:").trim().trim('"'); section = "" }
                t.startsWith("events:") -> section = ""
                t.startsWith("input props:") -> section = "PROP"
                section == "PROP" -> {
                    when (t) {
                        "INPUT_PROP_POINTER" -> props += 0
                        "INPUT_PROP_DIRECT" -> props += 1
                        "INPUT_PROP_BUTTONPAD" -> props += 2
                    }
                    Regex("^0*([0-9a-fA-F]+)$").find(t)?.let { props += it.groupValues[1].toInt(16) }
                }
                else -> {
                    val m = secRe.find(line)
                    val rest: String
                    if (m != null) { section = m.groupValues[1]; rest = m.groupValues[3] } else rest = line
                    when (section) {
                        "KEY" -> hexRe.findAll(rest).forEach { key += it.value.toInt(16) }
                        "REL" -> hexRe.findAll(rest).forEach { rel += it.value.toInt(16) }
                        "ABS" -> absRe.find(rest)?.let {
                            val c = it.groupValues[1].toInt(16)
                            abs += c
                            ranges[c] = AbsRange(it.groupValues[3].toInt(), it.groupValues[4].toInt())
                        }
                    }
                }
            }
        }
        flush()
        return out
    }

    /** 게임패드/키보드/마우스 판별 → DevInfo.kind */
    fun classify(d: RawDev, force: Set<String>): Pair<Int, Boolean> {
        val key = d.key; val abs = d.abs; val rel = d.rel; val prop = d.prop
        val lname = d.name.lowercase()
        fun anyBit(b: BigInteger, r: IntRange) = r.any { b.testBit(it) }

        val touchpad = !prop.testBit(1) && abs.testBit(0) && abs.testBit(1) &&
            (key.testBit(325) || key.testBit(330)) &&
            (prop.testBit(0) || lname.contains("touchpad") || lname.contains("trackpad"))
        val screen = prop.testBit(1) || (abs.testBit(0x35) && !touchpad && lname.contains("touch"))

        val letters = (16..50).count { key.testBit(it) }
        val isKbd = letters >= 20
        val relMouse = rel.testBit(0) && rel.testBit(1) && key.testBit(272)
        val isMouse = relMouse || touchpad
        val stdPad = anyBit(key, 304..318)
        val joyKeys = anyBit(key, 288..303) || anyBit(key, 704..719)
        val sticks = abs.testBit(0) && abs.testBit(1) &&
            (abs.testBit(2) || abs.testBit(3) || abs.testBit(5) || abs.testBit(16)) && key.bitLength() > 0
        val isPad = !screen && !touchpad && (stdPad || ((joyKeys || sticks) && !isKbd && !relMouse))

        var kind = 0
        if (isPad || d.name in force) kind = kind or DevInfo.KIND_PAD
        if (isKbd && !screen) kind = kind or DevInfo.KIND_KBD
        if (isMouse && !screen) kind = kind or DevInfo.KIND_MOUSE
        return kind to touchpad
    }
}
