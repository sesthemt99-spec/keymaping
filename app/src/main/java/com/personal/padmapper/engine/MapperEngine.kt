package com.personal.padmapper.engine

import android.os.SystemClock
import org.json.JSONObject
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.hypot
import kotlin.math.min

/** 엔진용 컨트롤 (좌표는 픽셀) */
class EC(
    val type: String, val x: Float, val y: Float, val key: Int, val key2: Int,
    val source: String, val keys: IntArray, val r: Float, val sens: Float,
    val scene: Int, val target: Int, val steps: List<FloatArray> // [x, y, hold, delay]
) {
    // 실행 상태
    var ptr = -1
    var px = 0f; var py = 0f
    var vx = 0f; var vy = 0f
    var lastMove = 0L

    fun matches(k: Int) = k != 0 && (key == k || key2 == k)
}

class EngineConfig(json: String) {
    val controls = ArrayList<EC>()
    var deadzone = 0.15f
    var toggleKeys = intArrayOf(316, 88)
    var aimToggleKeys = intArrayOf(41)
    var usesKeyboard = false
    var usesMouse = false
    var screenH = 1080f
    var forcePads: Set<String> = emptySet()
    var display = 0

    init {
        if (json.isNotBlank()) {
            val o = JSONObject(json)
            deadzone = o.optDouble("deadzone", 0.15).toFloat()
            screenH = o.optDouble("h", 1080.0).toFloat()
            display = o.optInt("display", 0)
            o.optJSONArray("forcePads")?.let { a -> forcePads = (0 until a.length()).map { a.getString(it) }.toSet() }
            o.optJSONArray("toggleKeys")?.let { a -> toggleKeys = IntArray(a.length()) { a.getInt(it) } }
            o.optJSONArray("aimToggleKeys")?.let { a -> aimToggleKeys = IntArray(a.length()) { a.getInt(it) } }
            val cs = o.optJSONArray("controls")
            if (cs != null) for (i in 0 until cs.length()) {
                val c = cs.getJSONObject(i)
                val ka = c.optJSONArray("keys")
                val keys = if (ka != null && ka.length() == 4) IntArray(4) { ka.getInt(it) } else IntArray(4)
                val sa = c.optJSONArray("steps")
                val steps = ArrayList<FloatArray>()
                if (sa != null) for (j in 0 until sa.length()) {
                    val s = sa.getJSONObject(j)
                    steps += floatArrayOf(
                        s.optDouble("x").toFloat(), s.optDouble("y").toFloat(),
                        s.optInt("hold", 50).toFloat(), s.optInt("delay", 80).toFloat()
                    )
                }
                val ec = EC(
                    c.optString("type"), c.optDouble("x").toFloat(), c.optDouble("y").toFloat(),
                    c.optInt("key"), c.optInt("key2"), c.optString("source"), keys,
                    c.optDouble("r", 100.0).toFloat(), c.optDouble("sens", 1.0).toFloat(),
                    c.optInt("scene"), c.optInt("target"), steps
                )
                controls += ec
                val allKeys = mutableListOf(ec.key, ec.key2)
                if (ec.source == "WASD") allKeys += keys.toList()
                if (allKeys.any { it in 1..255 }) usesKeyboard = true
                if (allKeys.any { it in 272..279 } || ec.source == "MOUSE") usesMouse = true
            }
        }
    }
}

/**
 * 입력 → 터치 변환 엔진. shell 권한 프로세스(Shizuku UserService) 안에서 돈다.
 */
class MapperEngine(
    private val onLearn: (Int) -> Unit,
    private val onEnabled: (Boolean) -> Unit,
    private val onForeground: (String) -> Unit,
    private val log: (String) -> Unit
) {
    private val q = LinkedBlockingQueue<Any>()
    @Volatile private var running = false
    @Volatile var enabled = false; private set
    @Volatile var learning = false; private set
    private var mouseAim = true
    private var cfg = EngineConfig("")
    private var scene = 0
    private val readers = HashMap<String, DeviceReader>()
    private var devices: List<DevInfo> = emptyList()
    private var injector: TouchInjector? = null
    private val pressed = HashSet<Int>()
    private val macroQueue = ArrayList<LongArray>() // [시간, 0=down/1=up, 매크로 실행 번호, 단계]
    private val macroRuns = HashMap<Int, Pair<EC, IntArray>>() // 실행 번호 → (컨트롤, 단계별 포인터)
    private var macroSeq = 0
    private var lastFg = ""
    private var lastSrc = ""
    private var lastRelLog = 0L

    private class SetConfig(val json: String)
    private class SetEnabled(val on: Boolean)
    private class SetLearning(val on: Boolean)

    fun start() {
        if (running) return
        running = true
        injector = try { TouchInjector(log) } catch (t: Throwable) { log("터치 주입 초기화 실패: ${t.message}"); null }
        Thread({ loop() }, "mapper-engine").apply { isDaemon = true; start() }
        Thread({ watch() }, "mapper-watch").apply { isDaemon = true; start() }
    }

    fun stop() {
        running = false
        q.offer(Ev.Rescan)
    }

    fun setConfig(json: String) { q.offer(SetConfig(json)) }
    fun setEnabled(on: Boolean) { q.offer(SetEnabled(on)) }
    fun setLearning(on: Boolean) { q.offer(SetLearning(on)) }

    /** 입력 장치 + USB 진단 JSON: {input:[{name,kind,label,path}], usb:[...], role} */
    fun listDevices(): String {
        val a = org.json.JSONArray()
        for (d in InputDevices.scanAll(cfg.forcePads)) {
            a.put(JSONObject().put("name", d.name).put("kind", d.kind).put("label", d.kindLabel()).put("path", d.path))
        }
        val r = InputDevices.usbReport()
        r.put("input", a)
        return r.toString()
    }

    // ───────────────────────── 루프 ─────────────────────────

    private fun watch() {
        var lastScan = 0L
        var lastNodes = InputDevices.nodeList()
        var lastFgCheck = 0L
        while (running) {
            val now = SystemClock.uptimeMillis()
            val nodes = InputDevices.nodeList()
            if (nodes != lastNodes) {
                // 허브에 장치를 꽂거나 뺐다 → 권한이 설정될 시간을 잠깐 주고 다시 찾기
                lastNodes = nodes
                try { Thread.sleep(400) } catch (_: InterruptedException) { }
                lastScan = now; q.offer(Ev.Rescan)
                log("입력 장치 변경 감지 → 다시 찾는 중")
            }
            if (now - lastScan > 3000) { lastScan = now; q.offer(Ev.Rescan) }
            if (now - lastFgCheck > 1500) try {
                lastFgCheck = now
                val p = Runtime.getRuntime().exec(arrayOf("sh", "-c",
                    "dumpsys activity activities | grep -E 'Display #[0-9]+|ResumedActivity'"))
                val text = p.inputStream.bufferedReader().readText()
                p.waitFor()
                val fg = parseForeground(text)
                if (fg.isNotEmpty() && fg != lastFg) { lastFg = fg; onForeground(fg) }
            } catch (_: Throwable) { }
            try { Thread.sleep(700) } catch (_: InterruptedException) { }
        }
    }

    /**
     * 맨 앞 앱과 그 앱이 떠 있는 디스플레이를 찾는다 → "패키지|디스플레이번호"
     * (허브로 외부 모니터를 연결해 데스크탑 모드를 쓰면 게임이 0번이 아닌 디스플레이에 뜬다)
     */
    private fun parseForeground(text: String): String {
        val pkgRe = Regex("\\s([a-zA-Z0-9_]+(?:\\.[a-zA-Z0-9_]+)+)/")
        var cur = 0
        var top = ""
        val byDisplay = LinkedHashMap<String, Int>()
        for (line in text.lines()) {
            Regex("Display #(\\d+)").find(line)?.let { cur = it.groupValues[1].toInt() }
            if (!line.contains("ResumedActivity")) continue
            val pkg = pkgRe.find(line)?.groupValues?.get(1) ?: continue
            if (line.contains("topResumedActivity")) { if (top.isEmpty()) top = pkg }
            else if (!byDisplay.containsKey(pkg)) byDisplay[pkg] = cur
        }
        if (top.isEmpty()) top = byDisplay.keys.firstOrNull() ?: return ""
        return "$top|${byDisplay[top] ?: 0}"
    }

    private fun loop() {
        syncReaders(true)
        while (running) {
            val wait = when {
                macroQueue.isNotEmpty() -> 4L
                needsTick() -> 8L
                else -> 100L
            }
            val item = q.poll(wait, TimeUnit.MILLISECONDS)
            try {
                if (item != null) handle(item)
                while (true) { val more = q.poll() ?: break; handle(more) }
                tick()
            } catch (t: Throwable) {
                log("엔진 오류: ${t.message}")
            }
        }
        releaseAll()
        readers.values.forEach { it.stop() }
        readers.clear()
    }

    private fun handle(item: Any) {
        when (item) {
            is SetConfig -> {
                releaseAll()
                val oldForce = cfg.forcePads
                cfg = EngineConfig(item.json)
                injector?.displayId = cfg.display
                scene = 0
                syncReaders(oldForce != cfg.forcePads)
            }
            is SetEnabled -> setEnabledInternal(item.on)
            is SetLearning -> {
                learning = item.on
                if (learning) releaseAll()
                syncReaders(false)
            }
            Ev.Rescan -> syncReaders(true)
            is Ev.Btn -> { lastSrc = item.src; onButton(item.key, item.down) }
            is Ev.Stick -> onStick(item.side, item.x, item.y)
            is Ev.Rel -> {
                if (learning) {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastRelLog > 800) { lastRelLog = now; log("입력: 마우스 이동  ←  ${item.src}") }
                } else onRel(item.dx, item.dy)
            }
        }
    }

    private fun setEnabledInternal(on: Boolean) {
        if (enabled == on) return
        enabled = on
        if (!on) releaseAll()
        scene = 0
        syncReaders(false)
        onEnabled(on)
    }

    /** 현재 상태에 맞게 장치를 열고/독점한다 */
    private fun syncReaders(rescan: Boolean) {
        if (rescan || devices.isEmpty()) devices = InputDevices.scan(cfg.forcePads)
        val want = HashMap<String, Pair<DevInfo, Boolean>>() // path → (장치, 독점여부)
        for (d in devices) {
            var open = false; var grab = false
            if (d.isPad) { open = true; if (enabled || learning) grab = true }
            if (d.isKbd) { open = true; if ((enabled && cfg.usesKeyboard) || learning) grab = true }
            if (d.isMouse) {
                if (enabled && cfg.usesMouse && mouseAim) { open = true; grab = true }
                else if (learning) open = true
            }
            if (open) want[d.path] = d to grab
        }
        // 필요 없거나 독점 상태가 바뀐 장치는 닫는다
        val it = readers.entries.iterator()
        val closing = ArrayList<DeviceReader>()
        while (it.hasNext()) {
            val (path, r) = it.next()
            val w = want[path]
            if (w == null || w.second != r.grab || !r.alive || r.dev.name != w.first.name) { r.stop(); closing += r; it.remove() }
        }
        // 이전 리더가 장치를 놓아야 새로 독점할 수 있다
        closing.forEach { r -> if (want.containsKey(r.dev.path)) r.join(500) }
        for ((path, w) in want) {
            if (readers.containsKey(path)) continue
            val r = DeviceReader(w.first, w.second, { ev -> q.offer(ev) }, log)
            readers[path] = r
            r.start()
        }
    }

    // ───────────────────────── 입력 처리 ─────────────────────────

    private fun inScene(c: EC) = c.scene == -1 || c.scene == scene

    private fun onButton(k: Int, down: Boolean) {
        if (down) pressed.add(k) else pressed.remove(k)

        if (learning) {
            if (down) { onLearn(k); log("입력: ${com.personal.padmapper.model.Keys.name(k)}  ←  $lastSrc") }
            return
        }

        if (down && k in cfg.toggleKeys) { setEnabledInternal(!enabled); return }
        if (!enabled) return
        if (down && k in cfg.aimToggleKeys && cfg.usesMouse) {
            mouseAim = !mouseAim
            if (!mouseAim) cfg.controls.filter { it.source == "MOUSE" }.forEach { lift(it) }
            syncReaders(false)
            return
        }

        val inj = injector ?: return
        for (c in cfg.controls) {
            if (!inScene(c)) continue
            when (c.type) {
                "tap" -> if (c.matches(k)) {
                    if (down && c.ptr < 0) c.ptr = inj.down(c.x, c.y)
                    else if (!down) lift(c)
                }
                "macro" -> if (down && c.matches(k)) runMacro(c)
                "scene" -> if (down && c.matches(k)) { switchScene(c.target); return }
                "stick" -> if (c.source == "WASD" && k in c.keys) updateWasd(c)
            }
        }
    }

    private fun updateWasd(c: EC) {
        var x = 0f; var y = 0f
        if (c.keys[0] in pressed) y -= 1f
        if (c.keys[1] in pressed) y += 1f
        if (c.keys[2] in pressed) x -= 1f
        if (c.keys[3] in pressed) x += 1f
        val len = hypot(x, y)
        if (len > 0f) { x /= len; y /= len }
        driveStick(c, x, y, 0f)
    }

    private fun onStick(side: Int, x: Float, y: Float) {
        if (learning || !enabled) return
        val src = if (side == 0) "L" else "R"
        for (c in cfg.controls) {
            if (!inScene(c) || c.source != src) continue
            when (c.type) {
                "stick" -> driveStick(c, x, y, cfg.deadzone)
                "aim" -> {
                    val m = hypot(x, y)
                    if (m < cfg.deadzone) { c.vx = 0f; c.vy = 0f; lift(c) }
                    else {
                        val s = ((m - cfg.deadzone) / (1f - cfg.deadzone)).coerceIn(0f, 1f)
                        val curve = s * s // 미세 조준이 쉽도록 곡선 적용
                        c.vx = x / m * curve; c.vy = y / m * curve
                    }
                }
            }
        }
    }

    private fun driveStick(c: EC, x: Float, y: Float, dz: Float) {
        val inj = injector ?: return
        var m = hypot(x, y)
        if (m <= dz || m == 0f) { lift(c); return }
        var nx = x; var ny = y
        if (m > 1f) { nx /= m; ny /= m; m = 1f }
        val tx = c.x + nx * c.r
        val ty = c.y + ny * c.r
        if (c.ptr < 0) {
            c.ptr = inj.down(c.x, c.y)
            if (c.ptr < 0) return
        }
        inj.move(c.ptr, tx, ty)
    }

    private fun onRel(dx: Int, dy: Int) {
        if (learning || !enabled || !mouseAim) return
        val inj = injector ?: return
        for (c in cfg.controls) {
            if (!inScene(c) || c.type != "aim" || c.source != "MOUSE") continue
            moveAim(c, dx * c.sens * 0.8f, dy * c.sens * 0.8f, inj)
        }
    }

    private fun moveAim(c: EC, dx: Float, dy: Float, inj: TouchInjector) {
        if (dx == 0f && dy == 0f) return
        if (c.ptr < 0) {
            c.ptr = inj.down(c.x, c.y)
            if (c.ptr < 0) return
            c.px = c.x; c.py = c.y
        }
        var nx = c.px + dx; var ny = c.py + dy
        if (hypot(nx - c.x, ny - c.y) > c.r) {
            // 영역 끝에 닿으면 손가락을 떼고 중앙에서 다시 시작 (무한 회전)
            inj.up(c.ptr)
            c.ptr = inj.down(c.x, c.y)
            if (c.ptr < 0) return
            nx = c.x + dx; ny = c.y + dy
        }
        c.px = nx; c.py = ny
        c.lastMove = SystemClock.uptimeMillis()
        inj.move(c.ptr, nx, ny)
    }

    private fun needsTick(): Boolean =
        cfg.controls.any { it.type == "aim" && (it.vx != 0f || it.vy != 0f || (it.source == "MOUSE" && it.ptr >= 0)) }

    private var lastTick = 0L

    private fun tick() {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastTick == 0L) 0.008f else min((now - lastTick) / 1000f, 0.05f)
        lastTick = now
        val inj = injector ?: return
        if (enabled && !learning) {
            val speed = cfg.screenH * 0.9f // 감도 1 일 때 초당 이동 픽셀
            for (c in cfg.controls) {
                if (c.type != "aim" || !inScene(c)) continue
                if (c.vx != 0f || c.vy != 0f) moveAim(c, c.vx * speed * c.sens * dt, c.vy * speed * c.sens * dt, inj)
                if (c.source == "MOUSE" && c.ptr >= 0 && now - c.lastMove > 350) lift(c)
            }
        }
        // 매크로 진행
        if (macroQueue.isNotEmpty()) {
            val due = macroQueue.filter { it[0] <= now }.sortedBy { it[0] }
            for (a in due) {
                macroQueue.remove(a)
                val run = macroRuns[a[2].toInt()] ?: continue
                val (c, ptrs) = run
                val si = a[3].toInt()
                val st = c.steps[si]
                if (a[1] == 0L) ptrs[si] = inj.down(st[0], st[1])
                else if (ptrs[si] >= 0) { inj.up(ptrs[si]); ptrs[si] = -1 }
            }
            macroRuns.keys.filter { id -> macroQueue.none { it[2].toInt() == id } }.forEach { macroRuns.remove(it) }
        }
    }

    private fun runMacro(c: EC) {
        if (c.steps.isEmpty()) return
        val id = ++macroSeq
        macroRuns[id] = c to IntArray(c.steps.size) { -1 }
        var t = SystemClock.uptimeMillis()
        c.steps.forEachIndexed { i, s ->
            macroQueue += longArrayOf(t, 0, id.toLong(), i.toLong())
            macroQueue += longArrayOf(t + s[2].toLong(), 1, id.toLong(), i.toLong())
            t += (s[2] + s[3]).toLong()
        }
    }

    private fun switchScene(target: Int) {
        releaseAll()
        scene = target
        log("장면 전환: ${target + 1}")
    }

    private fun lift(c: EC) {
        if (c.ptr >= 0) { injector?.up(c.ptr); c.ptr = -1 }
    }

    private fun releaseAll() {
        for (c in cfg.controls) { c.ptr = -1; c.vx = 0f; c.vy = 0f }
        macroQueue.clear(); macroRuns.clear()
        injector?.releaseAll()
    }
}
