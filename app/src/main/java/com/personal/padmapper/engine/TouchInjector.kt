package com.personal.padmapper.engine

import android.os.IBinder
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import java.lang.reflect.Method

/** 가상 멀티터치. 숨겨진 IInputManager.injectInputEvent 를 shell 권한으로 호출한다. */
class TouchInjector(private val log: (String) -> Unit) {
    private val im: Any
    private val inject: Method

    init {
        val sm = Class.forName("android.os.ServiceManager")
        val binder = sm.getMethod("getService", String::class.java).invoke(null, "input") as IBinder
        val stub = Class.forName("android.hardware.input.IInputManager\$Stub")
        im = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        inject = im.javaClass.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
    }

    /** 터치를 넣을 디스플레이 (0 = 태블릿 화면, 그 외 = 외부 모니터 등) */
    @Volatile var displayId = 0

    private val setDisplay: Method? = try {
        MotionEvent::class.java.getMethod("setDisplayId", Int::class.javaPrimitiveType)
    } catch (_: Throwable) { null }

    private class P(val id: Int, var x: Float, var y: Float)

    private val active = ArrayList<P>()
    private var downTime = 0L

    val count get() = active.size

    private fun freeId(): Int {
        for (i in 0 until 10) if (active.none { it.id == i }) return i
        return -1
    }

    /** 새 손가락을 누르고 id 를 돌려준다 (-1 이면 실패) */
    fun down(x: Float, y: Float): Int {
        val id = freeId()
        if (id < 0) return -1
        active.add(P(id, x, y))
        val now = SystemClock.uptimeMillis()
        if (active.size == 1) {
            downTime = now
            send(MotionEvent.ACTION_DOWN, now)
        } else {
            val idx = active.size - 1
            send(MotionEvent.ACTION_POINTER_DOWN or (idx shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), now)
        }
        return id
    }

    fun move(id: Int, x: Float, y: Float) {
        val p = active.firstOrNull { it.id == id } ?: return
        p.x = x; p.y = y
        send(MotionEvent.ACTION_MOVE, SystemClock.uptimeMillis())
    }

    fun up(id: Int) {
        val idx = active.indexOfFirst { it.id == id }
        if (idx < 0) return
        val now = SystemClock.uptimeMillis()
        if (active.size == 1) send(MotionEvent.ACTION_UP, now)
        else send(MotionEvent.ACTION_POINTER_UP or (idx shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), now)
        active.removeAt(idx)
    }

    fun releaseAll() {
        while (active.isNotEmpty()) up(active.last().id)
    }

    private fun send(action: Int, now: Long) {
        val n = active.size
        val props = Array(n) { MotionEvent.PointerProperties().apply { id = active[it].id; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val coords = Array(n) {
            MotionEvent.PointerCoords().apply {
                x = active[it].x; y = active[it].y; pressure = 1f; size = 0.05f
                touchMajor = 12f; touchMinor = 12f
            }
        }
        val ev = MotionEvent.obtain(
            downTime, now, action, n, props, coords, 0, 0, 1f, 1f,
            0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        if (displayId != 0) try { setDisplay?.invoke(ev, displayId) } catch (_: Throwable) { }
        try {
            inject.invoke(im, ev, 0) // INJECT_INPUT_EVENT_MODE_ASYNC
        } catch (t: Throwable) {
            log("터치 주입 실패: ${t.cause?.message ?: t.message}")
        } finally {
            ev.recycle()
        }
    }
}
