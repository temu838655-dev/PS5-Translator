package com.dichgame.app

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/**
 * Nền "kính" mờ dùng cho bottom sheet và nút tròn trên thanh tiêu đề.
 */
class GlassDrawable(
    private val radius: Float,
    private val strong: Boolean = false,
    private val topOnly: Boolean = false,
    private val base: Int = 0,
    private val edge: Int = 0,
    private val tint: Int = 0,
    private val edgePx: Float = 1f,
) : Drawable() {
    private val baseP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tintP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edgeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val sheenP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val rect = RectF()
    private val path = Path()
    private var sheen = false
    private var sx0 = 0f
    private var sx1 = 0f
    private var sy = 0f

    override fun onBoundsChange(b: Rect) {
        super.onBoundsChange(b)
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 1f || h <= 1f) { rect.setEmpty(); return }
        val sw = edgePx.coerceAtLeast(1f)
        edgeP.strokeWidth = sw
        sheenP.strokeWidth = sw
        val half = sw / 2f
        val extra = if (topOnly) radius * 2f + sw else 0f
        rect.set(b.left + half, b.top + half, b.right - half, b.bottom - half + extra)
        val r = minOf(radius, minOf(rect.width(), rect.height()) / 2f)
        path.reset()
        path.addRoundRect(rect, r, r, Path.Direction.CW)

        if (base != 0) baseP.color = base
        val top = if (strong) 0x26FFFFFF else 0x16FFFFFF
        val bottom = if (strong) 0x10FFFFFF else 0x06FFFFFF
        fillP.shader = LinearGradient(0f, rect.top, 0f, minOf(rect.bottom, b.bottom.toFloat()), top, bottom, Shader.TileMode.CLAMP)
        if (tint != 0) tintP.color = tint
        if (edge != 0) {
            edgeP.shader = null
            edgeP.color = edge
        } else {
            edgeP.shader = LinearGradient(rect.left, rect.top, rect.right, minOf(rect.bottom, b.bottom.toFloat()), 0x44FFFFFF, 0x14FFFFFF, Shader.TileMode.CLAMP)
        }
        sheen = rect.width() > r * 3f && rect.height() > r * 1.1f
        if (sheen) {
            sx0 = rect.left + r * 0.9f
            sx1 = rect.right - r * 0.9f
            sy = rect.top + sw * 1.6f
            sheenP.shader = LinearGradient(sx0, 0f, sx1, 0f, intArrayOf(0x00FFFFFF, 0x38FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        }
    }

    override fun draw(c: Canvas) {
        if (rect.isEmpty) return
        if (base != 0) c.drawPath(path, baseP)
        c.drawPath(path, fillP)
        if (tint != 0) c.drawPath(path, tintP)
        if (sheen) c.drawLine(sx0, sy, sx1, sy, sheenP)
        c.drawPath(path, edgeP)
    }

    override fun setAlpha(alpha: Int) {
        baseP.alpha = alpha; fillP.alpha = alpha; tintP.alpha = alpha; edgeP.alpha = alpha; sheenP.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(cf: ColorFilter?) {}

    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Bộ dựng giao diện tối ấm / vàng champagne đồng bộ trên toàn bộ ứng dụng. */
object Ui {
    val BG = Color.parseColor("#161514")
    val CARD = Color.parseColor("#252422")
    val CARD2 = Color.parseColor("#333230")
    val LINE = Color.parseColor("#22FFFFFF")
    val TEXT = Color.WHITE
    val SUB = Color.parseColor("#9E9B96")
    val GOLD = Color.parseColor("#F5C784")
    val GOLD2 = Color.parseColor("#E4A853")
    val GOLD_EDGE = Color.parseColor("#B8925A")
    val DANGER = Color.parseColor("#FF5252")
    val OK = Color.parseColor("#4ADE80")
    val WARN = Color.parseColor("#FBBF24")

    fun dp(c: Context, n: Number): Int = (n.toFloat() * c.resources.displayMetrics.density).toInt()

    fun glass(c: Context, radius: Number = 26, strong: Boolean = false, edge: Int = 0, tint: Int = 0): GlassDrawable =
        GlassDrawable(dp(c, radius).toFloat(), strong, false, 0, edge, tint, dp(c, 1).toFloat())

    /** Nền thẻ bo góc màu than ấm sắc nét; hỗ trợ viền tùy chọn (vd viền vàng cho banner). */
    fun bg(c: Context, color: Int, radius: Number = 18, stroke: Int = 0, strokeDp: Number = 1): Drawable {
        val r = dp(c, radius).toFloat()
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = r
            val edgeColor = when {
                stroke != 0 -> stroke
                color == CARD -> Color.parseColor("#16FFFFFF")
                color == CARD2 -> Color.parseColor("#1EFFFFFF")
                else -> 0
            }
            if (edgeColor != 0) setStroke(dp(c, strokeDp).coerceAtLeast(1), edgeColor)
        }
    }

    fun goldBg(c: Context, radius: Number = 24): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(GOLD, GOLD2)).apply {
            cornerRadius = dp(c, radius).toFloat()
            setStroke(dp(c, 1).coerceAtLeast(1), Color.parseColor("#55FFF2D6"))
        }

    fun ripple(v: View, radius: Number = 18) {
        val mask = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = dp(v.context, radius).toFloat()
        }
        v.foreground = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#24FFFFFF")), null, mask)
    }

    fun tv(c: Context, s: CharSequence, sp: Float = 15f, color: Int = TEXT, bold: Boolean = false): TextView =
        TextView(c).apply {
            text = s
            textSize = sp
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    fun vbox(c: Context): LinearLayout = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
    fun hbox(c: Context): LinearLayout = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }

    fun lp(w: Int = MATCH_PARENT, h: Int = WRAP_CONTENT, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)
    fun lpm(c: Context, top: Number = 0, bottom: Number = 0, w: Int = MATCH_PARENT, h: Int = WRAP_CONTENT, weight: Float = 0f) =
        LinearLayout.LayoutParams(w, h, weight).apply { topMargin = dp(c, top); bottomMargin = dp(c, bottom) }

    fun card(c: Context, pad: Number = 16): LinearLayout = vbox(c).apply {
        background = bg(c, CARD, 18)
        val p = dp(c, pad)
        setPadding(p, p, p, p)
    }

    fun divider(c: Context): View = View(c).apply { setBackgroundColor(LINE) }

    fun section(c: Context, icon: String, title: String): View = hbox(c).apply {
        addView(tv(c, icon, 20f))
        addView(tv(c, title, 18f, TEXT, true).apply { setPadding(dp(c, 10), 0, 0, 0) })
        setPadding(0, 0, 0, dp(c, 8))
    }

    fun badge(c: Context, s: String, color: Int = GOLD): TextView = tv(c, s, 11f, Color.parseColor("#1D160B"), true).apply {
        background = bg(c, color, 12)
        setPadding(dp(c, 8), dp(c, 3), dp(c, 8), dp(c, 3))
    }

    fun button(c: Context, text: String, primary: Boolean = false, onClick: () -> Unit): TextView = TextView(c).apply {
        this.text = text
        textSize = 15f
        gravity = Gravity.CENTER
        setTextColor(if (primary) Color.parseColor("#241908") else TEXT)
        setTypeface(typeface, Typeface.BOLD)
        background = if (primary) goldBg(c, 22) else bg(c, CARD2, 22)
        val v = dp(c, 13)
        setPadding(dp(c, 18), v, dp(c, 18), v)
        isClickable = true
        isFocusable = true
        ripple(this, 22)
        setOnClickListener { onClick() }
    }

    /** Nút trắng bo tròn kiểu "Chọn trong Kho game" (biểu tượng + chữ đen đậm). */
    fun whitePillButton(c: Context, icon: ToolIcon.Kind, text: String, onClick: () -> Unit): View {
        val row = hbox(c)
        row.gravity = Gravity.CENTER
        row.background = bg(c, Color.WHITE, 26)
        row.setPadding(dp(c, 18), dp(c, 13), dp(c, 18), dp(c, 13))
        row.addView(ToolIcon(c, icon, Color.parseColor("#1A1918")), lp(dp(c, 20), dp(c, 20)).apply { rightMargin = dp(c, 10) })
        row.addView(tv(c, text, 15.5f, Color.parseColor("#1A1918"), true))
        row.isClickable = true
        row.isFocusable = true
        ripple(row, 26)
        row.setOnClickListener { onClick() }
        return row
    }

    /** Hàng chữ hành động (vàng hoặc đỏ) nằm trong thẻ. */
    fun actionTextRow(c: Context, text: String, color: Int = GOLD, padH: Number = 16, padV: Number = 14, onClick: () -> Unit): TextView =
        tv(c, text, 16f, color, false).apply {
            setPadding(dp(c, padH), dp(c, padV), dp(c, padH), dp(c, padV))
            isClickable = true
            isFocusable = true
            ripple(this, 16)
            setOnClickListener { onClick() }
        }

    /** Hàng có nút (+) tròn màu vàng + chữ vàng (dùng cho "+ Thêm khóa"). */
    fun plusRow(c: Context, text: String, onClick: () -> Unit): View {
        val row = hbox(c)
        row.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14))
        val circle = TextView(c).apply {
            this.text = "+"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#21180A"))
            setTypeface(typeface, Typeface.BOLD)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(GOLD) }
        }
        row.addView(circle, lp(dp(c, 24), dp(c, 24)).apply { rightMargin = dp(c, 14) })
        row.addView(tv(c, text, 16f, GOLD, false), lp(0, WRAP_CONTENT, 1f))
        row.isClickable = true
        row.isFocusable = true
        ripple(row, 16)
        row.setOnClickListener { onClick() }
        return row
    }

    fun field(c: Context, hint: String, value: String, password: Boolean = false): android.widget.EditText = android.widget.EditText(c).apply {
        this.hint = hint
        setText(value)
        setTextColor(TEXT)
        setHintTextColor(Color.parseColor("#66FFFFFF"))
        textSize = 15f
        background = bg(c, CARD2, 14)
        val p = dp(c, 14)
        setPadding(p, p, p, p)
        isSingleLine = true
        inputType = if (password) android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        else android.text.InputType.TYPE_CLASS_TEXT
    }

    private fun tint(on: Int, off: Int) =
        ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(on, off))

    fun goldSwitch(c: Context, checked: Boolean, onChange: (Boolean) -> Unit): Switch = Switch(c).apply {
        isChecked = checked
        thumbTintList = tint(Color.WHITE, Color.WHITE)
        trackTintList = tint(GOLD, Color.parseColor("#4D4B48"))
        setOnCheckedChangeListener { _, v -> onChange(v) }
    }

    fun switchRow(c: Context, title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val row = hbox(c)
        val col = vbox(c)
        col.addView(tv(c, title, 15.5f, TEXT, false))
        if (sub != null) col.addView(tv(c, sub, 12.5f, SUB).apply { setPadding(0, dp(c, 3), 0, 0) })
        row.addView(col, lp(0, WRAP_CONTENT, 1f))
        row.addView(goldSwitch(c, checked, onChange), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { leftMargin = dp(c, 12) })
        return row
    }

    fun seekRow(c: Context, title: String, label: (Int) -> String, lo: Int, hi: Int, value: Int, onChange: (Int) -> Unit): View {
        val box = vbox(c)
        val head = hbox(c)
        val vt = tv(c, label(value), 14.5f, SUB)
        head.addView(tv(c, title, 15.5f, TEXT, false), lp(0, WRAP_CONTENT, 1f))
        head.addView(vt)
        val sb = styledSeek(c, lo, hi, value) { v ->
            vt.text = label(v)
            onChange(v)
        }
        box.addView(head)
        box.addView(sb, lpm(c, 8))
        return box
    }

    fun styledSeek(c: Context, lo: Int, hi: Int, value: Int, onChange: (Int) -> Unit): SeekBar = SeekBar(c).apply {
        max = hi - lo
        progress = (value - lo).coerceIn(0, max)
        progressTintList = ColorStateList.valueOf(GOLD)
        thumbTintList = ColorStateList.valueOf(Color.WHITE)
        progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#3D3B38"))
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) onChange(p + lo)
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
    }

    /** Thanh trượt có biểu tượng hai đầu (🐢 … 🐇 hoặc A … A). */
    fun seekIcons(c: Context, left: String, right: String, lo: Int, hi: Int, value: Int, leftSp: Float = 18f, rightSp: Float = 18f, onChange: (Int) -> Unit): View {
        val row = hbox(c)
        row.addView(tv(c, left, leftSp, SUB).apply { setPadding(0, 0, dp(c, 6), 0) })
        row.addView(styledSeek(c, lo, hi, value, onChange), lp(0, WRAP_CONTENT, 1f))
        row.addView(tv(c, right, rightSp, SUB).apply { setPadding(dp(c, 6), 0, 0, 0) })
        return row
    }

    fun pick(a: Activity, title: String, options: List<String>, onPick: (Int) -> Unit) {
        AlertDialog.Builder(a, R.style.DgDialog)
            .setTitle(title)
            .setItems(options.toTypedArray()) { _, i -> onPick(i) }
            .show()
    }

    /** Hàng chọn giá trị màu vàng kèm mũi tên ↕ (ngang hoặc 2 dòng khi [stacked] = true). */
    fun pickerRow(
        a: Activity,
        title: String,
        current: () -> String,
        options: () -> List<String>,
        stacked: Boolean = false,
        padH: Number = 0,
        padV: Number = 12,
        onPick: (Int) -> Unit,
    ): View {
        val valueTv = tv(a, current(), 15.5f, GOLD, false).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val arrow = ToolIcon(a, ToolIcon.Kind.CHEVRON_UD, GOLD)
        val valBox = hbox(a).apply {
            addView(valueTv)
            addView(arrow, lp(dp(a, 14), dp(a, 14)).apply { leftMargin = dp(a, 4) })
        }
        val root: LinearLayout = if (stacked) {
            vbox(a).apply {
                setPadding(dp(a, padH), dp(a, padV), dp(a, padH), dp(a, padV))
                addView(tv(a, title, 15.5f, TEXT, false))
                addView(valBox, lpm(a, 8, 0, WRAP_CONTENT, WRAP_CONTENT))
            }
        } else {
            hbox(a).apply {
                setPadding(dp(a, padH), dp(a, padV), dp(a, padH), dp(a, padV))
                addView(tv(a, title, 15.5f, TEXT, false), lp(0, WRAP_CONTENT, 1f))
                addView(valBox, lp(WRAP_CONTENT, WRAP_CONTENT).apply { leftMargin = dp(a, 12) })
            }
        }
        root.isClickable = true
        root.isFocusable = true
        ripple(root, 14)
        root.setOnClickListener {
            pick(a, title, options()) { i ->
                onPick(i)
                valueTv.text = current()
            }
        }
        return root
    }

    /** Giữ tương thích với mọi màn hình khác đang gọi dropRow. */
    fun dropRow(a: Activity, title: String, current: () -> String, options: () -> List<String>, onPick: (Int) -> Unit): View =
        pickerRow(a, title, current, options, stacked = false, padH = 0, padV = 11, onPick = onPick)

    /** Thanh chọn kiểu viên thuốc xám tối với mục đang chọn nổi sáng (giống ảnh Giọng đọc). */
    fun pillSegment(a: Activity, labels: List<String>, selected: Int, onPick: (Int) -> Unit): View {
        val seg = hbox(a)
        seg.background = bg(a, Color.parseColor("#2A2927"), 22)
        val pad = dp(a, 3)
        seg.setPadding(pad, pad, pad, pad)
        labels.forEachIndexed { i, l ->
            seg.addView(TextView(a).apply {
                text = l
                textSize = if (labels.size >= 3) 13f else 14.5f
                gravity = Gravity.CENTER
                setTextColor(if (i == selected) Color.WHITE else Color.parseColor("#D5D2CD"))
                if (i == selected) {
                    background = bg(a, Color.parseColor("#63615E"), 19)
                    setTypeface(typeface, Typeface.BOLD)
                }
                val hPad = if (labels.size >= 3) 6 else 12
                setPadding(dp(a, hPad), dp(a, 9), dp(a, hPad), dp(a, 9))
                maxLines = 1
                setOnClickListener { onPick(i) }
            }, lp(0, WRAP_CONTENT, 1f))
        }
        return seg
    }

    /** Thanh chọn chuẩn (tương thích ngược cho các màn hình cũ). */
    fun segmented(a: Activity, labels: List<String>, selected: Int, onPick: (Int) -> Unit): View =
        pillSegment(a, labels, selected, onPick)

    /** Hàng tăng/giảm số lượng dạng viên thuốc (− | +) giống "Câu trước gửi kèm". */
    fun stepperRow(c: Context, title: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit): View {
        var cur = value.coerceIn(min, max)
        val row = hbox(c)
        row.setPadding(dp(c, 16), dp(c, 12), dp(c, 14), dp(c, 12))
        row.addView(tv(c, title, 15.5f, TEXT, false), lp(0, WRAP_CONTENT, 1f))
        val valTv = tv(c, cur.toString(), 15.5f, SUB).apply {
            setPadding(dp(c, 8), 0, dp(c, 12), 0)
        }
        row.addView(valTv)
        val capsule = hbox(c).apply {
            background = bg(c, CARD2, 18)
        }
        fun btn(label: String, delta: Int) = TextView(c).apply {
            text = label
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(TEXT)
            setOnClickListener {
                val next = (cur + delta).coerceIn(min, max)
                if (next != cur) {
                    cur = next
                    valTv.text = cur.toString()
                    onChange(cur)
                }
            }
        }
        capsule.addView(btn("−", -1), lp(dp(c, 42), dp(c, 34)))
        capsule.addView(View(c).apply { setBackgroundColor(Color.parseColor("#33FFFFFF")) }, lp(1, dp(c, 18)))
        capsule.addView(btn("+", 1), lp(dp(c, 42), dp(c, 34)))
        row.addView(capsule)
        return row
    }

    /** Ô biểu tượng vuông bo tròn sắc nét (30dp) với biểu tượng trắng ở giữa. */
    fun iconTile(c: Context, kind: ToolIcon.Kind, c1: Int, c2: Int = c1, size: Number = 32): View {
        val box = FrameLayout(c)
        box.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2)).apply {
            cornerRadius = dp(c, size.toFloat() * 0.27f).toFloat()
        }
        val s = dp(c, size.toFloat() * 0.60f)
        box.addView(ToolIcon(c, kind, Color.WHITE, c2), FrameLayout.LayoutParams(s, s, Gravity.CENTER))
        return box
    }

    /** Hàng cài đặt kiểu iOS: ô biểu tượng màu, tiêu đề trái, giá trị xám bên phải và mũi tên ›. */
    fun settingRow(c: Context, tile: View?, title: String, rightValue: String? = null, onClick: () -> Unit): View {
        val row = hbox(c)
        row.setPadding(dp(c, 16), dp(c, 13), dp(c, 14), dp(c, 13))
        if (tile != null) row.addView(tile, lp(dp(c, 32), dp(c, 32)).apply { rightMargin = dp(c, 14) })
        row.addView(tv(c, title, 16f, TEXT, false).apply { maxLines = 1 }, lp(0, WRAP_CONTENT, 1f))
        if (!rightValue.isNullOrEmpty()) {
            row.addView(tv(c, rightValue, 15f, SUB).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.END
                maxWidth = dp(c, 135)
                setPadding(dp(c, 8), 0, dp(c, 6), 0)
            })
        }
        row.addView(tv(c, "›", 22f, Color.parseColor("#6E6C68")))
        row.isClickable = true
        row.isFocusable = true
        ripple(row, 16)
        row.setOnClickListener { onClick() }
        return row
    }

    /** Hàng điều hướng 2 dòng (tiêu đề + mô tả phụ bên dưới), tương thích ngược cho các màn hình phụ. */
    fun navRow(c: Context, tile: View?, title: String, value: String?, onClick: () -> Unit): View {
        val row = hbox(c)
        row.setPadding(dp(c, 16), dp(c, 13), dp(c, 14), dp(c, 13))
        if (tile != null) row.addView(tile, lp(dp(c, 34), dp(c, 34)).apply { rightMargin = dp(c, 12) })
        val col = vbox(c)
        col.addView(tv(c, title, 15.5f, TEXT, true).apply { maxLines = 1 })
        if (!value.isNullOrEmpty()) col.addView(tv(c, value, 13f, SUB).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(c, 2), 0, 0)
        })
        row.addView(col, lp(0, WRAP_CONTENT, 1f))
        row.addView(tv(c, "›", 22f, Color.parseColor("#6E6C68")).apply { setPadding(dp(c, 8), 0, 0, 0) })
        row.isClickable = true
        row.isFocusable = true
        ripple(row, 16)
        row.setOnClickListener { onClick() }
        return row
    }

    /** Nút tròn xám tối viền mảnh (nút quay lại < giống ảnh). */
    fun circleBtn(c: Context, kind: ToolIcon.Kind, size: Number = 40, onClick: () -> Unit): View {
        val f = FrameLayout(c)
        f.background = bg(c, Color.parseColor("#2E2D2B"), size, Color.parseColor("#2EFFFFFF"), 1)
        val s = dp(c, 20)
        f.addView(ToolIcon(c, kind, TEXT), FrameLayout.LayoutParams(s, s, Gravity.CENTER))
        f.isClickable = true
        f.isFocusable = true
        ripple(f, size)
        f.setOnClickListener { onClick() }
        return f
    }

    /** Nút viên thuốc góc phải trên (dùng cho nút "Xong" trên trang Cài đặt). */
    fun pillBtn(c: Context, label: String, color: Int = GOLD, onClick: () -> Unit): TextView = TextView(c).apply {
        text = label
        textSize = 15.5f
        gravity = Gravity.CENTER
        setTextColor(color)
        setTypeface(typeface, Typeface.BOLD)
        background = bg(c, Color.parseColor("#2E2D2B"), 20, Color.parseColor("#22FFFFFF"), 1)
        setPadding(dp(c, 18), dp(c, 8), dp(c, 18), dp(c, 8))
        isClickable = true
        isFocusable = true
        ripple(this, 20)
        setOnClickListener { onClick() }
    }

    /** Bảng trượt từ dưới lên (bottom sheet) nền tối ấm; từ Android 12 làm mờ phía sau. */
    fun sheet(a: Activity, build: LinearLayout.(Dialog) -> Unit) {
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = vbox(a)
        box.background = GlassDrawable(dp(a, 28).toFloat(), true, true, Color.parseColor("#F41C1B19"), 0, 0, dp(a, 1).toFloat())
        val p = dp(a, 20)
        box.setPadding(p, dp(a, 10), p, p * 2)
        box.addView(View(a).apply { background = bg(a, Color.parseColor("#44FFFFFF"), 3) },
            lp(dp(a, 40), dp(a, 5)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(a, 14) })
        box.build(d)
        val sv = ScrollView(a)
        sv.addView(box)
        d.setContentView(sv)
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
            setLayout(MATCH_PARENT, WRAP_CONTENT)
            setDimAmount(0.55f)
            if (Build.VERSION.SDK_INT >= 31) {
                try {
                    addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    val lp = attributes
                    lp.blurBehindRadius = 36
                    attributes = lp
                } catch (_: Throwable) {
                }
            }
        }
        d.show()
    }
}

fun LinearLayout.put(v: View, top: Number = 0, bottom: Number = 0): View {
    addView(v, Ui.lpm(context, top, bottom))
    return v
}

/** Nhóm: tiêu đề mục chữ thường thanh lịch phía trên + thẻ tối ấm bên dưới. */
fun LinearLayout.group(title: String?, pad: Number = 16, top: Number = 16, build: LinearLayout.() -> Unit): LinearLayout {
    if (!title.isNullOrEmpty()) {
        addView(Ui.tv(context, title, 14f, Ui.SUB, true).apply { setPadding(Ui.dp(context, 12), 0, 0, 0) }, Ui.lpm(context, top, 8))
    }
    val card = Ui.card(context, pad)
    card.build()
    addView(card, Ui.lpm(context, if (title.isNullOrEmpty()) top else 0, 0))
    return card
}

/** Ghi chú nhỏ dưới thẻ (căn lề đồng bộ với ảnh mẫu). */
fun LinearLayout.caption(text: String, top: Number = 8, bottom: Number = 4) {
    addView(Ui.tv(context, text, 13f, Ui.SUB).apply {
        setLineSpacing(Ui.dp(context, 2).toFloat(), 1f)
        setPadding(Ui.dp(context, 12), 0, Ui.dp(context, 12), 0)
    }, Ui.lpm(context, top, bottom))
}

/** Đường kẻ mảnh giữa các hàng trong thẻ; [start] dp chừa lề trái cho ô biểu tượng. */
fun LinearLayout.divide(start: Number = 0) {
    addView(Ui.divider(context), Ui.lp(MATCH_PARENT, 1).apply { leftMargin = Ui.dp(context, start) })
}

/**
 * Màn hình chuẩn: nền than ấm, thanh trên có nút quay lại tròn (<) bên trái và tiêu đề giữa,
 * hoặc chế độ [largeTitle] với nút viên thuốc bên phải (như "Xong" + tiêu đề lớn "Cài đặt").
 */
fun Activity.screen(
    title: String,
    back: Boolean = true,
    rightPillText: String? = null,
    onRightPill: (() -> Unit)? = null,
    largeTitle: Boolean = false,
    build: LinearLayout.() -> Unit,
) {
    window.statusBarColor = Ui.BG
    window.navigationBarColor = Ui.BG
    val frame = FrameLayout(this)
    frame.addView(GlowBackground(this, true), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    val root = Ui.vbox(this)
    val d40 = Ui.dp(this, 40)
    val bar = FrameLayout(this)
    bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 6))
    if (!largeTitle && title.isNotEmpty()) {
        bar.addView(Ui.tv(this, title, 17.5f, Ui.TEXT, true).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, FrameLayout.LayoutParams(MATCH_PARENT, d40, Gravity.CENTER).apply {
            leftMargin = Ui.dp(this@screen, 54); rightMargin = Ui.dp(this@screen, 54)
        })
    }
    if (back) {
        bar.addView(Ui.circleBtn(this, ToolIcon.Kind.BACK, 40) { finish() },
            FrameLayout.LayoutParams(d40, d40, Gravity.START or Gravity.CENTER_VERTICAL))
    }
    if (!rightPillText.isNullOrEmpty() && onRightPill != null) {
        bar.addView(Ui.pillBtn(this, rightPillText) { onRightPill() },
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL))
    }
    val content = Ui.vbox(this)
    val p = Ui.dp(this, 16)
    content.setPadding(p, if (largeTitle) Ui.dp(this, 4) else p / 2, p, p * 2)
    if (largeTitle && title.isNotEmpty()) {
        content.addView(Ui.tv(this, title, 31f, Ui.TEXT, true), Ui.lpm(this, 0, 14))
    }
    content.build()
    if (back || (!largeTitle && title.isNotEmpty()) || !rightPillText.isNullOrEmpty()) {
        root.addView(bar, Ui.lp(MATCH_PARENT, WRAP_CONTENT))
    }
    val sv = ScrollView(this)
    sv.isVerticalScrollBarEnabled = false
    sv.addView(content)
    root.addView(sv, Ui.lp(MATCH_PARENT, 0, 1f))
    frame.addView(root, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    setContentView(frame)
}
