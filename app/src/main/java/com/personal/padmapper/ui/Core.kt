package com.personal.padmapper.ui

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import com.personal.padmapper.BuildConfig
import com.personal.padmapper.IMapperListener
import com.personal.padmapper.IMapperService
import com.personal.padmapper.engine.MapperUserService
import com.personal.padmapper.model.CType
import com.personal.padmapper.model.Layout
import com.personal.padmapper.model.Letterbox
import com.personal.padmapper.model.Presets
import com.personal.padmapper.model.Profile
import com.personal.padmapper.model.ScreenCalibration
import org.json.JSONArray
import org.json.JSONObject
import rikka.shizuku.Shizuku
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.min

/** 설정/프로필 저장소 (항상 최신 값을 읽는다) */
class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("padmapper", Context.MODE_PRIVATE)

    fun profiles(): MutableList<Profile> {
        val s = p.getString("profiles", null)
        val list = mutableListOf<Profile>()
        if (s != null) {
            val a = JSONArray(s)
            for (i in 0 until a.length()) list += Profile.fromJson(a.getJSONObject(i))
        }
        if (list.isEmpty()) {
            val pr = Profile(UUID.randomUUID().toString(), "기본 (FPS)")
            pr.layouts["*"] = Presets.build(1)
            list += pr
            saveProfiles(list)
            activeId = pr.id
        }
        return list
    }

    fun saveProfiles(list: List<Profile>) {
        val a = JSONArray(); list.forEach { a.put(it.toJson()) }
        p.edit().putString("profiles", a.toString()).apply()
    }

    fun saveProfile(pr: Profile) {
        val list = profiles()
        val i = list.indexOfFirst { it.id == pr.id }
        if (i >= 0) list[i] = pr else list += pr
        saveProfiles(list)
    }

    var activeId: String
        get() = p.getString("active", "") ?: ""
        set(v) { p.edit().putString("active", v).apply() }

    fun active(): Profile {
        val list = profiles()
        return list.firstOrNull { it.id == activeId } ?: list.first()
    }

    var toggleKeys: IntArray
        get() = ints("toggleKeys", intArrayOf(316, 88))
        set(v) = putInts("toggleKeys", v)

    var aimToggleKeys: IntArray
        get() = ints("aimToggleKeys", intArrayOf(41))
        set(v) = putInts("aimToggleKeys", v)

    /** 매핑 ON/OFF 와 별개로 오버레이(떠있는 버튼/배치 표시) 자체를 숨기고 다시 보이는 단축키. 기본값 F11 */
    var overlayToggleKeys: IntArray
        get() = ints("overlayToggleKeys", intArrayOf(87))
        set(v) = putInts("overlayToggleKeys", v)

    var bubbleX: Int
        get() = p.getInt("bx", 40)
        set(v) { p.edit().putInt("bx", v).apply() }
    var bubbleY: Int
        get() = p.getInt("by", 240)
        set(v) { p.edit().putInt("by", v).apply() }

    var forcePads: Set<String>
        get() = p.getStringSet("forcePads", emptySet())?.toSet() ?: emptySet()
        set(v) { p.edit().putStringSet("forcePads", v).apply() }

    /** 터치 대상 화면: auto(게임이 뜬 화면) / main(태블릿) / ext(외부 모니터) */
    var displayMode: String
        get() = p.getString("displayMode", "auto") ?: "auto"
        set(v) { p.edit().putString("displayMode", v).apply() }

    /**
     * 화면공유·미러링 중 생기는 레터박스(상하/좌우 여백) 비율. 0f = 보정 없음(기존과 동일,
     * 화면 전체를 그대로 씀). 각 축(가로/세로) 크기에 대한 비율로, 양쪽에 똑같이 적용된다
     * (예: 0.1 이면 화면 폭의 10%를 왼쪽에, 10%를 오른쪽에 비워 둔다).
     * [ConfigBuilder.build]가 이 값으로 모든 버튼/매크로 좌표를 "화면 전체" 대신 "여백을 뺀
     * 유효 영역" 기준으로 계산하고, 엔진에도 함께 보내서 시점 드래그가 여백 쪽으로 밀리거나
     * 화면 경계 밖으로 나가지 않게 한다.
     */
    var viewportMargin: Float
        get() = p.getFloat("viewportMargin", 0f).coerceIn(0f, 0.3f)
        set(v) { p.edit().putFloat("viewportMargin", v.coerceIn(0f, 0.3f)).apply() }

    fun modeName(sig: String): String? = p.getString("mode_$sig", null)
    fun setModeName(sig: String, name: String) { p.edit().putString("mode_$sig", name).apply() }

    // ── 자가 업데이트 저장 값들: 두 저장소(Grand-Library/keymaping) 공통 릴리스 계약(SSOT: Grand-Library RELEASE_CONTRACT.md)의
    // "저장 네임스페이스" 규칙에 맞춰 "keymaping_updater:" 접두사를 쓴다. 접두사 도입 전에 이미
    // 저장돼 있던 값을 잃지 않도록, 새 키가 비어 있으면(최초 1회) 옛 키 값을 그대로 읽어 이관한다
    // (아래 getOrMigrate* 헬퍼). 새로 쓸 때는 항상 새 키로만 저장한다.
    private fun updaterKey(name: String) = "keymaping_updater:$name"

    private fun getOrMigrateBoolean(name: String, legacyName: String, def: Boolean): Boolean {
        val newKey = updaterKey(name)
        if (p.contains(newKey)) return p.getBoolean(newKey, def)
        return p.getBoolean(legacyName, def)
    }
    private fun getOrMigrateLong(name: String, legacyName: String, def: Long): Long {
        val newKey = updaterKey(name)
        if (p.contains(newKey)) return p.getLong(newKey, def)
        return p.getLong(legacyName, def)
    }
    private fun getOrMigrateString(name: String, legacyName: String, def: String): String {
        val newKey = updaterKey(name)
        if (p.contains(newKey)) return p.getString(newKey, def) ?: def
        return p.getString(legacyName, def) ?: def
    }

    /** 앱 시작 시 GitHub Releases 에서 자동으로 업데이트를 확인할지 */
    var autoUpdateCheck: Boolean
        get() = getOrMigrateBoolean("autoUpdateCheck", "autoUpdateCheck", true)
        set(v) { p.edit().putBoolean(updaterKey("autoUpdateCheck"), v).apply() }

    /** 마지막으로 업데이트를 확인한 시각 (epoch millis, 0 = 확인한 적 없음) */
    var lastUpdateCheckAt: Long
        get() = getOrMigrateLong("lastUpdateCheckAt", "lastUpdateCheckAt", 0L)
        set(v) { p.edit().putLong(updaterKey("lastUpdateCheckAt"), v).apply() }

    /** 마지막 GitHub Releases 응답의 ETag — If-None-Match 로 보내서 304 Not Modified 시 재다운로드를 피한다 */
    var lastReleaseEtag: String
        get() = getOrMigrateString("lastReleaseEtag", "lastReleaseEtag", "")
        set(v) { p.edit().putString(updaterKey("lastReleaseEtag"), v).apply() }

    /** 위 ETag 와 짝을 이루는 원본 JSON 응답 캐시. 304 응답일 때 이 캐시를 다시 파싱해서 쓴다 */
    var lastReleaseJson: String
        get() = getOrMigrateString("lastReleaseJson", "lastReleaseJson", "")
        set(v) { p.edit().putString(updaterKey("lastReleaseJson"), v).apply() }

    /** GitHub API 가 403(Rate Limit)/429 를 준 뒤, 이 시각(epoch millis)까지는 재요청을 쉰다 */
    var updateCheckCooldownUntil: Long
        get() = getOrMigrateLong("updateCheckCooldownUntil", "updateCheckCooldownUntil", 0L)
        set(v) { p.edit().putLong(updaterKey("updateCheckCooldownUntil"), v).apply() }

    /**
     * 설치 인텐트를 막 띄운 APK 파일의 경로. 앱이 다시 시작될 때(설치 완료 후 재실행 포함)
     * [com.personal.padmapper.update.UpdateManager.cleanupStaleDownloads]가 이 경로를 보고
     * "이미 설치를 넘겼으니 더 들고 있을 이유가 없는" 캐시 APK 를 정리한다. 빈 문자열 = 없음.
     */
    var lastInstallRequestedApkPath: String
        get() = p.getString(updaterKey("lastInstallRequestedApkPath"), "") ?: ""
        set(v) { p.edit().putString(updaterKey("lastInstallRequestedApkPath"), v).apply() }

    private fun ints(k: String, def: IntArray): IntArray {
        val s = p.getString(k, null) ?: return def
        return s.split(",").mapNotNull { it.trim().toIntOrNull() }.toIntArray()
    }

    private fun putInts(k: String, v: IntArray) { p.edit().putString(k, v.joinToString(",")).apply() }
}

/** 화면 모드 (레노버 데스크탑 모드 on/off 등) 구분 */
object Screen {
    class Info(val w: Int, val h: Int, val dpi: Int, val displayId: Int = 0) {
        val sig get() = "${w}x${h}@$dpi" + if (displayId != 0) "-ext" else ""
        val short get() = min(w, h)
    }

    fun info(ctx: Context, displayId: Int = 0): Info {
        val dm = ctx.getSystemService(DisplayManager::class.java)
        val d = dm.getDisplay(displayId) ?: dm.getDisplay(Display.DEFAULT_DISPLAY)
        val m = DisplayMetrics()
        @Suppress("DEPRECATION") d.getRealMetrics(m)
        return Info(m.widthPixels, m.heightPixels, m.densityDpi, d.displayId)
    }

    /** 외부 모니터(HDMI 등) 디스플레이 번호들 */
    fun externalDisplays(ctx: Context): List<Display> =
        ctx.getSystemService(DisplayManager::class.java).displays.filter { it.displayId != Display.DEFAULT_DISPLAY }

    /** 데스크탑 모드는 보통 화면 배율(dpi)을 낮춘다 → 기본 dpi 보다 낮으면 데스크탑 모드로 추정 */
    fun guessName(i: Info): String {
        if (i.displayId != 0) return "외부 모니터 (${i.w}×${i.h})"
        val base = DisplayMetrics.DENSITY_DEVICE_STABLE
        val mode = if (i.dpi < base - 8) "데스크탑 모드" else "태블릿 모드"
        val orient = if (i.w >= i.h) "가로" else "세로"
        return "$mode ($orient)"
    }

    fun name(ctx: Context, store: Store, i: Info = info(ctx)): String = store.modeName(i.sig) ?: guessName(i)
}

/** 프로필 + 현재 화면 → 엔진 설정 JSON (픽셀 좌표) */
object ConfigBuilder {
    fun build(store: Store, pr: Profile, scr: Screen.Info): String {
        val lay = layoutFor(store, pr, scr)
        val w = scr.w.toFloat(); val h = scr.h.toFloat(); val s = scr.short.toFloat()
        // 화면공유/미러링 중 생기는 레터박스 여백 보정: 버튼/매크로 좌표를 화면 "전체" 대신,
        // 여백을 뺀 "유효 영역" 기준으로 계산한다(순수 로직은 ScreenCalibration.kt 옆의
        // Letterbox.kt 에 분리돼 있어 단위 테스트가 가능하다). viewportMargin == 0 이면 기존과
        // 완전히 동일(화면 전체 사용).
        val margin = store.viewportMargin
        fun px(x: Float) = Letterbox.map(x, w, margin)
        fun py(y: Float) = Letterbox.map(y, h, margin)
        val cs = JSONArray()
        for (c in lay.controls) {
            val o = JSONObject()
                .put("type", c.type).put("x", px(c.x).toDouble()).put("y", py(c.y).toDouble())
                .put("key", c.key).put("key2", c.key2).put("source", c.source)
                .put("keys", JSONArray(c.keys.toList()))
                .put("r", (c.size * s).toDouble()).put("sens", c.sens.toDouble())
                .put("scene", c.scene).put("target", c.target)
            if (c.type == CType.MACRO) {
                val st = JSONArray()
                c.steps.forEach {
                    st.put(JSONObject().put("x", px(it.x).toDouble()).put("y", py(it.y).toDouble())
                        .put("hold", it.hold).put("delay", it.delay))
                }
                o.put("steps", st).put("macroMode", c.macroMode)
            }
            cs.put(o)
        }
        return JSONObject()
            .put("w", scr.w).put("h", scr.h).put("display", scr.displayId).put("deadzone", pr.deadzone.toDouble())
            .put("viewMargin", margin.toDouble())
            .put("toggleKeys", JSONArray(store.toggleKeys.toList()))
            .put("aimToggleKeys", JSONArray(store.aimToggleKeys.toList()))
            .put("overlayToggleKeys", JSONArray(store.overlayToggleKeys.toList()))
            .put("forcePads", JSONArray(store.forcePads.toList()))
            .put("controls", cs).toString()
    }

    /**
     * 화면 모드별 배치. 처음 보는 모드면 기존 배치를 복사해서 저장하되, 화면 크기/비율이 다르면
     * [ScreenCalibration] 으로 좌표를 자동 보정한다. 이미 이 화면 모드용 배치가 있으면(사용자가
     * 직접 조정했든, 예전에 자동으로 만들어졌든) 좌표는 절대 건드리지 않고 그대로 존중한다 —
     * 기준 화면 정보가 아직 없을 때만 지금 화면을 기준으로 메타데이터를 채워 넣는다.
     */
    fun layoutFor(store: Store, pr: Profile, scr: Screen.Info): Layout {
        val existing = pr.layouts[scr.sig]
        if (existing != null) {
            if (existing.refW <= 0 || existing.refH <= 0) {
                existing.refW = scr.w; existing.refH = scr.h
                store.saveProfile(pr)
            }
            return existing
        }

        val cur = ScreenCalibration.ScreenSize(scr.w, scr.h)
        val wildcard = pr.layouts["*"]
        val source = wildcard ?: pr.layouts.values.firstOrNull()

        val created = if (source != null) {
            val ref = if (source.refW > 0 && source.refH > 0) ScreenCalibration.ScreenSize(source.refW, source.refH) else null
            ScreenCalibration.calibrateLayout(source, ref, cur)
        } else Layout()
        created.refW = scr.w; created.refH = scr.h

        if (wildcard != null) pr.layouts.remove("*")
        pr.layouts[scr.sig] = created
        store.saveProfile(pr)
        return created
    }
}

/** Shizuku UserService 연결 관리 */
object Bridge {
    interface L {
        fun onConnected() {}
        fun onDisconnected() {}
        fun onLearn(key: Int) {}
        fun onEnabled(on: Boolean) {}
        fun onForeground(pkg: String) {}
        fun onLog(msg: String) {}
        /** 오버레이 숨기기/보이기 단축키(기본 F11)가 눌렸을 때 */
        fun onOverlayToggleRequested() {}
    }

    @Volatile var service: IMapperService? = null; private set
    var enabled = false; private set
    val logs = ArrayList<String>()
    private val listeners = CopyOnWriteArrayList<L>()
    private val main = Handler(Looper.getMainLooper())

    fun add(l: L) { listeners.addIfAbsent(l) }
    fun remove(l: L) { listeners.remove(l) }

    private val remote = object : IMapperListener.Stub() {
        override fun onLearn(key: Int) { main.post { listeners.forEach { it.onLearn(key) } } }
        override fun onEnabledChanged(on: Boolean) { main.post { enabled = on; listeners.forEach { it.onEnabled(on) } } }
        override fun onForegroundApp(pkg: String?) { main.post { listeners.forEach { it.onForeground(pkg ?: "") } } }
        override fun onOverlayToggleRequested() { main.post { listeners.forEach { it.onOverlayToggleRequested() } } }
        override fun onLog(msg: String?) {
            main.post {
                logs += msg ?: ""; while (logs.size > 30) logs.removeAt(0)
                listeners.forEach { it.onLog(msg ?: "") }
            }
        }
    }

    private val args by lazy {
        Shizuku.UserServiceArgs(ComponentName(BuildConfig.APPLICATION_ID, MapperUserService::class.java.name))
            .daemon(false)
            .processNameSuffix("engine")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null || !binder.pingBinder()) return
            val s = IMapperService.Stub.asInterface(binder)
            service = s
            try { s.setListener(remote); s.startEngine(); enabled = s.isEnabled } catch (_: Throwable) { }
            main.post { listeners.forEach { it.onConnected() } }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null; enabled = false
            main.post { listeners.forEach { it.onDisconnected() } }
        }
    }

    fun shizukuRunning(): Boolean = try { Shizuku.pingBinder() } catch (_: Throwable) { false }

    fun shizukuGranted(): Boolean = try {
        shizukuRunning() && !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) { false }

    fun bind(): Boolean {
        if (service != null) return true
        if (!shizukuGranted()) return false
        return try { Shizuku.bindUserService(args, conn); true } catch (_: Throwable) { false }
    }

    fun unbind() {
        try { service?.stopEngine() } catch (_: Throwable) { }
        try { Shizuku.unbindUserService(args, conn, true) } catch (_: Throwable) { }
        service = null; enabled = false
    }

    fun setEnabled(on: Boolean) { try { service?.setEnabled(on) } catch (_: Throwable) { } }
    fun setLearning(on: Boolean) { try { service?.setLearning(on) } catch (_: Throwable) { } }
    fun setConfig(json: String) { try { service?.setConfig(json) } catch (_: Throwable) { } }
    fun readK2er(): String = try { service?.readK2er() ?: "" } catch (_: Throwable) { "" }
    fun devices(): String = try { service?.listDevices() ?: "" } catch (_: Throwable) { "" }
}
