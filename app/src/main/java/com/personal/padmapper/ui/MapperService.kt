package com.personal.padmapper.ui

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
import com.personal.padmapper.R
import com.personal.padmapper.model.Profile
import kotlin.math.abs

/**
 * 상시 실행 서비스: Shizuku 엔진 연결, 떠있는 버튼, 플레이 중 배치 표시,
 * 화면 모드(데스크탑 모드 on/off) 변화 감지, 게임별 프로필 자동 전환.
 */
class MapperService : Service(), Bridge.L {
    companion object {
        const val ACTION_TOGGLE = "toggle"
        const val ACTION_EDIT = "edit"
        const val ACTION_STOP = "stop"
        const val ACTION_RELOAD = "reload"
        const val ACTION_HIDE_OVERLAY = "hide_overlay"
        const val EXTRA_PROFILE = "profile"
        private const val CH = "mapper"
        var running = false; private set
        /** 지금 쓰는 화면 모드 키 (메인 화면에서 프리셋 초기화할 때 사용) */
        var currentSig = ""; private set
    }

    private lateinit var store: Store
    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())
    private var bubble: TextView? = null
    private var bubbleLp: WindowManager.LayoutParams? = null
    private var bubbleWm: WindowManager? = null
    private var hudWm: WindowManager? = null
    private var hud: HudView? = null
    private var editor: EditorOverlay? = null
    private var currentProfileId = ""
    private var fgPkg = ""
    private var fgDisplay = 0
    private var overlayDisplay = -1
    private var ovCtx: Context? = null
    /** true 면 화면공유/미러링 호환을 위해 오버레이(떠있는 버튼/배치 표시)를 사용자가 일부러 숨긴 상태.
     *  이 동안은 화면 모드 전환 등으로 오버레이가 저절로 다시 뜨지 않는다 — [toggleOverlayVisibility] 로만 되돌아온다 */
    private var overlayHidden = false
    private var hudVisibleBeforeHide = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) { main.postDelayed({ checkScreen() }, 500) }
        override fun onDisplayRemoved(id: Int) { if (fgDisplay == id) fgDisplay = 0; main.postDelayed({ checkScreen() }, 300) }
        override fun onDisplayChanged(id: Int) { main.postDelayed({ checkScreen() }, 300) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        store = Store(this)
        wm = getSystemService(WindowManager::class.java)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "키싱크", NotificationManager.IMPORTANCE_LOW))
        val n = notification()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
        Bridge.add(this)
        getSystemService(DisplayManager::class.java).registerDisplayListener(displayListener, main)
        if (!Bridge.bind()) toastLong("Shizuku 가 실행 중이 아니거나 권한이 없어요")
        else if (Bridge.service != null) onConnected()
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> toggle()
            ACTION_EDIT -> openEditor(intent.getStringExtra(EXTRA_PROFILE))
            ACTION_STOP -> { stopSelf(); return START_NOT_STICKY }
            ACTION_RELOAD -> { pushConfig(true); refreshBubble() }
            ACTION_HIDE_OVERLAY -> toggleOverlayVisibility()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        Bridge.setEnabled(false)
        Bridge.remove(this)
        Bridge.unbind()
        try { getSystemService(DisplayManager::class.java).unregisterDisplayListener(displayListener) } catch (_: Throwable) { }
        removeHud()
        bubble?.let { try { bubbleWm?.removeView(it) } catch (_: Throwable) { } }
        bubble = null
        super.onDestroy()
    }

    // ───────────────────────── 엔진 연결 ─────────────────────────

    override fun onConnected() { pushConfig(true); refreshBubble() }
    override fun onDisconnected() { refreshBubble(); updateNotification() }

    override fun onEnabled(on: Boolean) {
        refreshBubble(); updateNotification()
        if (on) showHud() else removeHud()
    }

    /** 오버레이 숨기기/보이기 전용 단축키(기본 F11)가 눌렸을 때 — Shizuku 엔진에서 날아온다 */
    override fun onOverlayToggleRequested() = toggleOverlayVisibility()

    override fun onForeground(pkg: String) {
        val parts = pkg.split("|")
        val p = parts[0]
        if (p == packageName || p.startsWith("com.android.systemui")) return
        fgPkg = p
        fgDisplay = parts.getOrNull(1)?.toIntOrNull() ?: 0
        pushConfig(false)
    }

    /** 터치·오버레이를 보낼 디스플레이 */
    private fun targetDisplay(): Int {
        val ext = Screen.externalDisplays(this)
        return when (store.displayMode) {
            "main" -> 0
            "ext" -> ext.firstOrNull()?.displayId ?: 0
            else -> if (fgDisplay == 0 || ext.any { it.displayId == fgDisplay }) fgDisplay else 0
        }
    }

    /** 디스플레이별 오버레이용 Context */
    private fun overlayContext(id: Int): Context {
        if (id == overlayDisplay && ovCtx != null) return ovCtx!!
        val dm = getSystemService(DisplayManager::class.java)
        val d = dm.getDisplay(id) ?: dm.getDisplay(0)
        val dc = createDisplayContext(d)
        val c = if (Build.VERSION.SDK_INT >= 30) dc.createWindowContext(overlayType, null) else dc
        ovCtx = c; overlayDisplay = d.displayId
        return c
    }

    private val owm: WindowManager get() = overlayContext(targetDisplay()).getSystemService(WindowManager::class.java)

    /** 게임 화면이 바뀌면 떠있는 버튼/배치 표시를 그 화면으로 옮긴다 */
    private fun moveOverlaysIfNeeded() {
        val t = targetDisplay()
        if (t == overlayDisplay && bubble != null) return
        val hadHud = hud != null
        removeHud()
        bubble?.let { b -> try { bubbleWm?.removeView(b) } catch (_: Throwable) { } }
        bubble = null
        overlayContext(t)
        showBubble()
        if (hadHud || Bridge.enabled) showHud()
    }

    private fun currentProfile(): Profile {
        val list = store.profiles()
        return list.firstOrNull { it.pkg.isNotEmpty() && it.pkg == fgPkg }
            ?: list.firstOrNull { it.id == store.activeId } ?: list.first()
    }

    /** 현재 게임/화면 모드에 맞는 설정을 엔진에 보낸다 */
    private fun pushConfig(force: Boolean) {
        val pr = currentProfile()
        val scr = Screen.info(this, targetDisplay())
        moveOverlaysIfNeeded()
        if (!force && pr.id == currentProfileId && scr.sig == currentSig) return
        val changedProfile = currentProfileId.isNotEmpty() && pr.id != currentProfileId
        currentProfileId = pr.id; currentSig = scr.sig
        Bridge.setConfig(ConfigBuilder.build(store, pr, scr))
        if (changedProfile) toast("프로필: ${pr.name}")
        // 프로필이 바뀌면 배치(컨트롤 위치)도 달라지므로, HUD 창 크기(바운딩 박스)도 다시 계산해야 한다
        if (changedProfile && hud != null) { removeHud(); showHud() } else hud?.invalidate()
        updateNotification()
    }

    private fun checkScreen() {
        val scr = Screen.info(this, targetDisplay())
        if (scr.sig == currentSig) return
        pushConfig(true)
        toast("화면 모드: ${Screen.name(this, store, scr)}")
        refreshBubble()
        if (hud != null) { removeHud(); showHud() }
    }

    private fun toggle() {
        if (Bridge.service == null) {
            if (!Bridge.bind()) toastLong("Shizuku 연결이 안 됐어요. Shizuku 앱을 실행해 주세요")
            return
        }
        Bridge.setEnabled(!Bridge.enabled)
    }

    // ───────────────────────── 편집기 ─────────────────────────

    private fun openEditor(profileId: String?) {
        if (editor != null) return
        if (!Settings.canDrawOverlays(this)) { toastLong("다른 앱 위에 표시 권한이 필요해요"); return }
        Bridge.setEnabled(false)
        val list = store.profiles()
        val pr = list.firstOrNull { it.id == profileId } ?: currentProfile()
        val scr = Screen.info(this, targetDisplay())
        bubble?.visibility = View.GONE
        editor = EditorOverlay(overlayContext(scr.displayId), store, pr, scr) { saved ->
            editor = null
            bubble?.visibility = View.VISIBLE
            if (saved) toast("저장했어요 (${Screen.name(this, store, scr)})")
            pushConfig(true)
        }.also { it.show() }
    }

    // ───────────────────────── 떠있는 버튼 ─────────────────────────

    /**
     * 매핑 ON/OFF 와는 별개로, 오버레이 창(떠있는 버튼 + 배치 표시) 자체를 통째로 숨기거나 되돌린다.
     * PC 화면공유·미러링 중에 안티치트가 "오버레이 창이 떠 있다는 사실 자체"에 반응해 화면을 검게
     * 바꾸는 게임(원스휴먼 등)에서, 매핑은 계속 켜둔 채로 오버레이만 잠깐 치우고 싶을 때 쓴다.
     * 단축키(설정 → 기본 F11)나 알림의 "오버레이 숨기기/보이기" 버튼으로 호출된다.
     * 숨긴 동안에는 화면 모드 전환 등으로 저절로 다시 뜨지 않는다([showBubble]/[showHud]의 가드 참고).
     */
    private fun toggleOverlayVisibility() {
        overlayHidden = !overlayHidden
        if (overlayHidden) {
            hudVisibleBeforeHide = hud != null
            removeHud()
            bubble?.let { try { bubbleWm?.removeView(it) } catch (_: Throwable) { } }
            bubble = null
            toastLong("오버레이를 숨겼어요 — 알림의 '오버레이 보이기' 또는 단축키로 되돌릴 수 있어요")
        } else {
            showBubble()
            if (hudVisibleBeforeHide) showHud()
            toast("오버레이를 다시 보여요")
        }
        updateNotification()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        if (overlayHidden || !Settings.canDrawOverlays(this) || bubble != null) return
        val size = dp(48)
        val v = TextView(overlayContext(targetDisplay())).apply {
            gravity = Gravity.CENTER; textSize = 12f; setTextColor(Color.WHITE)
            text = "OFF"
        }
        val lp = WindowManager.LayoutParams(
            size, size, overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = store.bubbleX; y = store.bubbleY }
        var dx = 0f; var dy = 0f; var sx = 0; var sy = 0; var moved = false; var longDone = false
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        val longPress = Runnable { longDone = true; openEditor(null) }
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dx = e.rawX; dy = e.rawY; sx = lp.x; sy = lp.y; moved = false; longDone = false
                    main.postDelayed(longPress, 600)
                }
                MotionEvent.ACTION_MOVE -> {
                    val mx = e.rawX - dx; val my = e.rawY - dy
                    if (abs(mx) > slop || abs(my) > slop) { moved = true; main.removeCallbacks(longPress) }
                    if (moved) { lp.x = sx + mx.toInt(); lp.y = sy + my.toInt(); try { bubbleWm?.updateViewLayout(v, lp) } catch (_: Throwable) { } }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(longPress)
                    if (moved) { store.bubbleX = lp.x; store.bubbleY = lp.y }
                    else if (!longDone && e.actionMasked == MotionEvent.ACTION_UP) toggle()
                }
            }
            true
        }
        bubble = v; bubbleLp = lp
        val w = owm
        bubbleWm = w
        w.addView(v, lp)
        refreshBubble()
    }

    private fun refreshBubble() {
        val v = bubble ?: return
        val on = Bridge.enabled
        val connected = Bridge.service != null
        v.text = when { !connected -> "!"; on -> "ON"; else -> "OFF" }
        v.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(when { !connected -> 0xCCB00020.toInt(); on -> 0xCC3D5AFE.toInt(); else -> 0x99000000.toInt() })
            setStroke(dp(2), Color.WHITE)
        }
        v.alpha = if (on) 0.55f else 0.9f
    }

    // ───────────────────────── 플레이 중 배치 표시 ─────────────────────────

    private inner class HudView(c: Context) : View(c) {
        private val painter = ControlPainter(c)
        private val loc = IntArray(2)
        override fun onDraw(cv: Canvas) {
            val pr = currentProfile()
            val scr = Screen.info(context, overlayDisplay.coerceAtLeast(0))
            val lay = pr.layouts[scr.sig] ?: return
            getLocationOnScreen(loc)
            // store.viewportMargin 을 함께 넘겨서, 화면공유/미러링 여백 보정이 켜져 있을 때 HUD에
            // 보이는 버튼 위치가 실제 터치가 주입되는 위치(ConfigBuilder.build, 같은 Letterbox 기준)와
            // 어긋나지 않게 한다.
            painter.draw(cv, lay, 0, scr.w.toFloat(), scr.h.toFloat(), loc[0].toFloat(), loc[1].toFloat(), 1f, null, store.viewportMargin)
        }
    }

    /**
     * 플레이 중 배치 표시(HUD) 오버레이. 예전에는 화면 전체(MATCH_PARENT)를 덮는 투명 창을 썼는데,
     * 안티치트가 있는 온라인 게임 중 일부는 화면 전체를 덮는 오버레이 창이 떠 있으면 PC 화면공유·
     * 미러링이 "일시 중지"되거나 검게 나오는 경우가 있어서(원스휴먼 등), 실제 컨트롤이 있는 영역만큼만
     * 창을 띄우도록 바꿨다. (이 앱은 FLAG_SECURE 를 어디에도 쓰지 않는다 — 그건 이미 확인했다)
     */
    private fun showHud() {
        if (overlayHidden || hud != null || !Settings.canDrawOverlays(this)) return
        val op = currentProfile().hudOpacity
        if (op <= 0.01f) return
        val scr = Screen.info(this, targetDisplay())
        val lay = ConfigBuilder.layoutFor(store, currentProfile(), scr)
        val v = HudView(overlayContext(targetDisplay()))
        val b = ControlPainter(v.context).bounds(lay, 0, scr.w.toFloat(), scr.h.toFloat(), store.viewportMargin) ?: return
        val lp = WindowManager.LayoutParams(
            b.width().toInt().coerceAtLeast(1), b.height().toInt().coerceAtLeast(1), overlayType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = b.left.toInt(); y = b.top.toInt() }
        // Android 12+ : 불투명도 0.8 초과 오버레이는 터치를 막으므로 제한
        lp.alpha = op.coerceAtMost(0.8f)
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        hud = v
        val w = owm
        hudWm = w
        w.addView(v, lp)
        // 떠있는 버튼을 위로
        bubble?.let { bb -> bubbleLp?.let { try { bubbleWm?.removeView(bb); w.addView(bb, it); bubbleWm = w } catch (_: Throwable) { } } }
    }

    private fun removeHud() {
        hud?.let { try { hudWm?.removeView(it) } catch (_: Throwable) { } }
        hud = null
    }

    // ───────────────────────── 알림 ─────────────────────────

    private fun pi(action: String, code: Int): PendingIntent =
        PendingIntent.getService(this, code, Intent(this, MapperService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val status = when {
            Bridge.service == null -> "Shizuku 연결 대기 중"
            Bridge.enabled -> "매핑 켜짐"
            else -> "매핑 꺼짐"
        } + if (overlayHidden) " · 오버레이 숨김" else ""
        val prName = try { currentProfile().name } catch (_: Throwable) { "" }
        return Notification.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("키싱크 · $status")
            .setContentText("프로필: $prName")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, if (Bridge.enabled) "끄기" else "켜기", pi(ACTION_TOGGLE, 1)).build())
            .addAction(Notification.Action.Builder(null, "배치 편집", pi(ACTION_EDIT, 2)).build())
            .addAction(Notification.Action.Builder(null, "종료", pi(ACTION_STOP, 3)).build())
            .addAction(Notification.Action.Builder(null, if (overlayHidden) "오버레이 보이기" else "오버레이 숨기기", pi(ACTION_HIDE_OVERLAY, 4)).build())
            .build()
    }

    private fun updateNotification() {
        if (!running) return
        getSystemService(NotificationManager::class.java).notify(1, notification())
    }

    private fun toast(s: String) = main.post { applicationContext.toast(s) }
    private fun toastLong(s: String) = main.post {
        android.widget.Toast.makeText(applicationContext, s, android.widget.Toast.LENGTH_LONG).show()
    }
}
