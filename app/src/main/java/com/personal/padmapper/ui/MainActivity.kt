package com.personal.padmapper.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.FileProvider
import com.personal.padmapper.model.GamePresets
import com.personal.padmapper.model.Presets
import com.personal.padmapper.model.Profile
import com.personal.padmapper.model.ProfileBackup
import rikka.shizuku.Shizuku
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID

class MainActivity : Activity(), Bridge.L {
    private lateinit var store: Store
    private lateinit var root: LinearLayout

    private val permListener = Shizuku.OnRequestPermissionResultListener { _, _ -> runOnUiThread { render() } }
    private val binderListener = Shizuku.OnBinderReceivedListener { runOnUiThread { render() } }

    // 길이가 긴 섹션은 기본 접어 두고, 펼침 상태는 render() 를 다시 호출해도 유지한다.
    private var shortcutsExpanded = false
    private var howtoExpanded = false

    companion object { private const val REQ_IMPORT_BACKUP = 41 }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        root = Ui.vbox(this)
        setContentView(ScrollView(this).apply { addView(root) })
        Shizuku.addRequestPermissionResultListener(permListener)
        Shizuku.addBinderReceivedListenerSticky(binderListener)
        Bridge.add(this)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 9)
        // 지난 세션에서 중단된 채 오래(24시간+) 방치된 .part 조각, 6시간 넘은 완료 APK, 이미 설치
        // 인텐트를 띄운 적 있는 APK, 짝 잃은 .sha256 을 정리한다(릴리스 계약의 "시작 시 정리" 규칙).
        // 방금 받다 만 조각(이어받기 대상)은 아직 그만큼 오래되지 않았으므로 지워지지 않는다.
        com.personal.padmapper.update.UpdateManager.cleanupStaleDownloads(applicationContext, store)
        UpdateUi.autoCheckIfNeeded(this, store) { render() }
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permListener)
        Shizuku.removeBinderReceivedListener(binderListener)
        Bridge.remove(this)
        super.onDestroy()
    }

    override fun onResume() { super.onResume(); render() }
    override fun onConnected() = render()
    override fun onDisconnected() = render()
    override fun onEnabled(on: Boolean) = render()

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_IMPORT_BACKUP || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val text = try { contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }
            catch (_: Throwable) { null }
        if (text.isNullOrBlank()) { toast("파일을 읽지 못했어요"); return }
        importBackup(text)
    }

    private fun reloadService() {
        if (MapperService.running) startService(Intent(this, MapperService::class.java).setAction(MapperService.ACTION_RELOAD))
    }

    // ───────────────────────── 화면 구성 ─────────────────────────

    private fun section(t: String) {
        root.addView(Ui.text(this, t, 19f, true).apply { setPadding(0, dp(18), 0, dp(4)) })
    }

    private fun line(t: String, size: Float = 15f) = root.addView(Ui.text(this, t, size))

    private fun row(vararg btns: Pair<String, () -> Unit>) {
        val r = Ui.hbox(this)
        for ((t, f) in btns) r.addView(Ui.button(this, t, f), LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(r)
    }

    /** 섹션 사이에 넣는 얇은 구분선 (라이트/다크 테마 모두에서 은은하게 보이도록 반투명 회색) */
    private fun divider() {
        root.addView(View(this).apply {
            setBackgroundColor(0x33888888)
            layoutParams = LinearLayout.LayoutParams(-1, dp(1)).apply {
                topMargin = dp(8); bottomMargin = dp(8)
            }
        })
    }

    /**
     * 접고 펼 수 있는 섹션 제목. 누르면 expanded 상태를 뒤집고 다시 그린다.
     * 내용(body)은 펼쳐져 있을 때만 그린다 — 기본 접힘으로 메인 화면 세로 길이를 줄인다.
     */
    private fun accordion(t: String, expanded: Boolean, size: Float = 19f, onToggle: () -> Unit, body: () -> Unit) {
        val arrow = if (expanded) "▾" else "▸"
        root.addView(Ui.text(this, "$arrow $t" + if (!expanded) "  (눌러서 펼치기)" else "", size, true).apply {
            setPadding(0, dp(18), 0, dp(4))
            setOnClickListener { onToggle() }
        })
        if (expanded) body()
    }

    private fun render() {
        root.removeAllViews()
        root.addView(Ui.text(this, "키싱크 (KeySync)", 26f, true))
        line("게임패드 · 키보드 · 마우스를 화면 터치로 바꿔주는 개인용 앱 (광고 없음)", 13f)

        // 1. 준비 및 실행 — 권한 상태, 매퍼 시작/종료, 화면 모드·장치, 입력 테스트, 터치 대상 화면
        section("1. 준비 및 실행")
        val shizukuRunning = Bridge.shizukuRunning()
        val shizukuOk = Bridge.shizukuGranted()
        val overlayOk = Settings.canDrawOverlays(this)
        line(
            if (shizukuOk && overlayOk) "✓ 입력 주입 권한 모두 준비됐어요"
            else "⚠ 아래 항목을 확인해 주세요 — 입력 주입(게임패드/키보드/마우스 가로채기)에 필요해요",
            16f
        )
        line(when {
            !shizukuRunning -> "✗ Shizuku 가 실행 중이 아니에요"
            !shizukuOk -> "△ Shizuku 실행 중 · 권한 필요"
            else -> "✓ Shizuku 준비됨"
        })
        if (!shizukuOk) row(
            (if (shizukuRunning) "Shizuku 권한 허용" else "Shizuku 설치/실행") to {
                if (shizukuRunning) {
                    try { Shizuku.requestPermission(1) } catch (_: Throwable) { }
                } else openShizuku()
            }
        )
        line(if (overlayOk) "✓ 다른 앱 위에 표시 허용됨" else "✗ 다른 앱 위에 표시 권한 필요")
        if (!overlayOk) row("권한 열기" to {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })

        val status = when {
            !MapperService.running -> "중지됨"
            Bridge.service == null -> "실행 중 · Shizuku 연결 대기"
            Bridge.enabled -> "실행 중 · 매핑 켜짐"
            else -> "실행 중 · 매핑 꺼짐 (떠있는 버튼이나 단축키로 켜기)"
        }
        line("상태: $status")
        if (!MapperService.running) row("▶ 매퍼 시작" to { startMapper() })
        else row(
            (if (Bridge.enabled) "매핑 끄기" else "매핑 켜기") to { Bridge.setEnabled(!Bridge.enabled) },
            "■ 종료" to { startService(Intent(this, MapperService::class.java).setAction(MapperService.ACTION_STOP)); root.postDelayed({ render() }, 400) }
        )
        val scr = Screen.info(this)
        line("현재 화면 모드: ${Screen.name(this, store, scr)}  (${scr.w}×${scr.h}, ${scr.dpi}dpi)", 14f)
        line("※ 데스크탑 모드를 켜고 끄면 자동으로 감지해서, 모드별로 따로 저장된 배치를 써요.", 13f)
        row("모드 이름 바꾸기" to {
            input("이 화면 모드의 이름", Screen.name(this, store, scr)) { store.setModeName(scr.sig, it); render() }
        }, "연결된 장치" to { showDevices() })
        row("🎮 입력 테스트 (키보드·마우스·패드)" to { inputTest() })
        val ext = Screen.externalDisplays(this)
        val modeLabel = when (store.displayMode) { "main" -> "태블릿 화면"; "ext" -> "외부 모니터"; else -> "자동 (게임이 떠 있는 화면)" }
        line("터치 대상 화면: $modeLabel" +
            if (ext.isEmpty()) "\n   외부 모니터: 없음" else "\n   외부 모니터: " + ext.joinToString { "${it.name} (#${it.displayId})" }, 14f)
        row("터치 대상 화면 바꾸기" to {
            val opts = arrayOf("자동 (게임이 떠 있는 화면) — 추천", "항상 태블릿 화면", "항상 외부 모니터 (허브 HDMI)")
            Ui.show(AlertDialog.Builder(this).setTitle("터치를 넣을 화면").setItems(opts) { _, i ->
                store.displayMode = arrayOf("auto", "main", "ext")[i]; reloadService(); render()
            }, false)
        })
        val marginPct = (store.viewportMargin * 100).toInt()
        line(
            if (marginPct == 0) "화면공유/미러링 여백 보정: 없음"
            else "화면공유/미러링 여백 보정: 상하좌우 ${marginPct}%",
            14f
        )
        row("여백 보정 바꾸기" to {
            val opts = arrayOf("없음 (화면 꽉 채움) — 기본값", "작게 (3%)", "보통 (6%)", "크게 (10%)")
            val vals = floatArrayOf(0f, 0.03f, 0.06f, 0.10f)
            Ui.show(AlertDialog.Builder(this)
                .setTitle("화면공유·미러링 중 생기는 검은/흰 여백만큼 보정")
                .setMessage("외부 모니터나 화면공유 창에 여백(레터박스)이 생겨 버튼/시점 좌표가 밀리면, 여백 크기에 맞게 골라 주세요.")
                .setItems(opts) { _, i -> store.viewportMargin = vals[i]; reloadService(); render() }, false)
        })

        divider()

        // 2. 프로필 및 백업 — 빠른 전환, 프로필 목록·생성·가져오기, JSON 백업
        section("2. 프로필 및 백업")
        val list = store.profiles()
        val activeId = store.active().id
        if (list.size > 1) {
            line("빠른 전환 (눌러서 바로 사용)", 13f)
            val chipRow = Ui.hbox(this)
            for (p in list) {
                chipRow.addView(Ui.chip(this, p.name, p.id == activeId) {
                    store.activeId = p.id; reloadService(); render()
                })
            }
            root.addView(HorizontalScrollView(this).apply { addView(chipRow) })
        }
        for (p in list) {
            val game = if (p.pkg.isEmpty()) "수동 선택용" else "자동: ${appLabel(p.pkg)}"
            val tagsLine = if (p.tags.isNotEmpty()) " · 태그: " + p.tags.joinToString() else ""
            val t = TextView(this).apply {
                text = (if (p.id == activeId) "● " else "○ ") + p.name + "\n     " + game +
                    " · 화면 모드 ${p.layouts.size}개" + tagsLine
                textSize = 16f
                setPadding(0, dp(10), 0, dp(10))
                setOnClickListener { profileMenu(p) }
            }
            root.addView(t)
        }
        row("＋ 새 프로필" to { newProfile() }, "⇩ K2er 에서 가져오기" to { importK2er() })
        row("🎮 내장 게임 프리셋에서 만들기" to { pickGamePreset() })
        line("프로필을 누르면 편집/게임 연결/설정을 할 수 있어요. 게임을 연결하면 그 게임이 켜질 때 자동으로 바뀌어요.", 13f)
        row("⇪ 백업 내보내기 (JSON)" to { exportBackup() }, "⇩ 백업 가져오기 (JSON)" to { pickImportBackup() })
        line("백업은 모든 프로필(배치·매크로 포함)을 JSON 파일 하나로 내보내요. 기기를 바꾸거나 실수로 지웠을 때 복구할 수 있어요.", 13f)

        divider()

        // 3. 단축키 — 길이가 길어서 기본 접힘, 눌러서 펼침
        accordion("3. 단축키", shortcutsExpanded, onToggle = { shortcutsExpanded = !shortcutsExpanded; render() }) {
            fun shortcutGroup(label: String, keys: IntArray, defaults: IntArray, set: (IntArray) -> Unit) {
                line(label)
                root.addView(Ui.keyChipsRow(this, keys) { k -> set(keys.filter { it != k }.toIntArray()); reloadService(); render() })
                row("＋ 키 추가" to { Ui.learnKey(this, false) { k -> set((keys.toSet() + k).toIntArray()); reloadService(); render() } },
                    "초기화" to { set(defaults); reloadService(); render() })
            }
            shortcutGroup("매핑 켜기/끄기", store.toggleKeys, intArrayOf(316, 88)) { store.toggleKeys = it }
            shortcutGroup("마우스 조준 ↔ 커서 전환", store.aimToggleKeys, intArrayOf(41)) { store.aimToggleKeys = it }
            shortcutGroup("오버레이(떠있는 버튼/배치 표시) 숨기기↔보이기", store.overlayToggleKeys, intArrayOf(87)) { store.overlayToggleKeys = it }
            line("각 키는 칩을 눌러(또는 칩의 ✕) 바로 지울 수 있어요. 매핑은 켠 채로 오버레이 창만 잠깐 숨기고 싶을 때 써요 — PC 화면공유·미러링 중 일부 온라인 게임이 오버레이 존재 자체에 반응해 화면이 멈추는 경우에 유용해요. 알림의 '오버레이 숨기기/보이기' 버튼으로도 똑같이 할 수 있어요.", 13f)
        }

        divider()

        // 4. 업데이트 및 사용 방법 — 버전/확인 정보는 바로 보이고, 긴 사용 방법만 기본 접힘
        section("4. 업데이트 및 사용 방법")
        line("현재 버전: ${com.personal.padmapper.BuildConfig.VERSION_NAME} · 마지막 확인: ${UpdateUi.lastCheckedLabel(store)}")
        row("지금 업데이트 확인" to { UpdateUi.checkManually(this, store) { render() } })
        line("앱 시작 시 자동으로 업데이트 확인: " + if (store.autoUpdateCheck) "켜짐" else "꺼짐", 14f)
        row((if (store.autoUpdateCheck) "자동 확인 끄기" else "자동 확인 켜기") to {
            store.autoUpdateCheck = !store.autoUpdateCheck; render()
        })
        accordion("사용 방법", howtoExpanded, size = 16f, onToggle = { howtoExpanded = !howtoExpanded; render() }) {
            line(
                "① Shizuku 앱을 설치하고 '무선 디버깅'으로 시작하세요 (재부팅 후마다 한 번).\n" +
                "② 이 앱에 Shizuku 권한과 '다른 앱 위에 표시' 권한을 주세요.\n" +
                "③ '매퍼 시작'을 누르면 화면에 동그란 버튼이 떠요.\n" +
                "④ 게임을 켜고 떠있는 버튼을 길게 누르면 배치 편집기가 열려요. 게임 화면의 버튼 위로 컨트롤을 끌어다 놓고 저장하세요.\n" +
                "⑤ 떠있는 버튼을 한 번 누르거나 단축키(기본: 패드 홈 버튼 / F12)로 매핑을 켜고 끄세요.\n" +
                "⑥ 마우스 조준을 쓰는 프로필에서는 ` 키로 마우스 조준과 커서를 오갈 수 있어요.\n" +
                "⑦ PC 화면공유·미러링 중 화면이 멈추면, 단축키(기본: F11) 또는 알림의 '오버레이 숨기기'로 매핑은 켠 채 오버레이 창만 숨겨보세요.\n\n" +
                "• 매핑이 켜져 있는 동안 게임패드는 이 앱이 독점해요. 게임은 터치만 받아요.\n" +
                "• 화면을 직접 터치하면서 동시에 매핑을 쓰면 일부 기기에서 터치가 끊길 수 있어요.", 14f
            )
        }

        if (Bridge.logs.isNotEmpty()) {
            divider()
            section("최근 기록")
            line(Bridge.logs.takeLast(6).joinToString("\n"), 12f)
        }
    }

    // ───────────────────────── 동작 ─────────────────────────

    private fun startMapper() {
        if (!Settings.canDrawOverlays(this)) { toast("먼저 '다른 앱 위에 표시' 권한을 허용해 주세요"); return }
        if (!Bridge.shizukuGranted()) { toast("먼저 Shizuku 를 실행하고 권한을 허용해 주세요"); return }
        startForegroundService(Intent(this, MapperService::class.java))
        root.postDelayed({ render() }, 800)
    }

    private fun openShizuku() {
        val launch = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        if (launch != null) startActivity(launch)
        else {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=moe.shizuku.privileged.api"))) }
            catch (_: Throwable) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))) }
        }
    }

    private fun showDevices() {
        if (Bridge.service == null) {
            Ui.show(AlertDialog.Builder(this).setTitle("입력 장치").setMessage("매퍼를 먼저 시작해 주세요.")
                .setPositiveButton("확인", null), false)
            return
        }
        val rep = try { org.json.JSONObject(Bridge.devices()) } catch (_: Throwable) { org.json.JSONObject() }
        val arr = rep.optJSONArray("input") ?: org.json.JSONArray()
        val usbText = usbDiagnosis(rep)
        val force = store.forcePads
        val names = ArrayList<String>()
        val items = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val n = o.optString("name")
            if (n.isBlank() || n in names) continue
            names += n
            val label = o.optString("label")
            items += when {
                n in force -> "🎮 $n\n     게임패드 (직접 지정함 · 눌러서 해제)"
                label.isNotEmpty() -> "✓ $n\n     $label"
                else -> "· $n\n     인식 안 됨 · 패드라면 눌러서 게임패드로 사용"
            }
        }
        val tip = "\n\n※ USB-C 케이블/허브로 연결했는데 목록에 없다면:\n" +
            "• 허브에 전원(PD 충전기)을 꽂은 경우, 허브를 태블릿에 먼저 꽂고 그다음 충전기를 꽂아 보세요.\n" +
            "• 전원 없는 허브는 패드에 전력이 부족할 수 있어요. 전원 있는 허브를 쓰거나 패드만 따로 꽂아 보세요.\n" +
            "• 알림창의 'USB' 알림을 눌러 'USB 제어: 이 기기'로 바꿔 보세요. 배터리가 있는 패드는 태블릿을 충전하려고 역할이 바뀌는 경우가 있어요.\n" +
            "• 패드의 연결 모드 스위치가 있으면 X(XInput) 또는 Android 모드로 바꿔 보세요.\n" +
            "• 케이블이 충전 전용이 아닌지 확인하세요."
        val b = AlertDialog.Builder(this).setTitle("입력 장치 (눌러서 게임패드 지정)")
        if (items.isEmpty()) b.setMessage("입력 장치를 찾지 못했어요.\n\n$usbText$tip")
        else b.setItems(items.toTypedArray()) { _, i ->
            val n = names[i]
            store.forcePads = if (n in force) force - n else force + n
            toast(if (n in force) "게임패드 지정 해제: $n" else "게임패드로 사용: $n")
            reloadService()
            root.postDelayed({ showDevices() }, 700)
        }
        b.setPositiveButton("닫기", null)
        if (items.isNotEmpty()) b.setNeutralButton("USB·허브 진단") { _, _ ->
            Ui.show(AlertDialog.Builder(this).setTitle("USB·허브 진단").setMessage(usbText + tip)
                .setPositiveButton("확인", null), false)
        }
        b.setNegativeButton("새로고침") { _, _ -> root.postDelayed({ showDevices() }, 300) }
        Ui.show(b, false)
    }

    private fun profileMenu(p: Profile) {
        val items = mutableListOf(
            "이 프로필 사용 (수동 선택)",
            "배치 편집 (현재 화면 위에서)",
            "게임 연결 (자동 전환)",
            "게임 연결 해제",
            "이름 바꾸기",
            "데드존 / 배치 표시 설정",
            "현재 화면 모드 배치를 프리셋으로 초기화",
            "복제 (이름 입력)",
            "삭제"
        )
        val notesIdx = if (p.notes.isNotBlank()) { items += "설명 메모 보기"; items.size - 1 } else -1
        Ui.show(AlertDialog.Builder(this).setTitle(p.name).setItems(items.toTypedArray()) { _, i ->
            when (i) {
                0 -> { store.activeId = p.id; reloadService(); render() }
                1 -> {
                    if (!MapperService.running) { toast("먼저 '매퍼 시작'을 눌러 주세요"); return@setItems }
                    startService(Intent(this, MapperService::class.java).setAction(MapperService.ACTION_EDIT).putExtra(MapperService.EXTRA_PROFILE, p.id))
                    toast("팁: 게임을 켠 뒤 떠있는 버튼을 길게 누르면 게임 화면 위에서 바로 편집돼요")
                }
                2 -> pickApp { pkg -> p.pkg = pkg; store.saveProfile(p); reloadService(); render() }
                3 -> { p.pkg = ""; store.saveProfile(p); reloadService(); render() }
                4 -> input("프로필 이름", p.name) { p.name = it; store.saveProfile(p); render() }
                5 -> settingsDialog(p)
                6 -> pickPreset { idx ->
                    p.layouts[MapperService.currentSig.ifEmpty { Screen.info(this).sig }] = Presets.build(idx); store.saveProfile(p); reloadService(); render()
                }
                7 -> input("복제한 프로필 이름", p.name + " 복사본") { newName ->
                    val cp = Profile.fromJson(p.toJson()); cp.id = UUID.randomUUID().toString(); cp.name = newName; cp.pkg = ""
                    store.saveProfile(cp); render()
                }
                8 -> deleteProfile(p)
                notesIdx -> Ui.show(AlertDialog.Builder(this).setTitle("${p.name} · 설명 메모")
                    .setMessage((if (p.tags.isNotEmpty()) "태그: ${p.tags.joinToString()}\n\n" else "") + p.notes)
                    .setPositiveButton("확인", null), false)
            }
        }, false)
    }

    /**
     * 프로필을 삭제한다. 삭제 전 확인 다이얼로그를 보여주고,
     * - 마지막 남은 프로필은 지울 수 없게 막고(방어 로직),
     * - 지금 활성화된 프로필을 지우는 경우 남은 프로필 중 하나로 안전하게 전환한다.
     */
    private fun deleteProfile(p: Profile) {
        val list = store.profiles()
        if (list.size <= 1) { toast("프로필이 하나는 있어야 해요 — 마지막 프로필은 지울 수 없어요"); return }
        Ui.show(AlertDialog.Builder(this).setTitle("프로필 삭제")
            .setMessage("'${p.name}' 프로필을 삭제할까요?\n배치·매크로 설정이 모두 사라지고 되돌릴 수 없어요.")
            .setPositiveButton("삭제") { _, _ ->
                // 삭제 시점에 다시 한번 최신 목록을 읽어, 그사이 목록이 바뀌었어도 안전하게 처리한다.
                val current = store.profiles()
                val remaining = current.filter { it.id != p.id }
                if (remaining.isEmpty()) { toast("프로필이 하나는 있어야 해요 — 마지막 프로필은 지울 수 없어요"); return@setPositiveButton }
                store.saveProfiles(remaining)
                if (store.activeId == p.id) store.activeId = remaining.first().id
                reloadService(); render()
                toast("'${p.name}' 프로필을 삭제했어요")
            }
            .setNegativeButton("취소", null), false)
    }

    /** 내장 게임 프리셋(원본 보호) → 선택 시 내 프로필로 복사해서 추가한다.
     *  카드형 버튼 행으로 보여줘서, 눌렀을 때 바로 내 프로필로 복사된다는 점이 직관적으로 보이게 한다. */
    private fun pickGamePreset() {
        val presets = GamePresets.all
        var dialog: AlertDialog? = null
        val box = Ui.vbox(this).apply { setPadding(dp(4), dp(4), dp(4), dp(4)) }
        for (preset in presets) {
            val card = Ui.card(this) {
                dialog?.dismiss()
                val pr = GamePresets.toProfile(preset)
                store.saveProfile(pr)
                reloadService()
                Ui.show(AlertDialog.Builder(this).setTitle("'${pr.name}' 프로필을 만들었어요")
                    .setMessage("태그: ${preset.tags.joinToString()}\n\n${preset.notes}")
                    .setPositiveButton("확인") { _, _ -> render() }, false)
            }
            card.addView(Ui.text(this, preset.title, 17f, true).apply { setTextColor(0xFFFFFFFF.toInt()) })
            card.addView(Ui.text(this, preset.tags.joinToString(" · "), 13f).apply { setTextColor(0xFFB0BEC5.toInt()) })
            card.addView(Ui.text(this, "눌러서 내 프로필로 복사", 12f).apply { setTextColor(0xFF80CBC4.toInt()) })
            box.addView(card)
        }
        dialog = Ui.show(AlertDialog.Builder(this).setTitle("내장 게임 프리셋 (카드를 누르면 내 프로필로 복사돼요)")
            .setView(ScrollView(this).apply { addView(box) })
            .setNegativeButton("닫기", null), false)
    }

    // ───────────────────────── 백업 내보내기 / 가져오기 ─────────────────────────

    private fun exportBackup() {
        val list = store.profiles()
        val json = ProfileBackup.export(list, System.currentTimeMillis())
        try {
            val dir = File(cacheDir, "backups").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(java.util.Date())
            val file = File(dir, "padmapper_backup_$stamp.json")
            file.writeText(json)
            // AndroidManifest.xml 의 FileProvider authority 는 자동 업데이트 쪽 요청(릴리스 계약)에
            // 맞춰 "update_files"로 정했지만, provider 자체는 백업 내보내기와 공용이라 여기도 맞춘다.
            val uri = FileProvider.getUriForFile(this, "$packageName.update_files", file)
            val send = Intent(Intent.ACTION_SEND).setType("application/json")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(send, "프로필 백업 내보내기 (프로필 ${list.size}개)"))
        } catch (e: Throwable) {
            toast("백업 파일을 만들지 못했어요: ${e.message}")
        }
    }

    private fun pickImportBackup() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain"))
        try { startActivityForResult(intent, REQ_IMPORT_BACKUP) }
        catch (_: Throwable) { toast("파일 선택 화면을 열지 못했어요 (파일 관리자 앱이 필요해요)") }
    }

    private fun importBackup(json: String) {
        val found = ProfileBackup.parse(json)
        if (found.isNullOrEmpty()) {
            Ui.show(AlertDialog.Builder(this).setTitle("백업 가져오기")
                .setMessage("이 파일에서 프로필을 찾지 못했어요. 키싱크에서 내보낸 백업 JSON 파일이 맞는지 확인해 주세요.")
                .setPositiveButton("확인", null), false)
            return
        }
        val existing = store.profiles()
        val labels = found.map { pr ->
            val dup = existing.any { it.name == pr.name }
            pr.name + "\n     화면 모드 ${pr.layouts.size}개" + (if (dup) " · 같은 이름 있음(덮어씀)" else "")
        }.toTypedArray()
        val checked = BooleanArray(found.size) { true }
        Ui.show(AlertDialog.Builder(this).setTitle("가져올 프로필 선택 (${found.size}개)")
            .setMultiChoiceItems(labels, checked) { _, i, v -> checked[i] = v }
            .setPositiveButton("가져오기") { _, _ ->
                val list = store.profiles()
                var n = 0
                found.forEachIndexed { i, pr ->
                    if (!checked[i]) return@forEachIndexed
                    pr.id = UUID.randomUUID().toString() // 기존 프로필과 id 충돌 방지
                    list.removeAll { it.name == pr.name }
                    list += pr
                    n++
                }
                store.saveProfiles(list)
                reloadService(); render()
                toast("프로필 ${n}개를 가져왔어요")
            }
            .setNegativeButton("취소", null), false)
    }

    private fun settingsDialog(p: Profile) {
        val box = Ui.vbox(this)
        box.addView(Ui.slider(this, "스틱 데드존", 0.02f, 0.4f, p.deadzone, { "${(it * 100).toInt()}%" }) { p.deadzone = it })
        box.addView(Ui.slider(this, "플레이 중 배치 표시", 0f, 0.8f, p.hudOpacity, { if (it < 0.02f) "숨김" else "${(it * 100).toInt()}%" }) { p.hudOpacity = it })
        Ui.show(AlertDialog.Builder(this).setTitle("${p.name} 설정").setView(box)
            .setPositiveButton("저장") { _, _ -> store.saveProfile(p); reloadService() }
            .setNegativeButton("취소", null), false)
    }

    private fun newProfile() {
        pickPreset { idx ->
            input("프로필 이름", Presets.names[idx]) { name ->
                val p = Profile(UUID.randomUUID().toString(), name)
                p.layouts["*"] = Presets.build(idx)
                store.saveProfile(p)
                store.activeId = p.id
                reloadService(); render()
            }
        }
    }

    /** K2er 에 저장된 게임별 키매핑을 키싱크 프로필로 가져온다 */
    private fun importK2er() {
        if (Bridge.service == null) { toast("먼저 '매퍼 시작'을 눌러 주세요 (Shizuku 필요)"); return }
        val bundle = Bridge.readK2er()
        val found = try { org.json.JSONObject(bundle).optBoolean("found") } catch (_: Throwable) { false }
        val results = com.personal.padmapper.model.K2erImport.convertBundle(bundle)
        if (results.isEmpty()) {
            Ui.show(AlertDialog.Builder(this).setTitle("K2er 에서 가져오기")
                .setMessage(if (!found) "K2er 설정 폴더를 찾지 못했어요. K2er 가 설치돼 있고 한 번 이상 실행됐는지 확인해 주세요."
                    else "K2er 에 저장된 게임별 키매핑이 없어요.\nK2er 에서 게임에 프리셋을 적용하거나 직접 배치한 뒤 다시 시도해 주세요.")
                .setPositiveButton("확인", null), false)
            return
        }
        val existing = store.profiles()
        val labels = results.map { r ->
            val dup = existing.any { it.name == r.profile.name }
            "${r.profile.name}\n   컨트롤 ${r.converted}개" + (if (dup) " · 같은 이름 있음(덮어씀)" else "") +
                (if (r.skipped.isNotEmpty()) " · 참고: ${r.skipped.distinct().take(3).joinToString()}" else "")
        }.toTypedArray()
        val checked = BooleanArray(results.size) { true }
        Ui.show(AlertDialog.Builder(this).setTitle("가져올 키매핑 선택 (${results.size}개)")
            .setMultiChoiceItems(labels, checked) { _, i, v -> checked[i] = v }
            .setPositiveButton("가져오기") { _, _ ->
                val list = store.profiles()
                var n = 0
                val aim = store.aimToggleKeys.toMutableSet()
                results.forEachIndexed { i, r ->
                    if (!checked[i]) return@forEachIndexed
                    list.removeAll { it.name == r.profile.name }
                    // 같은 게임에 자동 연결된 다른 프로필이 있으면 연결을 넘겨받는다
                    if (r.profile.pkg.isNotEmpty()) list.forEach { if (it.pkg == r.profile.pkg) it.pkg = "" }
                    list += r.profile
                    aim += r.aimToggleKeys
                    n++
                }
                store.saveProfiles(list)
                store.aimToggleKeys = aim.toIntArray()
                reloadService(); render()
                toast("K2er 키매핑 ${n}개를 가져왔어요. 게임을 켜면 자동으로 적용돼요.")
            }
            .setNegativeButton("취소", null), false)
    }

    /** 누르는 키/마우스 입력이 어느 장치에서 들어오는지 실시간으로 보여준다 */
    private fun inputTest() {
        if (Bridge.service == null) { toast("먼저 '매퍼 시작'을 눌러 주세요"); return }
        val tv = Ui.text(this, "키보드 키, 마우스 클릭/이동, 패드 버튼을 눌러 보세요.\n(테스트 중에는 키보드 입력이 다른 곳에 들어가지 않아요)\n", 14f)
        val lines = ArrayList<String>()
        val l = object : Bridge.L {
            override fun onLog(msg: String) {
                if (!msg.startsWith("입력")) return
                lines += msg.removePrefix("입력: ")
                while (lines.size > 12) lines.removeAt(0)
                tv.text = lines.reversed().joinToString("\n")
            }
        }
        Bridge.add(l)
        Bridge.setLearning(true)
        val box = Ui.vbox(this); box.addView(tv)
        Ui.show(AlertDialog.Builder(this).setTitle("입력 테스트").setView(box)
            .setPositiveButton("끝내기", null)
            .setOnDismissListener { Bridge.remove(l); Bridge.setLearning(false) }, false)
    }

    /** 허브 뒤의 USB 장치까지 보여주고, 입력 장치로 등록됐는지 쉽게 설명한다 */
    private fun usbDiagnosis(rep: org.json.JSONObject): String {
        val sb = StringBuilder()
        val role = rep.optString("role")
        if (role.contains("[device]"))
            sb.append("⚠ 지금 태블릿이 'USB 기기' 쪽으로 연결돼 있어요. 이 상태에서는 허브와 패드가 인식되지 않아요. 알림창의 USB 알림에서 'USB 제어: 이 기기'를 선택하거나, 허브를 뽑았다 다시 꽂아 주세요.\n\n")
        else if (role.contains("[host]"))
            sb.append("✓ 태블릿이 USB 호스트로 동작 중이에요 (허브 사용 가능)\n\n")
        val usb = rep.optJSONArray("usb")
        if (usb == null || usb.length() == 0) {
            sb.append("이 태블릿(Android 16 이상)은 보안 정책 때문에 USB 세부 정보를 읽을 수 없어요.\n위 입력 장치 목록에 키보드/마우스/패드가 보이면 정상이에요.")
            return sb.toString()
        }
        sb.append("USB로 연결된 장치:\n")
        for (i in 0 until usb.length()) {
            val u = usb.getJSONObject(i)
            val name = u.optString("name")
            val ev = u.optString("event")
            val drv = u.optString("driver")
            sb.append(when {
                ev.isNotEmpty() -> "✓ $name — 입력 장치로 등록됨 ($ev)\n"
                drv.contains("usb-storage") || drv.contains("uas") -> "· $name — 저장장치\n"
                drv.contains("r8152") || drv.contains("ax88") || drv.contains("cdc_ether") -> "· $name — 랜(이더넷)\n"
                drv.contains("snd") || drv.contains("audio") -> "· $name — 오디오\n"
                else -> "△ $name — USB로는 보이지만 입력 장치로 등록 안 됨" +
                    (if (drv.isBlank()) " (드라이버 없음)" else " (드라이버: $drv)") + "\n"
            })
        }
        if ((0 until usb.length()).any { usb.getJSONObject(it).optString("event").isEmpty() && !usb.getJSONObject(it).optString("driver").let { d -> d.contains("storage") || d.contains("uas") || d.contains("r8152") || d.contains("ax88") || d.contains("cdc_ether") || d.contains("snd") || d.contains("audio") } })
            sb.append("\n△ 표시된 장치가 패드라면: 패드의 모드 스위치(X / D / Android)를 바꾸거나, 패드를 껐다 켜 보세요. 그래도 안 되면 이 화면 내용을 알려주세요.")
        return sb.toString()
    }

    private fun pickPreset(f: (Int) -> Unit) {
        Ui.show(AlertDialog.Builder(this).setTitle("시작할 배치 선택").setItems(Presets.names.toTypedArray()) { _, i -> f(i) }, false)
    }

    private fun pickApp(f: (String) -> Unit) {
        val pm = packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { it.first != packageName }
            .sortedBy { it.second.lowercase() }
        Ui.show(AlertDialog.Builder(this).setTitle("게임 선택")
            .setItems(apps.map { it.second }.toTypedArray()) { _, i -> f(apps[i].first) }, false)
    }

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Throwable) { pkg }

    private fun input(title: String, value: String, f: (String) -> Unit) {
        val et = EditText(this).apply { setText(value); setSelection(value.length) }
        val box = Ui.vbox(this); box.addView(et)
        Ui.show(AlertDialog.Builder(this).setTitle(title).setView(box)
            .setPositiveButton("확인") { _, _ -> val v = et.text.toString().trim(); if (v.isNotEmpty()) f(v) }
            .setNegativeButton("취소", null), false)
    }
}
