package com.personal.padmapper.engine

import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import com.personal.padmapper.model.Keys
import java.io.FileDescriptor
import kotlin.math.max
import kotlin.math.min

/** 엔진으로 보내는 정규화된 입력 이벤트 */
sealed class Ev {
    class Btn(val key: Int, val down: Boolean, val src: String = "") : Ev()
    class Stick(val side: Int, val x: Float, val y: Float) : Ev()  // side 0=왼쪽, 1=오른쪽
    class Rel(val dx: Int, val dy: Int, val src: String = "") : Ev()
    object Rescan : Ev()
}

/**
 * /dev/input/eventN 하나를 읽는 스레드.
 * grab=true 이면 EVIOCGRAB 으로 장치를 독점해서 게임/시스템이 원래 입력을 받지 않게 한다.
 */
class DeviceReader(
    val dev: DevInfo,
    val grab: Boolean,
    private val sink: (Ev) -> Unit,
    private val log: (String) -> Unit
) {
    @Volatile private var running = true
    private val thread = Thread({ run() }, "reader-${dev.path}")
    var grabbed = false; private set

    fun start() { thread.isDaemon = true; thread.start() }
    val alive get() = thread.isAlive
    fun stop() { running = false }
    fun join(ms: Long) { try { thread.join(ms) } catch (_: InterruptedException) { } }

    // 축 상태
    private val ranges = HashMap<Int, AbsRange>()
    private val axis = HashMap<Int, Int>()
    private val stickDirty = BooleanArray(2)
    private var trigAnalog = BooleanArray(2)
    private var trigDigital = BooleanArray(2)
    private var trigState = BooleanArray(2)
    private var hatX = 0; private var hatY = 0
    private var relX = 0; private var relY = 0

    private val rightX get() = if (dev.hasRx) 3 else 2
    private val rightY get() = if (dev.hasRx) 4 else 5

    private fun run() {
        val is64 = android.os.Process.is64Bit()
        val evSize = if (is64) 24 else 16
        val off = if (is64) 16 else 8
        var fd: FileDescriptor? = null
        try {
            fd = Os.open(dev.path, OsConstants.O_RDONLY or OsConstants.O_NONBLOCK, 0)
            if (grab) {
                grabbed = Grab.grab(fd)
                if (!grabbed) log("장치 독점 실패(다른 앱이 사용 중일 수 있음): ${dev.name}")
            }
            val buf = ByteArray(evSize * 64)
            val pfd = StructPollfd().apply { this.fd = fd; events = OsConstants.POLLIN.toShort() }
            while (running) {
                val r = Os.poll(arrayOf(pfd), 200)
                if (r <= 0) continue
                if (pfd.revents.toInt() and (OsConstants.POLLERR or OsConstants.POLLHUP or OsConstants.POLLNVAL) != 0) break
                val n = try { Os.read(fd, buf, 0, buf.size) } catch (e: android.system.ErrnoException) {
                    if (e.errno == OsConstants.EAGAIN) continue else throw e
                }
                if (n <= 0) break
                var i = 0
                while (i + evSize <= n) {
                    val type = u16(buf, i + off)
                    val code = u16(buf, i + off + 2)
                    val value = s32(buf, i + off + 4)
                    handle(type, code, value)
                    i += evSize
                }
            }
        } catch (t: Throwable) {
            if (running) log("장치 읽기 중단: ${dev.name} (${t.message}) → 다시 시도")
        } finally {
            try { if (fd != null) Os.close(fd) } catch (_: Throwable) { }
            if (running) {
                // 허브로 막 연결된 장치는 권한이 잠깐 늦게 설정될 수 있어서 1초 뒤 다시 시도
                try { Thread.sleep(1000) } catch (_: InterruptedException) { }
                sink(Ev.Rescan)
            }
        }
    }

    private fun u16(b: ByteArray, i: Int) = (b[i].toInt() and 0xff) or ((b[i + 1].toInt() and 0xff) shl 8)
    private fun s32(b: ByteArray, i: Int) =
        (b[i].toInt() and 0xff) or ((b[i + 1].toInt() and 0xff) shl 8) or
            ((b[i + 2].toInt() and 0xff) shl 16) or ((b[i + 3].toInt() and 0xff) shl 24)

    private fun handle(type: Int, code: Int, value: Int) {
        when (type) {
            0 -> { // EV_SYN: 묶음 끝 → 바뀐 스틱/마우스 이동을 한 번에 보낸다
                if (stickDirty[0]) { stickDirty[0] = false; sink(Ev.Stick(0, norm(0), norm(1))) }
                if (stickDirty[1]) { stickDirty[1] = false; sink(Ev.Stick(1, norm(rightX), norm(rightY))) }
                if (relX != 0 || relY != 0) { sink(Ev.Rel(relX, relY, dev.name)); relX = 0; relY = 0 }
            }
            1 -> { // EV_KEY
                if (value == 2) return // 자동 반복 무시
                val down = value != 0
                when (code) {
                    312 -> { trigDigital[0] = down; updTrig(0) }
                    313 -> { trigDigital[1] = down; updTrig(1) }
                    544 -> sink(Ev.Btn(Keys.HAT_UP, down))
                    545 -> sink(Ev.Btn(Keys.HAT_DOWN, down))
                    546 -> sink(Ev.Btn(Keys.HAT_LEFT, down))
                    547 -> sink(Ev.Btn(Keys.HAT_RIGHT, down))
                    in 320..335 -> if (dev.touchpad && code == 330) { tpTouch = down; tpLastX = Int.MIN_VALUE; tpLastY = Int.MIN_VALUE }
                    else -> sink(Ev.Btn(code, down, dev.name))
                }
            }
            2 -> { // EV_REL
                if (code == 0) relX += value else if (code == 1) relY += value
            }
            3 -> { // EV_ABS
                if (dev.touchpad) { touchpadAbs(code, value); return }
                axis[code] = value
                expand(code, value)
                when (code) {
                    0, 1 -> stickDirty[0] = true
                    16 -> { // HAT0X
                        val v = value.coerceIn(-1, 1)
                        if (v != hatX) {
                            if (hatX < 0) sink(Ev.Btn(Keys.HAT_LEFT, false)); if (hatX > 0) sink(Ev.Btn(Keys.HAT_RIGHT, false))
                            if (v < 0) sink(Ev.Btn(Keys.HAT_LEFT, true)); if (v > 0) sink(Ev.Btn(Keys.HAT_RIGHT, true))
                            hatX = v
                        }
                    }
                    17 -> { // HAT0Y
                        val v = value.coerceIn(-1, 1)
                        if (v != hatY) {
                            if (hatY < 0) sink(Ev.Btn(Keys.HAT_UP, false)); if (hatY > 0) sink(Ev.Btn(Keys.HAT_DOWN, false))
                            if (v < 0) sink(Ev.Btn(Keys.HAT_UP, true)); if (v > 0) sink(Ev.Btn(Keys.HAT_DOWN, true))
                            hatY = v
                        }
                    }
                    else -> {
                        if (code == rightX || code == rightY) stickDirty[1] = true
                        val lt = if (dev.hasRx) code == 2 || code == 10 else code == 10
                        val rt = if (dev.hasRx) code == 5 || code == 9 else code == 9
                        if (lt) { trigAnalog[0] = trigger(code) > if (trigAnalog[0]) 0.35f else 0.5f; updTrig(0) }
                        if (rt) { trigAnalog[1] = trigger(code) > if (trigAnalog[1]) 0.35f else 0.5f; updTrig(1) }
                    }
                }
            }
        }
    }

    // 터치패드 → 마우스 이동으로 변환
    private var tpTouch = false
    private var tpLastX = Int.MIN_VALUE
    private var tpLastY = Int.MIN_VALUE

    private fun touchpadAbs(code: Int, v: Int) {
        if (code != 0 && code != 1) return
        if (!tpTouch) return
        val r = dev.abs[code]
        val span = if (r != null && r.max > r.min) (r.max - r.min).toFloat() else 2000f
        val scale = 1600f / span // 패드 전체 폭을 1600 카운트 정도의 마우스 이동으로
        if (code == 0) {
            if (tpLastX != Int.MIN_VALUE) relX += ((v - tpLastX) * scale).toInt()
            tpLastX = v
        } else {
            if (tpLastY != Int.MIN_VALUE) relY += ((v - tpLastY) * scale).toInt()
            tpLastY = v
        }
    }

    private fun updTrig(i: Int) {
        val s = trigAnalog[i] || trigDigital[i]
        if (s != trigState[i]) { trigState[i] = s; sink(Ev.Btn(if (i == 0) Keys.TRIG_L else Keys.TRIG_R, s, dev.name)) }
    }

    private fun range(code: Int, v: Int): AbsRange {
        ranges[code]?.let { return it }
        val r = dev.abs[code]?.let { AbsRange(it.min, it.max) } ?: when {
            v < 0 -> AbsRange(-32768, 32767)
            v <= 255 -> AbsRange(0, 255)
            v <= 1023 -> AbsRange(0, 1023)
            v <= 4095 -> AbsRange(0, 4095)
            else -> AbsRange(0, 65535)
        }
        if (r.max <= r.min) { r.min = -32768; r.max = 32767 }
        ranges[code] = r
        return r
    }

    private fun expand(code: Int, v: Int) {
        val r = range(code, v)
        r.min = min(r.min, v); r.max = max(r.max, v)
    }

    /** -1..1 */
    private fun norm(code: Int): Float {
        val v = axis[code] ?: return 0f
        val r = range(code, v)
        val c = (r.min + r.max) / 2f
        val h = (r.max - r.min) / 2f
        if (h <= 0f) return 0f
        return ((v - c) / h).coerceIn(-1f, 1f)
    }

    /** 0..1 */
    private fun trigger(code: Int): Float {
        val v = axis[code] ?: return 0f
        val r = range(code, v)
        val span = (r.max - r.min).toFloat()
        if (span <= 0f) return 0f
        return ((v - r.min) / span).coerceIn(0f, 1f)
    }
}

/** EVIOCGRAB — 숨겨진 ioctl API 를 리플렉션으로 호출 */
object Grab {
    private const val EVIOCGRAB = 0x40044590

    fun grab(fd: FileDescriptor): Boolean {
        val intT = Int::class.javaPrimitiveType!!
        // 1) android.system.Os.ioctlInt(fd, cmd)
        try {
            val m = Os::class.java.getDeclaredMethod("ioctlInt", FileDescriptor::class.java, intT)
            m.isAccessible = true
            m.invoke(null, fd, EVIOCGRAB); return true
        } catch (_: Throwable) { }
        // 2) android.system.Os.ioctlInt(fd, cmd, Int32Ref)
        try {
            val refC = Class.forName("android.system.Int32Ref")
            val ref = refC.getConstructor(intT).newInstance(1)
            val m = Os::class.java.getDeclaredMethod("ioctlInt", FileDescriptor::class.java, intT, refC)
            m.isAccessible = true
            m.invoke(null, fd, EVIOCGRAB, ref); return true
        } catch (_: Throwable) { }
        // 3) libcore.io.Libcore.os
        try {
            val os = Class.forName("libcore.io.Libcore").getField("os").get(null)!!
            for (m in os.javaClass.methods) {
                if (m.name != "ioctlInt") continue
                m.isAccessible = true
                val p = m.parameterTypes
                if (p.size == 2) { m.invoke(os, fd, EVIOCGRAB); return true }
                if (p.size == 3) {
                    val ref = p[2].getConstructor(intT).newInstance(1)
                    m.invoke(os, fd, EVIOCGRAB, ref); return true
                }
            }
        } catch (_: Throwable) { }
        return false
    }
}
