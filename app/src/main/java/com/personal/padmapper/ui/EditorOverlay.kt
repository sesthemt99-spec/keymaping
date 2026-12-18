package com.personal.padmapper.ui

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import com.personal.padmapper.model.CType
import com.personal.padmapper.model.Control
import com.personal.padmapper.model.Keys
import com.personal.padmapper.model.Layout
import com.personal.padmapper.model.Letterbox
import com.personal.padmapper.model.MacroLimits
import com.personal.padmapper.model.MacroModeKind
import com.personal.padmapper.model.MacroStep
import com.personal.padmapper.model.Presets
import com.personal.padmapper.model.Profile
import com.personal.padmapper.model.Src
import kotlin.math.hypot

/**
 * 게임 화면 위에 뜨는 전체화면 배치 편집기.
 * 컨트롤을 드래그해서 옮기고, 탭해서 키/크기/감도 등을 설정한다.
 */
@SuppressLint("ViewConstructor")
class EditorOverlay(
    private val ctx: Context,
    private val store: Store,
    private val profile: Profile,
    private val scr: Screen.Info,
    private val onClose: (saved: Boolean) -> Unit
) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val tc = Ui.themed(ctx)
    private val original = profile.toJson().toString()
    private val lay: Layout = ConfigBuilder.layoutFor(store, profile, scr)
    private var scene = 0
    private var selected: Control? = null
    private var recording: Control? = null
    private val painter = ControlPainter(ctx)
    private val root = FrameLayout(ctx)
    private val canvasView = EditCanvas(ctx)
    private lateinit var sceneBtn: TextView
    private lateinit var hint: TextView
    private val W get() = scr.w.toFloat()
    private val H get() = scr.h.toFloat()
    // 화면공유/미러링 레터박스 여백 보정 비율. ConfigBuilder.build()/엔진의 실시간 드래그 클램프와
    // 같은 값을 써야, 편집기에서 보이는 위치·끌어 놓는 위치가 실제 플레이 중 터치 주입 위치와
    // 어긋나지 않는다(Letterbox.map/unmap 왕복 변환).
    private val margin get() = store.viewportMargin

    fun show() {
        root.setBackgroundColor(0x66000000)
        root.addView(canvasView, FrameLayout.LayoutParams(-1, -1))
        root.addView(toolbar(), FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = ctx.dp(8)
        })
        hint = TextView(ctx).apply {
            setTextColor(Color.WHITE); textSize = 13f
            setBackgroundColor(0xAA000000.toInt()); setPadding(ctx.dp(10), ctx.dp(6), ctx.dp(10), ctx.dp(6))
            text = "컨트롤을 끌어서 옮기고, 눌러서 설정하세요"
        }
        root.addView(hint, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = ctx.dp(16)
        })
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, overlayType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        wm.addView(root, lp)
    }

    private fun close(save: Boolean) {
        try { wm.removeView(root) } catch (_: Throwable) { }
        if (save) store.saveProfile(profile)
        else {
            val restored = Profile.fromJson(org.json.JSONObject(original))
            profile.layouts = restored.layouts
        }
        onClose(save)
    }

    // ───────────────────────── 툴바 ─────────────────────────

    private fun toolbar(): View {
        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xEE202124.toInt())
            setPadding(ctx.dp(4), ctx.dp(2), ctx.dp(4), ctx.dp(2))
        }
        fun b(t: String, f: () -> Unit) = TextView(ctx).apply {
            text = t; setTextColor(Color.WHITE); textSize = 14f
            setPadding(ctx.dp(12), ctx.dp(10), ctx.dp(12), ctx.dp(10))
            setOnClickListener { f() }
        }.also { bar.addView(it) }

        b("＋버튼") { add(Control(CType.TAP, 0.5f, 0.5f, size = 0.05f, scene = scene)) }
        b("＋이동") { add(Control(CType.STICK, 0.18f, 0.7f, source = Src.LEFT, size = 0.11f, scene = -1)) }
        b("＋시점") { add(Control(CType.AIM, 0.65f, 0.4f, source = Src.RIGHT, size = 0.22f, scene = -1)) }
        b("＋매크로") {
            val c = Control(CType.MACRO, 0.5f, 0.3f, size = 0.05f, scene = scene)
            add(c); startRecord(c)
        }
        b("＋장면키") { add(Control(CType.SCENE, 0.5f, 0.15f, size = 0.04f, scene = scene, target = (scene + 1) % maxOf(2, lay.sceneNames.size))) }
        sceneBtn = b("장면 1 ▾") { sceneMenu() }
        b("프리셋") { presetMenu() }
        b("취소") { close(false) }
        b("✔ 저장") { close(true) }
        updateSceneBtn()
        return HorizontalScrollView(ctx).apply { addView(bar) }
    }

    private fun add(c: Control) {
        lay.controls += c
        selected = c
        canvasView.invalidate()
        editControl(c)
    }

    private fun updateSceneBtn() {
        if (scene >= lay.sceneNames.size) scene = 0
        sceneBtn.text = "${lay.sceneNames[scene]} ▾"
    }

    private fun sceneMenu() {
        val items = lay.sceneNames.mapIndexed { i, n -> (if (i == scene) "● " else "   ") + n }.toMutableList()
        items += "＋ 새 장면 추가"
        items += "✎ 현재 장면 이름 바꾸기"
        if (lay.sceneNames.size > 1) items += "🗑 현재 장면 삭제"
        Ui.show(AlertDialog.Builder(tc).setTitle("장면 (게임 상황별 배치)").setItems(items.toTypedArray()) { _, i ->
            val n = lay.sceneNames.size
            when {
                i < n -> scene = i
                i == n -> { lay.sceneNames += "장면 ${n + 1}"; scene = n }
                i == n + 1 -> textInput("장면 이름", lay.sceneNames[scene]) { lay.sceneNames[scene] = it; updateSceneBtn() }
                else -> {
                    val del = scene
                    lay.controls.removeAll { it.scene == del }
                    lay.controls.forEach {
                        if (it.scene > del) it.scene--
                        if (it.type == CType.SCENE && it.target >= del) it.target = maxOf(0, it.target - 1)
                    }
                    lay.sceneNames.removeAt(del); scene = 0
                }
            }
            updateSceneBtn(); canvasView.invalidate()
        }, true)
    }

    private fun presetMenu() {
        Ui.show(AlertDialog.Builder(tc).setTitle("프리셋으로 바꾸기 (현재 배치는 지워짐)")
            .setItems(Presets.names.toTypedArray()) { _, i ->
                val p = Presets.build(i)
                lay.controls.clear(); lay.controls.addAll(p.controls)
                lay.sceneNames.clear(); lay.sceneNames.addAll(p.sceneNames)
                scene = 0; selected = null; updateSceneBtn(); canvasView.invalidate()
            }, true)
    }

    private fun textInput(title: String, value: String, number: Boolean = false, onOk: (String) -> Unit) {
        val et = EditText(tc).apply {
            setText(value)
            if (number) inputType = InputType.TYPE_CLASS_TEXT
        }
        val box = Ui.vbox(tc); box.addView(et)
        val d = Ui.show(AlertDialog.Builder(tc).setTitle(title).setView(box)
            .setPositiveButton("확인") { _, _ -> onOk(et.text.toString()) }
            .setNegativeButton("취소", null), true)
        // 오버레이 다이얼로그에서 키보드 입력 허용
        d.window?.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
    }

    // ───────────────────────── 매크로 녹화 ─────────────────────────

    private fun startRecord(c: Control) {
        recording = c
        c.steps.clear()
        hint.text = "매크로 녹화 중: 누를 지점을 순서대로 탭하세요 → 끝나면 여기를 누르세요 ✔"
        hint.setOnClickListener { stopRecord() }
        canvasView.invalidate()
    }

    private fun stopRecord() {
        val c = recording ?: return
        recording = null
        hint.text = "컨트롤을 끌어서 옮기고, 눌러서 설정하세요"
        hint.setOnClickListener(null)
        canvasView.invalidate()
        editControl(c)
    }

    // ───────────────────────── 컨트롤 설정 ─────────────────────────

    private fun typeName(t: String) = when (t) {
        CType.TAP -> "버튼 (터치)"
        CType.STICK -> "이동 조이스틱"
        CType.AIM -> "시점 / 조준"
        CType.MACRO -> "매크로 (연속 터치)"
        else -> "장면 전환 키"
    }

    private fun editControl(c: Control) {
        val box = Ui.vbox(tc)
        var dialog: AlertDialog? = null
        fun refresh() { canvasView.invalidate() }

        fun keyRow(label: String, get: () -> Int, set: (Int) -> Unit, clearable: Boolean) {
            val row = Ui.hbox(tc)
            val t = Ui.text(tc, "$label: ${Keys.name(get())}")
            t.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            row.addView(t)
            row.addView(Ui.button(tc, "지정") {
                Ui.learnKey(ctx, true) { k -> set(k); t.text = "$label: ${Keys.name(k)}"; refresh() }
            })
            if (clearable) row.addView(Ui.button(tc, "지우기") { set(0); t.text = "$label: ${Keys.name(0)}"; refresh() })
            box.addView(row)
        }

        if (c.type == CType.TAP || c.type == CType.MACRO || c.type == CType.SCENE) {
            keyRow("키", { c.key }, { c.key = it }, false)
            keyRow("보조 키", { c.key2 }, { c.key2 = it }, true)
        }

        if (c.type == CType.STICK || c.type == CType.AIM) {
            val opts = if (c.type == CType.STICK)
                listOf(Src.LEFT to "왼쪽 스틱", Src.RIGHT to "오른쪽 스틱", Src.WASD to "키보드 (WASD 등)")
            else listOf(Src.RIGHT to "오른쪽 스틱", Src.MOUSE to "마우스", Src.LEFT to "왼쪽 스틱")
            box.addView(Ui.text(tc, "입력", bold = true))
            val rg = RadioGroup(tc)
            val wasdBox = Ui.vbox(tc).apply { setPadding(0, 0, 0, 0) }
            opts.forEachIndexed { i, (v, n) ->
                rg.addView(RadioButton(tc).apply { id = 100 + i; text = n; isChecked = c.source == v })
            }
            rg.setOnCheckedChangeListener { _, id ->
                c.source = opts[id - 100].first
                wasdBox.visibility = if (c.source == Src.WASD) View.VISIBLE else View.GONE
                refresh()
            }
            box.addView(rg)
            if (c.type == CType.STICK) {
                val dirs = listOf("위", "아래", "왼쪽", "오른쪽")
                dirs.forEachIndexed { i, d ->
                    val row = Ui.hbox(tc)
                    val t = Ui.text(tc, "$d: ${Keys.name(c.keys[i])}")
                    t.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                    row.addView(t)
                    row.addView(Ui.button(tc, "지정") {
                        Ui.learnKey(ctx, true) { k -> c.keys[i] = k; t.text = "$d: ${Keys.name(k)}" }
                    })
                    wasdBox.addView(row)
                }
                wasdBox.visibility = if (c.source == Src.WASD) View.VISIBLE else View.GONE
                box.addView(wasdBox)
            }
        }

        val (sizeLabel, smin, smax) = when (c.type) {
            CType.STICK -> Triple("조이스틱 반경", 0.04f, 0.25f)
            CType.AIM -> Triple("시점 드래그 영역", 0.08f, 0.45f)
            else -> Triple("표시 크기", 0.03f, 0.12f)
        }
        box.addView(Ui.slider(tc, sizeLabel, smin, smax, c.size, { "${(it * 100).toInt()}%" }) { c.size = it; refresh() })

        if (c.type == CType.AIM) {
            box.addView(Ui.slider(tc, "감도", 0.2f, 4f, c.sens, { String.format("%.1f", it) }) { c.sens = it })
        }

        if (c.type == CType.SCENE) {
            box.addView(Ui.text(tc, "전환할 장면", bold = true))
            if (lay.sceneNames.size < 2) box.addView(Ui.text(tc, "※ 장면이 1개뿐이에요. 툴바의 '장면'에서 새 장면을 추가하세요.", 13f))
            val sp = Spinner(tc)
            sp.adapter = ArrayAdapter(tc, android.R.layout.simple_spinner_dropdown_item, lay.sceneNames)
            sp.setSelection(c.target.coerceIn(0, lay.sceneNames.size - 1))
            sp.onItemSelectedListener = SimpleSel { c.target = it; refresh() }
            box.addView(sp)
        }

        if (c.type == CType.MACRO) {
            box.addView(Ui.text(tc, "지점 ${c.steps.size}개 녹화됨", bold = true))
            val hold = (c.steps.firstOrNull()?.hold ?: 50).coerceIn(MacroLimits.MIN_HOLD_MS, 2000)
            val delay = (c.steps.firstOrNull()?.delay ?: 80).coerceIn(MacroLimits.MIN_DELAY_MS, 2000)
            // 슬라이더 범위 자체도 MacroLimits 와 같은 상식적인 범위 안으로 두고,
            // 실제 대입은 MacroStep 의 setter(clampHold/clampDelay)가 한 번 더 보정한다.
            box.addView(Ui.slider(tc, "누르는 시간 (연타/토글의 반복 간격에 영향)", MacroLimits.MIN_HOLD_MS.toFloat(), 2000f, hold.toFloat(),
                { "${it.toInt()}ms" }) { v -> c.steps.forEach { it.hold = v.toInt() } })
            box.addView(Ui.slider(tc, "다음 지점까지 간격", MacroLimits.MIN_DELAY_MS.toFloat(), 2000f, delay.toFloat(),
                { "${it.toInt()}ms" }) { v -> c.steps.forEach { it.delay = v.toInt() } })
            box.addView(Ui.button(tc, "지점 다시 녹화") { dialog?.dismiss(); startRecord(c) })

            box.addView(Ui.text(tc, "실행 방식", bold = true))
            val modes = listOf(
                MacroModeKind.SEQUENCE to "시퀀스 (누르면 한 번 훑고 끝)",
                MacroModeKind.REPEAT to "연타 (누르고 있는 동안 반복)",
                MacroModeKind.TOGGLE to "토글 (다시 누르면 멈춤)"
            )
            val rg = RadioGroup(tc)
            modes.forEachIndexed { i, (v, n) ->
                rg.addView(RadioButton(tc).apply { id = 300 + i; text = n; isChecked = c.macroMode == v })
            }
            rg.setOnCheckedChangeListener { _, id -> c.macroMode = modes[id - 300].first }
            box.addView(rg)
        }

        // 장면 소속
        if (lay.sceneNames.size > 1) {
            box.addView(Ui.text(tc, "표시할 장면", bold = true))
            val names = listOf("모든 장면") + lay.sceneNames
            val sp = Spinner(tc)
            sp.adapter = ArrayAdapter(tc, android.R.layout.simple_spinner_dropdown_item, names)
            sp.setSelection(if (c.scene < 0) 0 else (c.scene + 1).coerceAtMost(names.size - 1))
            sp.onItemSelectedListener = SimpleSel { c.scene = it - 1; refresh() }
            box.addView(sp)
        }

        val sv = ScrollView(tc); sv.addView(box)
        dialog = Ui.show(AlertDialog.Builder(tc)
            .setTitle(typeName(c.type))
            .setView(sv)
            .setPositiveButton("완료", null)
            .setNeutralButton("복제") { _, _ ->
                val cp = c.copyDeep(); cp.x = (cp.x + 0.05f).coerceAtMost(0.98f); lay.controls += cp; selected = cp; refresh()
            }
            .setNegativeButton("삭제") { _, _ -> lay.controls.remove(c); if (selected === c) selected = null; refresh() }, true)
    }

    // ───────────────────────── 캔버스 ─────────────────────────

    private inner class EditCanvas(c: Context) : View(c) {
        private val loc = IntArray(2)
        private var drag: Control? = null
        private var dragStep: MacroStep? = null
        private var downX = 0f; private var downY = 0f
        private var offX = 0f; private var offY = 0f
        private var moved = false

        override fun onDraw(cv: Canvas) {
            getLocationOnScreen(loc)
            painter.draw(cv, lay, scene, W, H, loc[0].toFloat(), loc[1].toFloat(), 1f, selected, margin)
        }

        private fun hit(sx: Float, sy: Float): Control? {
            val short = minOf(W, H)
            var best: Control? = null; var bestD = Float.MAX_VALUE
            for (c in lay.controls) {
                if (c.scene != -1 && c.scene != scene) continue
                val d = hypot(Letterbox.map(c.x, W, margin) - sx, Letterbox.map(c.y, H, margin) - sy)
                val r = when (c.type) {
                    CType.STICK -> maxOf(c.size * short * 0.6f, ctx.dp(30).toFloat())
                    CType.AIM -> ctx.dp(30).toFloat()
                    else -> painter.radius(c, short) + ctx.dp(6)
                }
                if (d <= r && d < bestD) { best = c; bestD = d }
            }
            return best
        }

        private fun hitStep(sx: Float, sy: Float): MacroStep? {
            for (c in lay.controls) {
                if (c.type != CType.MACRO || (c.scene != -1 && c.scene != scene)) continue
                for (s in c.steps) {
                    if (hypot(Letterbox.map(s.x, W, margin) - sx, Letterbox.map(s.y, H, margin) - sy) < ctx.dp(18)) return s
                }
            }
            return null
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            val sx = e.rawX; val sy = e.rawY
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = sx; downY = sy; moved = false
                    val rec = recording
                    if (rec != null) {
                        rec.steps += MacroStep(Letterbox.unmap(sx, W, margin), Letterbox.unmap(sy, H, margin))
                        hint.text = "매크로 녹화 중: ${rec.steps.size}개 지점 → 끝나면 여기를 누르세요 ✔"
                        invalidate(); return true
                    }
                    dragStep = hitStep(sx, sy)
                    drag = if (dragStep == null) hit(sx, sy) else null
                    drag?.let { offX = Letterbox.map(it.x, W, margin) - sx; offY = Letterbox.map(it.y, H, margin) - sy; selected = it }
                    dragStep?.let { offX = Letterbox.map(it.x, W, margin) - sx; offY = Letterbox.map(it.y, H, margin) - sy }
                    invalidate()
                }
                MotionEvent.ACTION_MOVE -> {
                    if (hypot(sx - downX, sy - downY) > ctx.dp(6)) moved = true
                    if (moved) {
                        // 화면 픽셀(sx+offX, sy+offY) → 정규화 좌표. map()의 역변환인 unmap()을 써서,
                        // 여백 보정이 켜져 있을 때도 끌어 놓은 자리와 저장되는 정규화 좌표가 일치한다
                        // (unmap() 자체가 결과를 0..1 로 눌러 담으므로 별도 coerceIn 이 필요 없다).
                        drag?.let { it.x = Letterbox.unmap(sx + offX, W, margin); it.y = Letterbox.unmap(sy + offY, H, margin) }
                        dragStep?.let { it.x = Letterbox.unmap(sx + offX, W, margin); it.y = Letterbox.unmap(sy + offY, H, margin) }
                        invalidate()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val d = drag
                    if (!moved && d != null) editControl(d)
                    drag = null; dragStep = null
                }
            }
            return true
        }
    }
}

class SimpleSel(private val f: (Int) -> Unit) : android.widget.AdapterView.OnItemSelectedListener {
    override fun onItemSelected(p: android.widget.AdapterView<*>?, v: View?, pos: Int, id: Long) = f(pos)
    override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
}
