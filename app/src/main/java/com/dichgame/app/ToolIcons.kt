package com.dichgame.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

/**
 * Biểu tượng vẽ bằng nét cho thanh công cụ dịch video trên web (không phụ thuộc phông emoji).
 * [color] là màu nét, [knock] là màu nền để khoét chữ trên biểu tượng dịch.
 */
class ToolIcon(c: Context, var kind: Kind, var color: Int, private val knock: Int = 0) : View(c) {
    enum class Kind {
        TRANSLATE, SCAN, CC, CROP, TEXT_SIZE, SPEAKER_ON, SPEAKER_OFF, PAUSE, PLAY, SEARCH, GEAR, SUBS, DIAL, ZOOM, ROTATE, HELP, CLOSE, GAMEPAD, HOME, CHEVRON, NEXT, BACK, UI_TEXT, BOLT,
        BUBBLE_A, WAVE, SUB_FRAME, BELL, ALERT_MSG, DOC, CROWN, SPARKLE, ROSETTE, CHIP, GRID, CHEVRON_UD,
        LAYERS, WIFI, LINK, USER, SUN_DIAL, SCREEN_ROTATE, DUALSENSE, CHAT_BUBBLE
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val r = RectF()

    fun set(k: Kind, col: Int) { kind = k; color = col; invalidate() }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val s = minOf(w, h)
        val ox = (w - s) / 2f
        val oy = (h - s) / 2f
        cv.save()
        cv.translate(ox, oy)
        val d = resources.displayMetrics.density
        val sw = maxOf(1.6f * d, s * 0.075f)
        p.color = color
        p.strokeWidth = sw
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.style = Paint.Style.STROKE
        p.typeface = Typeface.DEFAULT_BOLD
        when (kind) {
            Kind.TRANSLATE -> {
                p.style = Paint.Style.FILL
                r.set(s * 0.36f, s * 0.36f, s * 0.98f, s * 0.96f)
                cv.drawRoundRect(r, s * 0.12f, s * 0.12f, p)
                p.color = knock
                p.textAlign = Paint.Align.CENTER
                p.textSize = s * 0.40f
                cv.drawText("文", s * 0.67f, s * 0.80f, p)
                p.color = color
                r.set(s * 0.02f, s * 0.04f, s * 0.64f, s * 0.64f)
                cv.drawRoundRect(r, s * 0.12f, s * 0.12f, p)
                p.color = knock
                p.style = Paint.Style.STROKE
                p.strokeWidth = sw * 0.9f
                cv.drawRoundRect(r, s * 0.12f, s * 0.12f, p)
                p.style = Paint.Style.FILL
                p.textSize = s * 0.46f
                cv.drawText("A", s * 0.33f, s * 0.50f, p)
            }
            Kind.SCAN -> {
                val a = s * 0.10f
                val b = s * 0.90f
                val q = s * 0.26f
                path.reset()
                path.moveTo(a, a + q); path.lineTo(a, a); path.lineTo(a + q, a)
                path.moveTo(b - q, a); path.lineTo(b, a); path.lineTo(b, a + q)
                path.moveTo(b, b - q); path.lineTo(b, b); path.lineTo(b - q, b)
                path.moveTo(a + q, b); path.lineTo(a, b); path.lineTo(a, b - q)
                cv.drawPath(path, p)
                cv.drawLine(s * 0.28f, s * 0.36f, s * 0.72f, s * 0.36f, p)
                cv.drawLine(s * 0.28f, s * 0.50f, s * 0.72f, s * 0.50f, p)
                cv.drawLine(s * 0.28f, s * 0.64f, s * 0.56f, s * 0.64f, p)
            }
            Kind.CC -> {
                r.set(s * 0.06f, s * 0.18f, s * 0.94f, s * 0.82f)
                cv.drawRoundRect(r, s * 0.14f, s * 0.14f, p)
                p.style = Paint.Style.FILL
                p.textAlign = Paint.Align.CENTER
                p.textSize = s * 0.36f
                cv.drawText("CC", s * 0.5f, s * 0.63f, p)
            }
            Kind.CROP -> {
                path.reset()
                path.moveTo(s * 0.28f, s * 0.04f); path.lineTo(s * 0.28f, s * 0.72f); path.lineTo(s * 0.96f, s * 0.72f)
                path.moveTo(s * 0.04f, s * 0.28f); path.lineTo(s * 0.72f, s * 0.28f); path.lineTo(s * 0.72f, s * 0.96f)
                cv.drawPath(path, p)
            }
            Kind.TEXT_SIZE -> {
                p.style = Paint.Style.FILL
                p.textAlign = Paint.Align.CENTER
                p.textSize = s * 0.52f
                cv.drawText("A", s * 0.22f, s * 0.84f, p)
                p.textSize = s * 0.86f
                cv.drawText("A", s * 0.66f, s * 0.84f, p)
            }
            Kind.SPEAKER_ON, Kind.SPEAKER_OFF -> {
                p.style = Paint.Style.STROKE
                path.reset()
                path.moveTo(s * 0.08f, s * 0.38f); path.lineTo(s * 0.26f, s * 0.38f); path.lineTo(s * 0.50f, s * 0.16f)
                path.lineTo(s * 0.50f, s * 0.84f); path.lineTo(s * 0.26f, s * 0.62f); path.lineTo(s * 0.08f, s * 0.62f); path.close()
                cv.drawPath(path, p)
                if (kind == Kind.SPEAKER_ON) {
                    r.set(s * 0.46f, s * 0.32f, s * 0.78f, s * 0.68f); cv.drawArc(r, -55f, 110f, false, p)
                    r.set(s * 0.42f, s * 0.14f, s * 0.98f, s * 0.86f); cv.drawArc(r, -55f, 110f, false, p)
                } else {
                    cv.drawLine(s * 0.64f, s * 0.38f, s * 0.92f, s * 0.62f, p)
                    cv.drawLine(s * 0.92f, s * 0.38f, s * 0.64f, s * 0.62f, p)
                }
            }
            Kind.PAUSE -> {
                p.style = Paint.Style.FILL
                r.set(s * 0.22f, s * 0.16f, s * 0.42f, s * 0.84f); cv.drawRoundRect(r, s * 0.05f, s * 0.05f, p)
                r.set(s * 0.58f, s * 0.16f, s * 0.78f, s * 0.84f); cv.drawRoundRect(r, s * 0.05f, s * 0.05f, p)
            }
            Kind.PLAY -> {
                p.style = Paint.Style.FILL
                path.reset()
                path.moveTo(s * 0.26f, s * 0.14f); path.lineTo(s * 0.86f, s * 0.50f); path.lineTo(s * 0.26f, s * 0.86f); path.close()
                cv.drawPath(path, p)
            }
            Kind.SEARCH -> {
                cv.drawCircle(s * 0.42f, s * 0.42f, s * 0.28f, p)
                cv.drawLine(s * 0.63f, s * 0.63f, s * 0.90f, s * 0.90f, p)
            }
            Kind.SUBS -> {
                r.set(s * 0.06f, s * 0.18f, s * 0.94f, s * 0.82f)
                cv.drawRoundRect(r, s * 0.14f, s * 0.14f, p)
                cv.drawLine(s * 0.22f, s * 0.46f, s * 0.50f, s * 0.46f, p)
                cv.drawLine(s * 0.60f, s * 0.46f, s * 0.78f, s * 0.46f, p)
                cv.drawLine(s * 0.22f, s * 0.64f, s * 0.64f, s * 0.64f, p)
            }
            Kind.UI_TEXT -> {
                // cửa sổ menu của game: thanh tiêu đề + hai dòng danh sách (ô vuông nhỏ + chữ)
                r.set(s * 0.08f, s * 0.12f, s * 0.92f, s * 0.88f)
                cv.drawRoundRect(r, s * 0.12f, s * 0.12f, p)
                cv.drawLine(s * 0.08f, s * 0.36f, s * 0.92f, s * 0.36f, p)
                cv.drawLine(s * 0.24f, s * 0.24f, s * 0.58f, s * 0.24f, p)
                p.style = Paint.Style.FILL
                r.set(s * 0.22f, s * 0.50f, s * 0.32f, s * 0.60f)
                cv.drawRect(r, p)
                r.set(s * 0.22f, s * 0.68f, s * 0.32f, s * 0.78f)
                cv.drawRect(r, p)
                p.style = Paint.Style.STROKE
                cv.drawLine(s * 0.42f, s * 0.55f, s * 0.78f, s * 0.55f, p)
                cv.drawLine(s * 0.42f, s * 0.73f, s * 0.70f, s * 0.73f, p)
            }
            Kind.DIAL -> {
                r.set(s * 0.08f, s * 0.18f, s * 0.92f, s * 1.02f)
                cv.drawArc(r, 180f, 180f, false, p)
                cv.drawLine(s * 0.08f, s * 0.60f, s * 0.92f, s * 0.60f, p)
                cv.drawLine(s * 0.50f, s * 0.60f, s * 0.72f, s * 0.34f, p)
                p.style = Paint.Style.FILL
                cv.drawCircle(s * 0.50f, s * 0.60f, s * 0.06f, p)
                p.style = Paint.Style.STROKE
            }
            Kind.ZOOM -> {
                cv.drawCircle(s * 0.42f, s * 0.42f, s * 0.30f, p)
                cv.drawLine(s * 0.64f, s * 0.64f, s * 0.92f, s * 0.92f, p)
                cv.drawLine(s * 0.28f, s * 0.42f, s * 0.56f, s * 0.42f, p)
                cv.drawLine(s * 0.42f, s * 0.28f, s * 0.42f, s * 0.56f, p)
            }
            Kind.ROTATE -> {
                r.set(s * 0.14f, s * 0.14f, s * 0.86f, s * 0.86f)
                cv.drawArc(r, -60f, 270f, false, p)
                p.style = Paint.Style.FILL
                path.reset()
                path.moveTo(s * 0.238f, s * 0.233f); path.lineTo(s * 0.236f, s * 0.417f); path.lineTo(s * 0.080f, s * 0.327f); path.close()
                cv.drawPath(path, p)
                p.style = Paint.Style.STROKE
            }
            Kind.HELP -> {
                cv.drawCircle(s * 0.5f, s * 0.5f, s * 0.42f, p)
                p.style = Paint.Style.FILL
                p.textAlign = Paint.Align.CENTER
                p.textSize = s * 0.58f
                cv.drawText("?", s * 0.5f, s * 0.70f, p)
            }
            Kind.CLOSE -> {
                cv.drawLine(s * 0.24f, s * 0.24f, s * 0.76f, s * 0.76f, p)
                cv.drawLine(s * 0.76f, s * 0.24f, s * 0.24f, s * 0.76f, p)
            }
            Kind.GAMEPAD -> {
                r.set(s * 0.06f, s * 0.26f, s * 0.94f, s * 0.78f)
                cv.drawRoundRect(r, s * 0.24f, s * 0.24f, p)
                cv.drawLine(s * 0.20f, s * 0.52f, s * 0.40f, s * 0.52f, p)
                cv.drawLine(s * 0.30f, s * 0.42f, s * 0.30f, s * 0.62f, p)
                p.style = Paint.Style.FILL
                cv.drawCircle(s * 0.64f, s * 0.46f, s * 0.05f, p)
                cv.drawCircle(s * 0.76f, s * 0.58f, s * 0.05f, p)
                p.style = Paint.Style.STROKE
            }
            Kind.HOME -> {
                path.reset()
                path.moveTo(s * 0.12f, s * 0.50f); path.lineTo(s * 0.5f, s * 0.16f); path.lineTo(s * 0.88f, s * 0.50f)
                path.moveTo(s * 0.24f, s * 0.42f); path.lineTo(s * 0.24f, s * 0.84f); path.lineTo(s * 0.76f, s * 0.84f); path.lineTo(s * 0.76f, s * 0.42f)
                path.moveTo(s * 0.42f, s * 0.84f); path.lineTo(s * 0.42f, s * 0.60f); path.lineTo(s * 0.58f, s * 0.60f); path.lineTo(s * 0.58f, s * 0.84f)
                cv.drawPath(path, p)
            }
            Kind.BACK -> {
                path.reset()
                path.moveTo(s * 0.62f, s * 0.18f); path.lineTo(s * 0.32f, s * 0.50f); path.lineTo(s * 0.62f, s * 0.82f)
                cv.drawPath(path, p)
            }
            Kind.BOLT -> {
                // tia chớp (dịch nhanh)
                p.style = Paint.Style.FILL
                path.reset()
                path.moveTo(s * 0.60f, s * 0.04f); path.lineTo(s * 0.20f, s * 0.56f); path.lineTo(s * 0.46f, s * 0.56f)
                path.lineTo(s * 0.38f, s * 0.96f); path.lineTo(s * 0.80f, s * 0.40f); path.lineTo(s * 0.54f, s * 0.40f)
                path.close()
                cv.drawPath(path, p)
                p.style = Paint.Style.STROKE
            }
            Kind.CHEVRON -> {
                path.reset()
                path.moveTo(s * 0.24f, s * 0.38f); path.lineTo(s * 0.5f, s * 0.64f); path.lineTo(s * 0.76f, s * 0.38f)
                cv.drawPath(path, p)
            }
            Kind.NEXT -> {
                path.reset()
                path.moveTo(s * 0.38f, s * 0.24f); path.lineTo(s * 0.64f, s * 0.5f); path.lineTo(s * 0.38f, s * 0.76f)
                cv.drawPath(path, p)
            }
            Kind.GEAR -> {
                cv.drawCircle(s * 0.5f, s * 0.5f, s * 0.17f, p)
                for (i in 0 until 8) {
                    cv.save()
                    cv.rotate(i * 45f, s * 0.5f, s * 0.5f)
                    cv.drawLine(s * 0.5f, s * 0.04f, s * 0.5f, s * 0.20f, p)
                    cv.restore()
                }
                cv.drawCircle(s * 0.5f, s * 0.5f, s * 0.31f, p)
            }
            Kind.BUBBLE_A -> {
                // Khung hội thoại chữ A (Cách dịch)
                r.set(s * 0.08f, s * 0.12f, s * 0.92f, s * 0.74f)
                cv.drawRoundRect(r, s * 0.16f, s * 0.16f, p)
                path.reset()
                path.moveTo(s * 0.30f, s * 0.74f); path.lineTo(s * 0.24f, s * 0.92f); path.lineTo(s * 0.48f, s * 0.74f)
                cv.drawPath(path, p)
                p.style = Paint.Style.FILL
                p.textAlign = Paint.Align.CENTER
                p.textSize = s * 0.42f
                cv.drawText("A", s * 0.50f, s * 0.56f, p)
            }
            Kind.WAVE -> {
                // Sóng âm dọc (Giọng đọc)
                p.strokeWidth = maxOf(2.0f * d, s * 0.10f)
                cv.drawLine(s * 0.14f, s * 0.40f, s * 0.14f, s * 0.60f, p)
                cv.drawLine(s * 0.32f, s * 0.24f, s * 0.32f, s * 0.76f, p)
                cv.drawLine(s * 0.50f, s * 0.12f, s * 0.50f, s * 0.88f, p)
                cv.drawLine(s * 0.68f, s * 0.28f, s * 0.68f, s * 0.72f, p)
                cv.drawLine(s * 0.86f, s * 0.40f, s * 0.86f, s * 0.60f, p)
            }
            Kind.SUB_FRAME -> {
                // Bốn góc quét + 3 vạch phụ đề (Phụ đề)
                val a = s * 0.10f
                val b = s * 0.90f
                val q = s * 0.22f
                path.reset()
                path.moveTo(a, a + q); path.lineTo(a, a); path.lineTo(a + q, a)
                path.moveTo(b - q, a); path.lineTo(b, a); path.lineTo(b, a + q)
                path.moveTo(b, b - q); path.lineTo(b, b); path.lineTo(b - q, b)
                path.moveTo(a + q, b); path.lineTo(a, b); path.lineTo(a, b - q)
                cv.drawPath(path, p)
                cv.drawLine(s * 0.28f, s * 0.34f, s * 0.72f, s * 0.34f, p)
                cv.drawLine(s * 0.28f, s * 0.50f, s * 0.72f, s * 0.50f, p)
                cv.drawLine(s * 0.36f, s * 0.66f, s * 0.64f, s * 0.66f, p)
            }
            Kind.BELL -> {
                // Chuông thông báo (Nhận tin mới)
                p.style = Paint.Style.FILL
                path.reset()
                path.moveTo(s * 0.50f, s * 0.10f)
                path.cubicTo(s * 0.26f, s * 0.10f, s * 0.22f, s * 0.34f, s * 0.22f, s * 0.56f)
                path.lineTo(s * 0.12f, s * 0.72f)
                path.lineTo(s * 0.88f, s * 0.72f)
                path.lineTo(s * 0.78f, s * 0.56f)
                path.cubicTo(s * 0.78f, s * 0.34f, s * 0.74f, s * 0.10f, s * 0.50f, s * 0.10f)
                path.close()
                cv.drawPath(path, p)
                cv.drawCircle(s * 0.50f, s * 0.84f, s * 0.09f, p)
            }
            Kind.ALERT_MSG -> {
                // Bong bóng dấu chấm than (Nhật ký lỗi)
                p.style = Paint.Style.FILL
                r.set(s * 0.10f, s * 0.12f, s * 0.90f, s * 0.74f)
                cv.drawRoundRect(r, s * 0.16f, s * 0.16f, p)
                path.reset()
                path.moveTo(s * 0.30f, s * 0.70f); path.lineTo(s * 0.24f, s * 0.92f); path.lineTo(s * 0.48f, s * 0.70f); path.close()
                cv.drawPath(path, p)
                p.color = if (knock != 0) knock else 0xFF7B42F6.toInt()
                p.style = Paint.Style.STROKE
                p.strokeWidth = maxOf(2.2f * d, s * 0.11f)
                cv.drawLine(s * 0.50f, s * 0.26f, s * 0.50f, s * 0.48f, p)
                p.style = Paint.Style.FILL
                cv.drawCircle(s * 0.50f, s * 0.61f, s * 0.055f, p)
            }
            Kind.DOC -> {
                // Tài liệu (Giấy phép mã nguồn mở)
                p.style = Paint.Style.FILL
                path.reset()
                path.moveTo(s * 0.20f, s * 0.08f); path.lineTo(s * 0.62f, s * 0.08f)
                path.lineTo(s * 0.82f, s * 0.28f); path.lineTo(s * 0.82f, s * 0.92f)
                path.lineTo(s * 0.20f, s * 0.92f); path.close()
                cv.drawPath(path, p)
                p.color = if (knock != 0) knock else 0xFF8C8E94.toInt()
                p.style = Paint.Style.STROKE
                p.strokeWidth = maxOf(1.6f * d, s * 0.075f)
                cv.drawLine(s * 0.33f, s * 0.44f, s * 0.69f, s * 0.44f, p)
                cv.drawLine(s * 0.33f, s * 0.59f, s * 0.69f, s * 0.59f, p)
                cv.drawLine(s * 0.33f, s * 0.74f, s * 0.58f, s * 0.74f, p)
            }
            Kind.CROWN -> {
                // Vương miện (AI Tự động / Bản Việt hóa)
                p.style = Paint.Style.FILL
                path.reset()
                path.moveTo(s * 0.14f, s * 0.78f)
                path.lineTo(s * 0.08f, s * 0.30f)
                path.lineTo(s * 0.32f, s * 0.52f)
                path.lineTo(s * 0.50f, s * 0.20f)
                path.lineTo(s * 0.68f, s * 0.52f)
                path.lineTo(s * 0.92f, s * 0.30f)
                path.lineTo(s * 0.86f, s * 0.78f)
                path.close()
                cv.drawPath(path, p)
            }
            Kind.SPARKLE -> {
                // Ngôi sao 4 cánh (Google Gemini)
                p.style = Paint.Style.FILL
                path.reset()
                path.moveTo(s * 0.50f, s * 0.08f)
                path.quadTo(s * 0.54f, s * 0.46f, s * 0.92f, s * 0.50f)
                path.quadTo(s * 0.54f, s * 0.54f, s * 0.50f, s * 0.92f)
                path.quadTo(s * 0.46f, s * 0.54f, s * 0.08f, s * 0.50f)
                path.quadTo(s * 0.46f, s * 0.46f, s * 0.50f, s * 0.08f)
                path.close()
                cv.drawPath(path, p)
            }
            Kind.ROSETTE -> {
                // Hoa 6 cánh (OpenAI)
                p.style = Paint.Style.FILL
                val rad = s * 0.14f
                val dist = s * 0.23f
                for (i in 0 until 6) {
                    val ang = Math.toRadians(i * 60.0)
                    val cx = s * 0.50f + (kotlin.math.cos(ang) * dist).toFloat()
                    val cy = s * 0.50f + (kotlin.math.sin(ang) * dist).toFloat()
                    cv.drawCircle(cx, cy, rad, p)
                }
                p.color = if (knock != 0) knock else 0xFF6ED47E.toInt()
                cv.drawCircle(s * 0.50f, s * 0.50f, s * 0.11f, p)
            }
            Kind.CHIP -> {
                // Vi xử lý (Dịch trên máy)
                r.set(s * 0.22f, s * 0.22f, s * 0.78f, s * 0.78f)
                cv.drawRoundRect(r, s * 0.10f, s * 0.10f, p)
                r.set(s * 0.38f, s * 0.38f, s * 0.62f, s * 0.62f)
                cv.drawRect(r, p)
                for (pos in floatArrayOf(0.34f, 0.50f, 0.66f)) {
                    cv.drawLine(s * pos, s * 0.08f, s * pos, s * 0.22f, p)
                    cv.drawLine(s * pos, s * 0.78f, s * pos, s * 0.92f, p)
                    cv.drawLine(s * 0.08f, s * pos, s * 0.22f, s * pos, p)
                    cv.drawLine(s * 0.78f, s * pos, s * 0.92f, s * pos, p)
                }
            }
            Kind.GRID -> {
                // Lưới 2x2 (Chọn trong Kho game)
                r.set(s * 0.12f, s * 0.12f, s * 0.44f, s * 0.44f); cv.drawRoundRect(r, s * 0.08f, s * 0.08f, p)
                r.set(s * 0.56f, s * 0.12f, s * 0.88f, s * 0.44f); cv.drawRoundRect(r, s * 0.08f, s * 0.08f, p)
                r.set(s * 0.12f, s * 0.56f, s * 0.44f, s * 0.88f); cv.drawRoundRect(r, s * 0.08f, s * 0.08f, p)
                r.set(s * 0.56f, s * 0.56f, s * 0.88f, s * 0.88f); cv.drawRoundRect(r, s * 0.08f, s * 0.08f, p)
            }
            Kind.CHEVRON_UD -> {
                // Mũi tên lên xuống ↕
                path.reset()
                path.moveTo(s * 0.26f, s * 0.38f); path.lineTo(s * 0.50f, s * 0.16f); path.lineTo(s * 0.74f, s * 0.38f)
                path.moveTo(s * 0.26f, s * 0.62f); path.lineTo(s * 0.50f, s * 0.84f); path.lineTo(s * 0.74f, s * 0.62f)
                cv.drawPath(path, p)
            }
            Kind.LAYERS -> {
                // Hai khung chồng nhau (Độ phân giải)
                r.set(s * 0.10f, s * 0.16f, s * 0.72f, s * 0.68f)
                cv.drawRoundRect(r, s * 0.10f, s * 0.10f, p)
                r.set(s * 0.28f, s * 0.34f, s * 0.90f, s * 0.86f)
                cv.drawRoundRect(r, s * 0.10f, s * 0.10f, p)
            }
            Kind.WIFI -> {
                // Sóng Wi-Fi (Tốc độ mạng)
                r.set(s * 0.08f, s * 0.20f, s * 0.92f, s * 1.04f)
                cv.drawArc(r, 225f, 90f, false, p)
                r.set(s * 0.24f, s * 0.38f, s * 0.76f, s * 0.90f)
                cv.drawArc(r, 225f, 90f, false, p)
                p.style = Paint.Style.FILL
                cv.drawCircle(s * 0.50f, s * 0.78f, s * 0.08f, p)
            }
            Kind.LINK -> {
                // Mắt xích liên kết (chỉnh địa chỉ IP)
                cv.save()
                cv.rotate(-45f, s * 0.50f, s * 0.50f)
                r.set(s * 0.14f, s * 0.36f, s * 0.54f, s * 0.64f)
                cv.drawRoundRect(r, s * 0.14f, s * 0.14f, p)
                r.set(s * 0.46f, s * 0.36f, s * 0.86f, s * 0.64f)
                cv.drawRoundRect(r, s * 0.14f, s * 0.14f, p)
                cv.restore()
            }
            Kind.USER -> {
                // Biểu tượng hồ sơ người chơi
                p.style = Paint.Style.FILL
                cv.drawCircle(s * 0.50f, s * 0.32f, s * 0.18f, p)
                r.set(s * 0.18f, s * 0.56f, s * 0.82f, s * 1.02f)
                cv.drawArc(r, 180f, 180f, true, p)
            }
            Kind.SUN_DIAL -> {
                // Đồng hồ mặt trời / tốc độ quét (giống ảnh mẫu màn chơi)
                cv.drawCircle(s * 0.50f, s * 0.50f, s * 0.22f, p)
                cv.drawLine(s * 0.50f, s * 0.50f, s * 0.50f, s * 0.34f, p)
                cv.drawLine(s * 0.50f, s * 0.50f, s * 0.62f, s * 0.56f, p)
                for (i in 0 until 8) {
                    cv.save()
                    cv.rotate(i * 45f, s * 0.50f, s * 0.50f)
                    cv.drawLine(s * 0.50f, s * 0.08f, s * 0.50f, s * 0.18f, p)
                    cv.restore()
                }
            }
            Kind.SCREEN_ROTATE -> {
                // Khung màn hình + 2 mũi tên xoay (giống ảnh mẫu thanh công cụ dọc)
                r.set(s * 0.16f, s * 0.26f, s * 0.84f, s * 0.74f)
                cv.drawRoundRect(r, s * 0.10f, s * 0.10f, p)
                path.reset()
                path.moveTo(s * 0.72f, s * 0.10f); path.lineTo(s * 0.88f, s * 0.10f); path.lineTo(s * 0.88f, s * 0.22f)
                path.moveTo(s * 0.28f, s * 0.90f); path.lineTo(s * 0.12f, s * 0.90f); path.lineTo(s * 0.12f, s * 0.78f)
                cv.drawPath(path, p)
            }
            Kind.CHAT_BUBBLE -> {
                // Bong bóng hội thoại có 2 dòng phụ đề (giống ảnh mẫu thanh công cụ)
                p.style = Paint.Style.FILL
                r.set(s * 0.10f, s * 0.14f, s * 0.90f, s * 0.72f)
                cv.drawRoundRect(r, s * 0.16f, s * 0.16f, p)
                path.reset()
                path.moveTo(s * 0.26f, s * 0.68f); path.lineTo(s * 0.18f, s * 0.90f); path.lineTo(s * 0.46f, s * 0.70f); path.close()
                cv.drawPath(path, p)
                p.color = if (knock != 0) knock else 0xFF181615.toInt()
                p.style = Paint.Style.STROKE
                p.strokeWidth = maxOf(1.6f * d, s * 0.08f)
                cv.drawLine(s * 0.26f, s * 0.36f, s * 0.74f, s * 0.36f, p)
                cv.drawLine(s * 0.26f, s * 0.54f, s * 0.60f, s * 0.54f, p)
            }
            Kind.DUALSENSE -> {
                // Tay cầm DualSense trắng đen sắc nét (dùng trong vòng tròn Đang tìm máy...)
                p.style = Paint.Style.FILL
                p.color = 0xFFF4F5F8.toInt()
                path.reset()
                path.moveTo(s * 0.22f, s * 0.24f)
                path.cubicTo(s * 0.34f, s * 0.20f, s * 0.66f, s * 0.20f, s * 0.78f, s * 0.24f)
                path.cubicTo(s * 0.90f, s * 0.28f, s * 0.96f, s * 0.54f, s * 0.92f, s * 0.76f)
                path.cubicTo(s * 0.89f, s * 0.88f, s * 0.78f, s * 0.86f, s * 0.72f, s * 0.72f)
                path.lineTo(s * 0.64f, s * 0.62f)
                path.lineTo(s * 0.36f, s * 0.62f)
                path.lineTo(s * 0.28f, s * 0.72f)
                path.cubicTo(s * 0.22f, s * 0.86f, s * 0.11f, s * 0.88f, s * 0.08f, s * 0.76f)
                path.cubicTo(s * 0.04f, s * 0.54f, s * 0.10f, s * 0.28f, s * 0.22f, s * 0.24f)
                path.close()
                cv.drawPath(path, p)
                // Phần thân dưới đen giữa hai cần
                p.color = 0xFF1A1B22.toInt()
                path.reset()
                path.moveTo(s * 0.30f, s * 0.52f)
                path.lineTo(s * 0.70f, s * 0.52f)
                path.lineTo(s * 0.66f, s * 0.68f)
                path.lineTo(s * 0.34f, s * 0.68f)
                path.close()
                cv.drawPath(path, p)
                // Touchpad xanh nhẹ ở giữa
                p.color = 0xFFE3ECFA.toInt()
                r.set(s * 0.36f, s * 0.24f, s * 0.64f, s * 0.44f)
                cv.drawRoundRect(r, s * 0.05f, s * 0.05f, p)
                p.color = 0xFF3E8CFF.toInt()
                p.style = Paint.Style.STROKE
                p.strokeWidth = maxOf(1.2f * d, s * 0.025f)
                cv.drawLine(s * 0.37f, s * 0.26f, s * 0.38f, s * 0.42f, p)
                cv.drawLine(s * 0.63f, s * 0.26f, s * 0.62f, s * 0.42f, p)
                // D-pad trái
                p.color = 0xFF2B2D36.toInt()
                p.strokeWidth = maxOf(1.8f * d, s * 0.05f)
                cv.drawLine(s * 0.18f, s * 0.40f, s * 0.30f, s * 0.40f, p)
                cv.drawLine(s * 0.24f, s * 0.34f, s * 0.24f, s * 0.46f, p)
                // 4 nút mặt phải
                p.style = Paint.Style.FILL
                p.color = 0xFF9EA4B2.toInt()
                cv.drawCircle(s * 0.76f, s * 0.33f, s * 0.032f, p)
                cv.drawCircle(s * 0.76f, s * 0.47f, s * 0.032f, p)
                cv.drawCircle(s * 0.69f, s * 0.40f, s * 0.032f, p)
                cv.drawCircle(s * 0.83f, s * 0.40f, s * 0.032f, p)
                // Hai cần analog
                p.color = 0xFF15161B.toInt()
                cv.drawCircle(s * 0.39f, s * 0.58f, s * 0.075f, p)
                cv.drawCircle(s * 0.61f, s * 0.58f, s * 0.075f, p)
                p.style = Paint.Style.STROKE
                p.color = 0xFF454854.toInt()
                p.strokeWidth = maxOf(1.2f * d, s * 0.024f)
                cv.drawCircle(s * 0.39f, s * 0.58f, s * 0.068f, p)
                cv.drawCircle(s * 0.61f, s * 0.58f, s * 0.068f, p)
            }
        }
        cv.restore()
    }
}
