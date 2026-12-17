package com.personal.padmapper.engine

import android.content.Context
import android.os.Build
import android.util.Log
import com.personal.padmapper.IMapperListener
import com.personal.padmapper.IMapperService
import org.lsposed.hiddenapibypass.HiddenApiBypass
import kotlin.system.exitProcess

/** Shizuku 가 shell(ADB) 권한으로 띄우는 별도 프로세스 서비스 */
class MapperUserService : IMapperService.Stub {
    @Volatile private var listener: IMapperListener? = null
    private val engine: MapperEngine

    constructor() : super() { engine = create() }


    constructor(@Suppress("UNUSED_PARAMETER") context: Context) : super() { engine = create() }

    private fun create(): MapperEngine {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try { HiddenApiBypass.addHiddenApiExemptions("") } catch (_: Throwable) { }
        }
        return MapperEngine(
            onLearn = { k -> try { listener?.onLearn(k) } catch (_: Throwable) { } },
            onEnabled = { on -> try { listener?.onEnabledChanged(on) } catch (_: Throwable) { } },
            onForeground = { p -> try { listener?.onForegroundApp(p) } catch (_: Throwable) { } },
            onOverlayToggle = { try { listener?.onOverlayToggleRequested() } catch (_: Throwable) { } },
            log = { m -> Log.i("PadMapper", m); try { listener?.onLog(m) } catch (_: Throwable) { } }
        )
    }

    override fun destroy() { engine.stop(); exitProcess(0) }
    override fun exit() { destroy() }
    override fun setListener(l: IMapperListener?) { listener = l }
    override fun setConfig(json: String?) { engine.setConfig(json ?: "") }
    override fun setEnabled(on: Boolean) { engine.setEnabled(on) }
    override fun setLearning(on: Boolean) { engine.setLearning(on) }
    override fun listDevices(): String = engine.listDevices()
    override fun isEnabled(): Boolean = engine.enabled
    override fun startEngine() { engine.start() }
    override fun stopEngine() { engine.stop() }

    /** K2er 키매핑 폴더를 읽어 하나의 JSON 으로 돌려준다 (shell 권한이라 Android/data 를 읽을 수 있다) */
    override fun readK2er(): String {
        val out = org.json.JSONObject()
        val base = java.io.File("/sdcard/Android/data/com.k2tap.master/files")
        val km = java.io.File(base, "keymaps")
        try {
            val apps = java.io.File(km, "apps.json")
            val apps2 = java.io.File(base, "installed_apps/apps.json")
            val a = when {
                apps.canRead() -> org.json.JSONArray(apps.readText())
                else -> org.json.JSONArray()
            }
            // 이름 보충용: 설치 앱 목록
            if (apps2.canRead()) try {
                val all = org.json.JSONArray(apps2.readText())
                for (i in 0 until all.length()) a.put(all.getJSONObject(i))
            } catch (_: Throwable) { }
            out.put("apps", a)
            val maps = org.json.JSONObject()
            km.listFiles()?.filter { it.isDirectory }?.forEach { dir ->
                val slots = org.json.JSONObject()
                dir.listFiles()?.filter { it.name.endsWith(".json") }?.forEach { f ->
                    val t = try { f.readText() } catch (_: Throwable) { "" }
                    if (t.trim().startsWith("{")) slots.put(f.name.removeSuffix(".json"), t)
                }
                if (slots.length() > 0) maps.put(dir.name, slots)
            }
            out.put("keymaps", maps)
            out.put("found", km.exists())
        } catch (t: Throwable) {
            out.put("error", t.message ?: "읽기 실패")
        }
        return out.toString()
    }
}
