package com.dichgame.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.metallic.chiaki.lib.ControllerState
import kotlin.math.hypot
import kotlin.math.min

/**
 * Tay cầm ảo PlayStation vẽ bằng Canvas theo phong cách obsidian đen mờ + viền sáng vàng hổ phách:
 * L2 L1 R1 R2, cụm Create · Touchpad 9 chấm · Options, D-pad tròn, cụm 4 nút △ ○ ✕ □, nút PS Home phát sáng và 2 cần analog vòng cam.
 * Hỗ trợ đa chạm đầy đủ; mỗi lần trạng thái đổi sẽ gọi [onState].
 */
class PadView(context: Context, private val onState: (ControllerState) -> Unit) : View(context) {
    private val orange = PlayTheme.ORANGE
    private val gold = PlayTheme.GOLD
    private val ice = PlayTheme.ICON
    private val fill = Color.parseColor("#181716")
    private val fillDown = Color.parseColor("#4D2E10")
    private val back = PlayTheme.BG

    private val strokeGold = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#D9F5B562"); strokeWidth = 3f }
    private val strokeGoldGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#48FF9B35"); strokeWidth = 9f }
    private val soft = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#3CFFFFFF"); strokeWidth = 2f }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 9f }
    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val meshP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#26FFFFFF"); strokeWidth = 1.4f }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ice; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val sym = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ice; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val symFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = ice }

    // Shader tạo lại khi đổi kích thước, không cấp phát trong onDraw.
    private val bgGradient = Paint(Paint.ANTI_ALIAS_FLAG)
    private val leftHalo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rightHalo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val psHalo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val psCore = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dpadRimGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val faceRimGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val waveLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val waveFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val waves = ArrayList<Path>()
    private val waveFillPath = Path()
    private val waveAlpha = intArrayOf(215, 130)
    private var ringW = 3f

    private class Box(val key: String, val r: RectF, val goldRim: Boolean = false)
    private class Round(val key: String, var cx: Float, var cy: Float, var rad: Float)

    private val boxes = ArrayList<Box>()
    private val rounds = ArrayList<Round>()
    private val centerPodRect = RectF()
    private val tpPillRect = RectF()
    private var dpadCx = 0f; private var dpadCy = 0f; private var dpadR = 0f
    private var faceCx = 0f; private var faceCy = 0f; private var faceHousingR = 0f
    private var lsCx = 0f; private var lsCy = 0f; private var lsR = 0f
    private var rsCx = 0f; private var rsCy = 0f; private var rsR = 0f
    private var face = 0f

    private val owner = HashMap<Int, String>()
    private val pressed = HashSet<String>()
    private var dpadBits = 0u
    private var lx = 0f; private var ly = 0f; private var rx = 0f; private var ry = 0f
    private var last = ControllerState()

    private fun masks(key: String): UInt = when (key) {
        "L1" -> ControllerState.BUTTON_L1
        "R1" -> ControllerState.BUTTON_R1
        "SHARE" -> ControllerState.BUTTON_SHARE
        "TP" -> ControllerState.BUTTON_TOUCHPAD
        "OPT" -> ControllerState.BUTTON_OPTIONS
        "PS" -> ControllerState.BUTTON_PS
        "TRI" -> ControllerState.BUTTON_PYRAMID
        "SQU" -> ControllerState.BUTTON_BOX
        "CIR" -> ControllerState.BUTTON_MOON
        "CRO" -> ControllerState.BUTTON_CROSS
        else -> 0u
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        boxes.clear(); rounds.clear()
        val portrait = w <= h * 1.25f
        if (!portrait) layoutLandscape(w.toFloat(), h.toFloat()) else layoutPortrait(w.toFloat(), h.toFloat())

        strokeGold.strokeWidth = (min(w, h) / 210f).coerceAtLeast(2.2f)
        strokeGoldGlow.strokeWidth = strokeGold.strokeWidth * 3.4f
        soft.strokeWidth = (strokeGold.strokeWidth * 0.7f).coerceAtLeast(1.6f)
        sym.strokeWidth = strokeGold.strokeWidth * 1.35f
        ringW = strokeGold.strokeWidth
        ring.strokeWidth = ringW
        glow.strokeWidth = ringW * 3.2f
        waveLine.strokeWidth = strokeGold.strokeWidth * 1.15f
        dpadRimGlow.strokeWidth = strokeGold.strokeWidth * 1.15f
        faceRimGlow.strokeWidth = strokeGold.strokeWidth * 0.9f

        if (w > 0 && h > 0) {
            rounds.firstOrNull { it.key == "PS" }?.let { r ->
                psHalo.shader = RadialGradient(
                    r.cx, r.cy, r.rad * 2.5f,
                    intArrayOf(Color.parseColor("#C8FF9B35"), Color.parseColor("#44FF8820"), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP
                )
                psCore.shader = RadialGradient(
                    r.cx, r.cy - r.rad * 0.25f, r.rad * 1.3f,
                    intArrayOf(Color.parseColor("#FFF0C4"), Color.parseColor("#F7BC63"), Color.parseColor("#E88D2A")),
                    floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
                )
            }
            if (portrait) {
                bgGradient.shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(Color.parseColor("#0B0A09"), Color.parseColor("#090808"), Color.parseColor("#18100A")),
                    floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP
                )
                buildWaves(w.toFloat(), h.toFloat())
                fun halo(cx: Float, cy: Float, radius: Float): RadialGradient =
                    RadialGradient(
                        cx, cy, radius * 1.45f,
                        intArrayOf(Color.parseColor("#54FF9632"), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                leftHalo.shader = halo(lsCx, lsCy, lsR)
                rightHalo.shader = halo(rsCx, rsCy, rsR)
                dpadRimGlow.shader = SweepGradient(
                    dpadCx, dpadCy,
                    intArrayOf(
                        Color.parseColor("#2EFFFFFF"), Color.parseColor("#24FFFFFF"),
                        Color.parseColor("#D9FF9E3A"), Color.parseColor("#66FF9E3A"),
                        Color.parseColor("#2EFFFFFF")
                    ),
                    floatArrayOf(0f, 0.25f, 0.52f, 0.72f, 1f)
                )
                faceRimGlow.shader = LinearGradient(
                    faceCx - faceHousingR, faceCy - faceHousingR,
                    faceCx + faceHousingR, faceCy + faceHousingR,
                    intArrayOf(Color.parseColor("#44FFFFFF"), Color.parseColor("#1AFFFFFF"), Color.parseColor("#38F5C784")),
                    null, Shader.TileMode.CLAMP
                )
            }
        }
        if (ow > 0 && oh > 0 && (ow != w || oh != h)) releaseAll()
    }

    /** Dọc: bố cục chuẩn tay cầm obsidian + vàng hổ phách giống ảnh mẫu. */
    private fun layoutPortrait(w: Float, h: Float) {
        val u = w / 100f
        val topY = (h * 0.045f).coerceAtMost(6.5f * u)
        val btnH = (h * 0.115f).coerceIn(10.5f * u, 13.0f * u)

        // Hàng vai + cụm giữa
        boxes.add(Box("L2", RectF(1.8f * u, topY, 15.2f * u, topY + btnH), goldRim = true))
        boxes.add(Box("L1", RectF(16.6f * u, topY, 31.2f * u, topY + btnH), goldRim = false))
        boxes.add(Box("R1", RectF(68.8f * u, topY, 83.4f * u, topY + btnH), goldRim = false))
        boxes.add(Box("R2", RectF(84.8f * u, topY, 98.2f * u, topY + btnH), goldRim = true))

        // Cụm giữa [Create | Touchpad 9 chấm vàng | Options]
        centerPodRect.set(32.8f * u, topY, 67.2f * u, topY + btnH)
        val podCy = centerPodRect.centerY()
        val smallR = (btnH * 0.37f).coerceAtMost(4.4f * u)
        rounds.add(Round("SHARE", 37.8f * u, podCy, smallR))
        rounds.add(Round("TP", 50.0f * u, podCy, smallR * 1.15f))
        rounds.add(Round("OPT", 62.2f * u, podCy, smallR))
        tpPillRect.set(42.8f * u, topY + btnH * 0.12f, 57.2f * u, topY + btnH * 0.88f)

        // Hàng chính: D-pad tròn trái, cụm 4 nút mặt tròn phải, nút PS Home vàng sáng ở giữa-dưới
        val mainCy = (topY + btnH + h * 0.255f).coerceAtMost(h * 0.44f)
        val housingR = min(22.2f * u, h * 0.21f)
        dpadCx = 23.2f * u; dpadCy = mainCy; dpadR = housingR
        faceCx = 76.8f * u; faceCy = mainCy; faceHousingR = housingR
        face = housingR * 0.34f
        val fOff = housingR * 0.60f
        rounds.add(Round("TRI", faceCx, faceCy - fOff, face))
        rounds.add(Round("SQU", faceCx - fOff, faceCy, face))
        rounds.add(Round("CIR", faceCx + fOff, faceCy, face))
        rounds.add(Round("CRO", faceCx, faceCy + fOff, face))

        val psRad = (housingR * 0.34f).coerceAtLeast(6.8f * u)
        rounds.add(Round("PS", 50f * u, mainCy + housingR * 0.72f, psRad))

        // Hai cần analog phía dưới
        val stickR = min(15.5f * u, h * 0.155f)
        val stickCy = (mainCy + housingR + stickR * 1.02f).coerceAtMost(h - stickR * 1.28f)
        lsCx = 23.2f * u; lsCy = stickCy; lsR = stickR
        rsCx = 76.8f * u; rsCy = stickCy; rsR = stickR
    }

    /** Ngang: phủ trong suốt lên màn hình game, hai cụm hai bên gọn gàng. */
    private fun layoutLandscape(w: Float, h: Float) {
        val u = h / 100f
        centerPodRect.setEmpty()
        tpPillRect.setEmpty()
        boxes.add(Box("L2", RectF(3 * u, 16 * u, 20 * u, 26.5f * u), goldRim = true))
        boxes.add(Box("L1", RectF(3 * u, 28.5f * u, 20 * u, 39 * u), goldRim = false))
        boxes.add(Box("R2", RectF(w - 20 * u, 16 * u, w - 3 * u, 26.5f * u), goldRim = true))
        boxes.add(Box("R1", RectF(w - 20 * u, 28.5f * u, w - 3 * u, 39 * u), goldRim = false))
        dpadCx = 16.5f * u; dpadCy = 57 * u; dpadR = 14.5f * u
        faceCx = w - 16.5f * u; faceCy = 57 * u; faceHousingR = 14.5f * u
        face = 5.2f * u
        rounds.add(Round("TRI", faceCx, faceCy - 9.4f * u, face))
        rounds.add(Round("SQU", faceCx - 9.4f * u, faceCy, face))
        rounds.add(Round("CIR", faceCx + 9.4f * u, faceCy, face))
        rounds.add(Round("CRO", faceCx, faceCy + 9.4f * u, face))
        val cx = w / 2f
        rounds.add(Round("SHARE", cx - 9.5f * u, 90 * u, 3.4f * u))
        rounds.add(Round("TP", cx, 90 * u, 3.8f * u))
        rounds.add(Round("OPT", cx + 9.5f * u, 90 * u, 3.4f * u))
        rounds.add(Round("PS", cx, 75 * u, 5.8f * u))
        lsCx = 31 * u; lsCy = 82 * u; lsR = 12.2f * u
        rsCx = w - 31 * u; rsCy = 82 * u; rsR = 12.2f * u
    }

    // ---------------- Vẽ ----------------

    /** Dải lụa ánh vàng hổ phách lướt nhẹ ở mép dưới nền đen (chế độ dọc). */
    private fun buildWaves(w: Float, h: Float) {
        waves.clear()
        waveFillPath.reset()
        val bases = floatArrayOf(0.84f, 0.92f)
        for (i in bases.indices) {
            val y0 = h * bases[i]
            val amp = h * (0.065f - i * 0.02f)
            val p = Path()
            p.moveTo(0f, y0)
            p.cubicTo(w * 0.24f, y0 - amp * 0.9f, w * 0.44f, y0 + amp * 1.4f, w * 0.72f, y0 + amp * 0.2f)
            p.cubicTo(w * 0.86f, y0 - amp * 0.4f, w * 0.94f, y0 - amp * 0.8f, w, y0 - amp * 1.1f)
            waves.add(p)
            if (i == 0) {
                waveFillPath.addPath(p)
                waveFillPath.lineTo(w, h); waveFillPath.lineTo(0f, h); waveFillPath.close()
            }
        }
        waveFill.shader = LinearGradient(
            0f, h * 0.78f, 0f, h,
            intArrayOf(Color.parseColor("#00F5A842"), Color.parseColor("#28E89B35"), Color.parseColor("#44C87422")),
            null, Shader.TileMode.CLAMP
        )
        waveLine.shader = LinearGradient(
            0f, 0f, w, 0f,
            intArrayOf(Color.parseColor("#D8F5C784"), Color.parseColor("#55FF9B35"), Color.parseColor("#E6F7CF8E")),
            null, Shader.TileMode.CLAMP
        )
    }

    private fun isFace(key: String) = key == "TRI" || key == "SQU" || key == "CIR" || key == "CRO"

    override fun onDraw(c: Canvas) {
        val portrait = width <= height * 1.25f
        if (portrait) {
            c.drawColor(back)
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgGradient)
            c.drawPath(waveFillPath, waveFill)
            for (i in waves.indices) {
                waveLine.alpha = waveAlpha[i]
                c.drawPath(waves[i], waveLine)
            }
        }

        // Vẽ nút vai L2 L1 R1 R2
        for (b in boxes) {
            val on = b.key in pressed
            val rr = b.r.height() * 0.34f
            if (b.goldRim || on) {
                c.drawRoundRect(b.r, rr, rr, strokeGoldGlow)
            }
            fillP.color = if (on) fillDown else Color.parseColor("#161514")
            c.drawRoundRect(b.r, rr, rr, fillP)
            c.drawRoundRect(b.r, rr, rr, if (b.goldRim || on) strokeGold else soft)
            text.textSize = b.r.height() * 0.40f
            text.color = if (on) Color.WHITE else ice
            c.drawText(b.key, b.r.centerX(), b.r.centerY() + text.textSize * 0.35f, text)
        }

        // Vỏ kính bao cụm giữa [Create | Touchpad | Options] ở chế độ dọc
        if (!centerPodRect.isEmpty) {
            val podR = centerPodRect.height() / 2f
            fillP.color = Color.parseColor("#11100F")
            c.drawRoundRect(centerPodRect, podR, podR, fillP)
            c.drawRoundRect(centerPodRect, podR, podR, soft)
        }

        // Vỏ tròn của cụm 4 nút mặt bên phải (giống D-pad tròn bên trái)
        if (faceHousingR > 0f) {
            fillP.color = Color.parseColor("#100F0E")
            c.drawCircle(faceCx, faceCy, faceHousingR, fillP)
            c.drawCircle(faceCx, faceCy, faceHousingR, if (portrait) faceRimGlow else soft)
        }

        drawDpad(c, portrait)
        for (r in rounds) drawRound(c, r, portrait)
        drawStick(c, lsCx, lsCy, lsR, lx, ly, "LS" in pressed, portrait)
        drawStick(c, rsCx, rsCy, rsR, rx, ry, "RS" in pressed, portrait)
    }

    private fun drawRound(c: Canvas, r: Round, portrait: Boolean) {
        val on = r.key in pressed
        val ps = r.key == "PS"
        val tp = r.key == "TP"
        val col = when (r.key) {
            "TRI" -> PlayTheme.TRI
            "SQU" -> PlayTheme.SQU
            "CIR" -> PlayTheme.CIR
            "CRO" -> PlayTheme.CRO
            else -> ice
        }

        if (ps) {
            c.drawCircle(r.cx, r.cy, r.rad * 2.35f, psHalo)
            if (on) {
                fillP.color = Color.parseColor("#FFE8B6")
                c.drawCircle(r.cx, r.cy, r.rad, fillP)
            } else {
                c.drawCircle(r.cx, r.cy, r.rad, psCore)
            }
            ring.color = Color.parseColor("#FFECC2")
            c.drawCircle(r.cx, r.cy, r.rad, ring)

            // Biểu tượng ngôi nhà tối sắc nét bên trong nút vàng phát sáng (giống ảnh mẫu)
            val q = r.rad * 0.48f
            val h = Path()
            h.moveTo(r.cx, r.cy - q * 0.92f)
            h.lineTo(r.cx + q * 1.02f, r.cy - q * 0.04f)
            h.lineTo(r.cx + q * 0.72f, r.cy - q * 0.04f)
            h.lineTo(r.cx + q * 0.72f, r.cy + q * 0.88f)
            h.lineTo(r.cx + q * 0.24f, r.cy + q * 0.88f)
            h.lineTo(r.cx + q * 0.24f, r.cy + q * 0.34f)
            h.lineTo(r.cx - q * 0.24f, r.cy + q * 0.34f)
            h.lineTo(r.cx - q * 0.24f, r.cy + q * 0.88f)
            h.lineTo(r.cx - q * 0.72f, r.cy + q * 0.88f)
            h.lineTo(r.cx - q * 0.72f, r.cy - q * 0.04f)
            h.lineTo(r.cx - q * 1.02f, r.cy - q * 0.04f)
            h.close()
            symFill.color = Color.parseColor("#1D1308")
            c.drawPath(h, symFill)
            return
        }

        if (tp && !tpPillRect.isEmpty) {
            val pr = tpPillRect.height() / 2f
            c.drawRoundRect(tpPillRect, pr, pr, strokeGoldGlow)
            fillP.color = if (on) fillDown else Color.parseColor("#1D1710")
            c.drawRoundRect(tpPillRect, pr, pr, fillP)
            c.drawRoundRect(tpPillRect, pr, pr, strokeGold)
            symFill.color = ice
            val step = tpPillRect.height() * 0.19f
            val dotR = (step * 0.27f).coerceAtLeast(2.2f)
            for (i in -1..1) for (j in -1..1) {
                c.drawCircle(tpPillRect.centerX() + i * step, tpPillRect.centerY() + j * step, dotR, symFill)
            }
            return
        }

        fillP.color = if (on) fillDown else fill
        c.drawCircle(r.cx, r.cy, r.rad, fillP)
        if (isFace(r.key)) {
            glow.color = Color.argb(if (on) 120 else 38, Color.red(col), Color.green(col), Color.blue(col))
            c.drawCircle(r.cx, r.cy, r.rad, glow)
            ring.color = if (on) col else Color.parseColor("#44FFFFFF")
            c.drawCircle(r.cx, r.cy, r.rad, ring)
        } else {
            c.drawCircle(r.cx, r.cy, r.rad, if (on) strokeGold else soft)
        }

        val s = r.rad * 0.42f
        sym.color = col
        when (r.key) {
            "TRI" -> {
                val p = Path()
                p.moveTo(r.cx, r.cy - s * 1.08f)
                p.lineTo(r.cx + s * 1.02f, r.cy + s * 0.80f)
                p.lineTo(r.cx - s * 1.02f, r.cy + s * 0.80f)
                p.close()
                c.drawPath(p, sym)
            }
            "SQU" -> c.drawRect(r.cx - s * 0.92f, r.cy - s * 0.92f, r.cx + s * 0.92f, r.cy + s * 0.92f, sym)
            "CIR" -> c.drawCircle(r.cx, r.cy, s * 1.04f, sym)
            "CRO" -> {
                c.drawLine(r.cx - s * 0.92f, r.cy - s * 0.92f, r.cx + s * 0.92f, r.cy + s * 0.92f, sym)
                c.drawLine(r.cx + s * 0.92f, r.cy - s * 0.92f, r.cx - s * 0.92f, r.cy + s * 0.92f, sym)
            }
            "SHARE" -> {
                val k = s * 0.92f
                c.drawRoundRect(RectF(r.cx - k, r.cy - k * 0.45f, r.cx + k * 0.45f, r.cy + k), k * 0.25f, k * 0.25f, sym)
                c.drawRoundRect(RectF(r.cx - k * 0.45f, r.cy - k, r.cx + k, r.cy + k * 0.45f), k * 0.25f, k * 0.25f, sym)
            }
            "TP" -> {
                symFill.color = ice
                val step = s * 0.72f
                val dotR = (s * 0.18f).coerceAtLeast(2f)
                for (i in -1..1) for (j in -1..1) c.drawCircle(r.cx + i * step, r.cy + j * step, dotR, symFill)
            }
            "OPT" -> {
                for (j in -1..1) c.drawLine(r.cx - s, r.cy + j * s * 0.68f, r.cx + s, r.cy + j * s * 0.68f, sym)
            }
        }
        sym.color = ice
    }

    private fun drawDpad(c: Canvas, portrait: Boolean) {
        fillP.color = Color.parseColor("#100F0E")
        c.drawCircle(dpadCx, dpadCy, dpadR, fillP)
        c.drawCircle(dpadCx, dpadCy, dpadR, if (portrait) dpadRimGlow else soft)

        val a = dpadR * 0.58f
        val half = dpadR * 0.30f
        val items = listOf(
            Triple(ControllerState.BUTTON_DPAD_UP, 0f, -a),
            Triple(ControllerState.BUTTON_DPAD_DOWN, 0f, a),
            Triple(ControllerState.BUTTON_DPAD_LEFT, -a, 0f),
            Triple(ControllerState.BUTTON_DPAD_RIGHT, a, 0f),
        )
        for ((m, dx, dy) in items) {
            val on = (dpadBits and m) != 0u
            fillP.color = if (on) fillDown else fill
            val rect = RectF(dpadCx + dx - half, dpadCy + dy - half, dpadCx + dx + half, dpadCy + dy + half)
            val rad = half * 0.42f
            c.drawRoundRect(rect, rad, rad, fillP)
            c.drawRoundRect(rect, rad, rad, if (on) strokeGold else soft)
            val s = half * 0.42f
            val x = rect.centerX(); val y = rect.centerY()
            val p = Path()
            when (m) {
                ControllerState.BUTTON_DPAD_UP -> { p.moveTo(x - s, y + s * 0.45f); p.lineTo(x, y - s * 0.50f); p.lineTo(x + s, y + s * 0.45f) }
                ControllerState.BUTTON_DPAD_DOWN -> { p.moveTo(x - s, y - s * 0.45f); p.lineTo(x, y + s * 0.50f); p.lineTo(x + s, y - s * 0.45f) }
                ControllerState.BUTTON_DPAD_LEFT -> { p.moveTo(x + s * 0.45f, y - s); p.lineTo(x - s * 0.50f, y); p.lineTo(x + s * 0.45f, y + s) }
                else -> { p.moveTo(x - s * 0.45f, y - s); p.lineTo(x + s * 0.50f, y); p.lineTo(x - s * 0.45f, y + s) }
            }
            sym.color = if (on) gold else ice
            c.drawPath(p, sym)
        }
        sym.color = ice
    }

    private fun drawStick(c: Canvas, cx: Float, cy: Float, r: Float, nx: Float, ny: Float, on: Boolean, portrait: Boolean) {
        if (portrait) {
            c.drawCircle(cx, cy, r * 1.45f, if (cx < width / 2f) leftHalo else rightHalo)
        }
        // Hốc lõm tối bên ngoài
        fillP.color = Color.parseColor("#0E0D0C")
        c.drawCircle(cx, cy, r, fillP)
        ring.color = Color.parseColor("#30FFFFFF")
        c.drawCircle(cx, cy, r, ring)

        val kx = cx + nx * r * 0.62f
        val ky = cy + ny * r * 0.62f
        val kr = r * 0.62f

        // Vòng phát sáng cam-vàng rực rỡ quanh đầu cần (giống ảnh mẫu)
        glow.color = Color.parseColor("#6BFF9226")
        glow.strokeWidth = ringW * 3.8f
        c.drawCircle(kx, ky, kr, glow)
        glow.strokeWidth = ringW * 3.2f

        fillP.color = if (on) Color.parseColor("#2B1C0E") else Color.parseColor("#181716")
        c.drawCircle(kx, ky, kr, fillP)

        // Vân nhám chéo tinh tế trên mặt cần analog
        c.save()
        val clip = Path().apply { addCircle(kx, ky, kr * 0.84f, Path.Direction.CW) }
        c.clipPath(clip)
        val step = (kr * 0.24f).coerceAtLeast(5f)
        var d = -kr * 1.8f
        while (d <= kr * 1.8f) {
            c.drawLine(kx + d - kr, ky - kr, kx + d + kr, ky + kr, meshP)
            c.drawLine(kx + d + kr, ky - kr, kx + d - kr, ky + kr, meshP)
            d += step
        }
        c.restore()

        // Vòng sáng cam đậm sắc nét ở vành ngoài núm cần
        ring.strokeWidth = ringW * 2.5f
        ring.color = if (on) Color.parseColor("#FFE0A3") else orange
        c.drawCircle(kx, ky, kr, ring)
        ring.strokeWidth = ringW * 0.9f
        ring.color = Color.parseColor("#FFEBC0")
        c.drawCircle(kx, ky, kr, ring)
        ring.strokeWidth = ringW
    }

    // ---------------- Cảm ứng ----------------

    private fun hit(x: Float, y: Float): String? {
        for (b in boxes) if (b.r.contains(x, y)) return b.key
        if (!tpPillRect.isEmpty && tpPillRect.contains(x, y)) return "TP"
        for (r in rounds) if (hypot(x - r.cx, y - r.cy) <= r.rad * 1.2f) return r.key
        if (hypot(x - dpadCx, y - dpadCy) <= dpadR * 1.1f) return "DPAD"
        if (hypot(x - lsCx, y - lsCy) <= lsR * 1.25f) return "LS"
        if (hypot(x - rsCx, y - rsCy) <= rsR * 1.25f) return "RS"
        return null
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val act = e.actionMasked
        when (act) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val k = hit(e.getX(i), e.getY(i))
                if (k != null) {
                    owner[e.getPointerId(i)] = k
                    if (pressed.add(k)) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_OUTSIDE -> {
                if (act == MotionEvent.ACTION_CANCEL || act == MotionEvent.ACTION_OUTSIDE) owner.clear()
                else owner.remove(e.getPointerId(e.actionIndex))
            }
        }
        val held = HashSet<String>(owner.values)
        pressed.clear()
        pressed.addAll(held)
        dpadBits = 0u; lx = 0f; ly = 0f; rx = 0f; ry = 0f
        for (i in 0 until e.pointerCount) {
            if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL || act == MotionEvent.ACTION_OUTSIDE) break
            if (act == MotionEvent.ACTION_POINTER_UP && i == e.actionIndex) continue
            when (owner[e.getPointerId(i)]) {
                "DPAD" -> dpadBits = dpadBits or dpadFrom(e.getX(i) - dpadCx, e.getY(i) - dpadCy)
                "LS" -> { val v = axis(e.getX(i) - lsCx, e.getY(i) - lsCy, lsR); lx = v.first; ly = v.second }
                "RS" -> { val v = axis(e.getX(i) - rsCx, e.getY(i) - rsCy, rsR); rx = v.first; ry = v.second }
            }
        }
        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL || act == MotionEvent.ACTION_OUTSIDE) {
            pressed.clear(); dpadBits = 0u
        }
        publish()
        invalidate()
        return true
    }

    private fun axis(dx: Float, dy: Float, r: Float): Pair<Float, Float> {
        if (!r.isFinite() || r <= 0f || !dx.isFinite() || !dy.isFinite()) return 0f to 0f
        return AnalogAxis.normalizePair(dx / r, dy / r, 0.12f, 0.12f)
    }

    private fun dpadFrom(dx: Float, dy: Float): UInt =
        VirtualDpad.direction(dx, dy, dpadR * 0.22f)

    private fun publish() {
        val st = ControllerState()
        var b = dpadBits
        for (k in pressed) b = b or masks(k)
        st.buttons = b
        st.l2State = if ("L2" in pressed) UByte.MAX_VALUE else 0u.toUByte()
        st.r2State = if ("R2" in pressed) UByte.MAX_VALUE else 0u.toUByte()
        st.leftX = (lx * Short.MAX_VALUE).toInt().toShort()
        st.leftY = (ly * Short.MAX_VALUE).toInt().toShort()
        st.rightX = (rx * Short.MAX_VALUE).toInt().toShort()
        st.rightY = (ry * Short.MAX_VALUE).toInt().toShort()
        if (st != last) { last = st; onState(st) }
    }

    override fun onDetachedFromWindow() {
        releaseAll()
        super.onDetachedFromWindow()
    }

    /** Thả hết mọi nút (khi ẩn tay cầm, đổi kích thước, tháo view hoặc mất kết nối). */
    fun releaseAll() {
        owner.clear(); pressed.clear(); dpadBits = 0u; lx = 0f; ly = 0f; rx = 0f; ry = 0f
        publish(); invalidate()
    }
}
