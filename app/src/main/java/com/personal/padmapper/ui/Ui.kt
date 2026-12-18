package com.personal.padmapper.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.personal.padmapper.model.CType
import com.personal.padmapper.model.Control
import com.personal.padmapper.model.Keys
import com.personal.padmapper.model.Layout
import com.personal.padmapper.model.LayoutBounds
import com.personal.padmapper.model.Letterbox
import com.personal.padmapper.model.Src

fun Context.dp(v: Number): Int = (v.toFloat() * resources.displayMetrics.density + 0.5f).toInt()

fun Context.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

const val overlayType: Int = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

object Ui {
    fun themed(ctx: Context): Context =
        ContextThemeWrapper(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)

    /** 서비스(오버레이)에서도 뜨는 다이얼로그 */
    fun show(b: AlertDialog.Builder, overlay: Boolean): AlertDialog {
        val d = b.create()
        if (overlay) d.window?.setType(overlayType)
        d.show()
        return d
    }

    fun vbox(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(ctx.dp(20), ctx.dp(8), ctx.dp(20), ctx.dp(8))
    }

    fun hbox(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun text(ctx: Context, s: String, size: Float = 15f, bold: Boolean = false): TextView = TextView(ctx).apply {
        text = s; textSize = size
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, ctx.dp(6), 0, ctx.dp(6))
    }

    fun button(ctx: Context, s: String, onClick: () -> Unit): Button = Button(ctx).apply {
        text = s; isAllCaps = false
        setOnClickListener { onClick() }
    }

    /** 가로로 나열하는 작은 선택 버튼 (프로필 빠른 전환 등). active 면 강조색으로 표시한다 */
    fun chip(ctx: Context, s: String, active: Boolean, onClick: () -> Unit): TextView = TextView(ctx).apply {
        text = s; textSize = 14f
        setPadding(ctx.dp(14), ctx.dp(8), ctx.dp(14), ctx.dp(8))
        setBackgroundColor(if (active) 0xFF3D5AFE.toInt() else 0xFF37474F.toInt())
        setTextColor(Color.WHITE)
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = ctx.dp(8) }
        setOnClickListener { onClick() }
    }

    /**
     * 목록에서 하나를 고르는 카드형 버튼 행 (예: 내장 게임 프리셋 선택).
     * 배경(둥근 사각형 채움)·테두리(구분선 역할)·눌렀을 때의 리플 피드백을 모두 갖춘
     * 빈 세로 컨테이너를 반환한다 — 호출하는 쪽에서 제목/태그 등 내용 뷰를 추가하면 된다.
     */
    fun card(ctx: Context, onClick: () -> Unit): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(ctx.dp(16), ctx.dp(14), ctx.dp(16), ctx.dp(14))
        background = GradientDrawable().apply {
            setColor(0xFF2D3A45.toInt())
            setStroke(ctx.dp(1), 0xFF46565F.toInt())
            cornerRadius = ctx.dp(12).toFloat()
        }
        val out = TypedValue()
        ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
        if (out.resourceId != 0) foreground = ContextCompat.getDrawable(ctx, out.resourceId)
        isClickable = true
        isFocusable = true
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(10) }
        setOnClickListener { onClick() }
    }

    /** 0..steps 슬라이더 → min..max */
    fun slider(ctx: Context, label: String, min: Float, max: Float, value: Float, fmt: (Float) -> String, onChange: (Float) -> Unit): View {
        val box = vbox(ctx).apply { setPadding(0, 0, 0, 0) }
        val t = text(ctx, "$label: ${fmt(value)}")
        val sb = SeekBar(ctx).apply {
            this.max = 100
            progress = (((value - min) / (max - min)) * 100).toInt().coerceIn(0, 100)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = min + (max - min) * p / 100f
                    t.text = "$label: ${fmt(v)}"
                    onChange(v)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        box.addView(t); box.addView(sb)
        return box
    }

    /**
     * 컨트롤러/키보드/마우스에서 버튼 하나를 눌러 키를 지정한다.
     */
    fun learnKey(ctx: Context, overlay: Boolean, onKey: (Int) -> Unit) {
        if (Bridge.service == null) {
            ctx.toast("먼저 메인 화면에서 '매퍼 시작'을 눌러 주세요 (Shizuku 연결 필요)")
            return
        }
        val tc = themed(ctx)
        var dialog: AlertDialog? = null
        val l = object : Bridge.L {
            override fun onLearn(key: Int) {
                Bridge.remove(this)
                Bridge.setLearning(false)
                dialog?.dismiss()
                onKey(key)
            }
        }
        Bridge.add(l)
        Bridge.setLearning(true)
        dialog = show(AlertDialog.Builder(tc)
            .setTitle("버튼 지정")
            .setMessage("게임패드, 키보드 또는 마우스에서\n지정할 버튼을 한 번 누르세요.")
            .setNegativeButton("취소") { _, _ -> }
            .setOnDismissListener { Bridge.remove(l); Bridge.setLearning(false) }, overlay)
    }

    /**
     * 단축키 하나를 나타내는 칩(태그). 칩 전체(또는 오른쪽의 ✕)를 누르면 [onRemove] 가 호출된다 —
     * "탭하거나 삭제 버튼으로 지울 수 있게" 라는 요구를 하나의 간단한 동작으로 충족한다.
     */
    fun keyChip(ctx: Context, label: String, onRemove: () -> Unit): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(ctx.dp(10), ctx.dp(6), ctx.dp(8), ctx.dp(6))
        background = GradientDrawable().apply {
            setColor(0xFF263238.toInt())
            setStroke(ctx.dp(1), 0xFF4FC3F7.toInt())
            cornerRadius = ctx.dp(16).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = ctx.dp(8) }
        isClickable = true; isFocusable = true
        setOnClickListener { onRemove() }
        addView(text(ctx, label, 14f).apply { setTextColor(0xFFE0F7FA.toInt()) })
        addView(text(ctx, " ✕", 14f, true).apply {
            setTextColor(0xFFFF8A80.toInt())
            isClickable = true; isFocusable = true
            setOnClickListener { onRemove() }
        })
    }

    /**
     * 현재 지정된 키들을 칩으로 한 줄에 보여준다(가로 스크롤 가능 — 키가 많아져도 줄바꿈 없이
     * 깔끔하게 들어간다). 지정된 키가 없으면 안내 문구만 보여준다.
     */
    fun keyChipsRow(ctx: Context, keys: IntArray, onRemove: (Int) -> Unit): View {
        val inner = hbox(ctx)
        if (keys.isEmpty()) {
            inner.addView(text(ctx, "지정된 키 없음", 13f).apply { setTextColor(0xFF9E9E9E.toInt()) })
        } else {
            for (k in keys) inner.addView(keyChip(ctx, Keys.name(k)) { onRemove(k) })
        }
        return HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            addView(inner)
        }
    }
}

/** 컨트롤 배치를 그린다 (편집기와 플레이 중 표시에 공통 사용) */
class ControlPainter(private val ctx: Context) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = ctx.dp(2).toFloat() }
    private val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = ctx.dp(2).toFloat()
        pathEffect = DashPathEffect(floatArrayOf(ctx.dp(8).toFloat(), ctx.dp(6).toFloat()), 0f)
    }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = ctx.dp(13).toFloat()
        isFakeBoldText = true
    }

    fun color(c: Control): Int = when (c.type) {
        CType.TAP -> 0xFF3D5AFE.toInt()
        CType.STICK -> 0xFF00BFA5.toInt()
        CType.AIM -> 0xFFFF9100.toInt()
        CType.MACRO -> 0xFFD500F9.toInt()
        else -> 0xFF64DD17.toInt()
    }

    fun label(c: Control): String = when (c.type) {
        CType.TAP -> listOf(c.key, c.key2).filter { it != 0 }.joinToString("/") { Keys.short(it) }.ifEmpty { "?" }
        CType.STICK -> when (c.source) { Src.LEFT -> "L스틱"; Src.RIGHT -> "R스틱"; else -> "WASD" }
        CType.AIM -> if (c.source == Src.MOUSE) "시점·마우스" else "시점·R스틱"
        CType.MACRO -> {
            val suffix = when (c.macroMode) {
                com.personal.padmapper.model.MacroModeKind.REPEAT -> "·연타"
                com.personal.padmapper.model.MacroModeKind.TOGGLE -> "·토글"
                else -> ""
            }
            "매크로$suffix " + Keys.short(c.key)
        }
        else -> "▶${c.target + 1} " + Keys.short(c.key)
    }

    /** 화면상 반지름(px) */
    fun radius(c: Control, short: Float): Float = when (c.type) {
        CType.STICK, CType.AIM -> c.size * short
        else -> maxOf(c.size * short * 0.5f, ctx.dp(22).toFloat())
    }

    /**
     * 플레이 중 배치 표시(HUD) 오버레이 창의 크기를 화면 전체 대신 실제 필요한 영역만으로
     * 줄이기 위한 바운딩 박스(화면 절대 좌표, px). 컨트롤이 없으면 null.
     */
    /**
     * @param marginRatio 화면공유/미러링 레터박스 여백 비율(0..0.49). 기본값 0 이면 기존과 동일하게
     *   화면 전체를 그대로 쓴다. [ui.Core.Store.viewportMargin] 값을 그대로 넘기면, 실제 터치가
     *   주입되는 자리([ui.Core.ConfigBuilder.build]가 같은 [com.personal.padmapper.model.Letterbox]로
     *   계산한 좌표)와 이 바운딩 박스 계산 기준이 항상 일치한다.
     */
    fun bounds(lay: Layout, scene: Int, w: Float, h: Float, marginRatio: Float = 0f): RectF? {
        val short = minOf(w, h)
        val pad = ctx.dp(34).toFloat() // 라벨 텍스트/매크로 지점 번호가 잘리지 않을 여백
        val r = LayoutBounds.compute(lay.controls, scene, w, h, pad, marginRatio) { radius(it, short) } ?: return null
        return RectF(r.left, r.top, r.right, r.bottom)
    }

    /**
     * @param marginRatio [bounds]와 같은 뜻 — 실제 터치 주입 좌표와 같은 기준으로 그려서, 여백이
     *   있을 때 "보이는 버튼 위치"와 "실제로 눌리는 위치"가 어긋나지 않게 한다.
     */
    fun draw(cv: Canvas, lay: Layout, scene: Int, w: Float, h: Float, ox: Float, oy: Float,
             alpha: Float, selected: Control?, marginRatio: Float = 0f) {
        val short = minOf(w, h)
        val a = (alpha * 255).toInt().coerceIn(0, 255)
        for (c in lay.controls) {
            if (c.scene != -1 && c.scene != scene) continue
            val x = Letterbox.map(c.x, w, marginRatio) - ox; val y = Letterbox.map(c.y, h, marginRatio) - oy
            val col = color(c)
            val r = radius(c, short)
            fill.color = col; fill.alpha = (a * 0.45f).toInt()
            stroke.color = if (c === selected) Color.YELLOW else col; stroke.alpha = a
            dash.color = col; dash.alpha = a
            when (c.type) {
                CType.STICK -> {
                    cv.drawCircle(x, y, r, fill); cv.drawCircle(x, y, r, stroke)
                    cv.drawCircle(x, y, ctx.dp(10).toFloat(), stroke)
                }
                CType.AIM -> {
                    cv.drawCircle(x, y, r, dash)
                    cv.drawCircle(x, y, ctx.dp(16).toFloat(), fill); cv.drawCircle(x, y, ctx.dp(16).toFloat(), stroke)
                }
                CType.MACRO -> {
                    cv.drawCircle(x, y, r, fill); cv.drawCircle(x, y, r, stroke)
                    c.steps.forEachIndexed { i, s ->
                        val sx = Letterbox.map(s.x, w, marginRatio) - ox; val sy = Letterbox.map(s.y, h, marginRatio) - oy
                        cv.drawCircle(sx, sy, ctx.dp(12).toFloat(), dash)
                        txt.alpha = a
                        cv.drawText("${i + 1}", sx, sy + ctx.dp(5), txt)
                    }
                }
                else -> { cv.drawCircle(x, y, r, fill); cv.drawCircle(x, y, r, stroke) }
            }
            txt.alpha = a
            val ty = if (c.type == CType.STICK || c.type == CType.AIM) y + ctx.dp(34) else y + ctx.dp(5)
            cv.drawText(label(c), x, ty, txt)
        }
    }
}
