package com.dichgame.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.widget.LinearLayout

/**
 * Bốn mục cài đặt gom trong một thẻ: Cách dịch, Giọng đọc, Phụ đề, Hồ sơ game.
 * Thiết kế đồng bộ với màn hình Cài đặt: ô biểu tượng màu bo góc, nhãn trái, giá trị hiện tại bên phải và mũi tên ›.
 */
object Hub {
    fun engineLabel(p: Prefs): String = when {
        p.narrate -> "Thuyết minh"
        p.aiAuto -> "AI Tự động"
        p.engine == Prefs.ENGINE_CLOUD -> if (p.cloudUrl.isBlank() || p.cloudUrl.contains("openai.com", ignoreCase = true)) "OpenAI" else "CloudAPI"
        p.engine == Prefs.ENGINE_GEMINI -> "Google Gemini"
        else -> "Dịch trên máy"
    }

    fun voiceLabel(a: Activity, p: Prefs): String = when {
        !p.speak && !p.narrate -> "Tắt tiếng"
        p.voiceEngine == "offline" -> if (Voices.installed(a, p.offlineVoice)) "Giọng offline" else "Chưa tải giọng"
        p.voiceEngine == "ai" -> "Giọng AI"
        else -> "Giọng cơ bản"
    }

    fun subsLabel(p: Prefs): String = ""

    fun profileLabel(p: Prefs): String {
        val g = PackStore.gameName(p)
        return if (g.isEmpty()) p.profile else g
    }

    private fun open(a: Activity, page: String) {
        a.startActivity(Intent(a, SettingsActivity::class.java).putExtra("page", page))
    }

    fun card(a: Activity, p: Prefs): LinearLayout {
        val c = Ui.card(a, 0)
        c.addView(Ui.settingRow(
            a,
            Ui.iconTile(a, ToolIcon.Kind.BUBBLE_A, Color.parseColor("#F5AE65"), Color.parseColor("#E89242")),
            "Cách dịch",
            engineLabel(p),
        ) {
            a.startActivity(Intent(a, TranslateActivity::class.java))
        })
        c.divide(62)
        c.addView(Ui.settingRow(
            a,
            Ui.iconTile(a, ToolIcon.Kind.WAVE, Color.parseColor("#F05D5E"), Color.parseColor("#D94246")),
            "Giọng đọc",
            voiceLabel(a, p),
        ) { open(a, "voice") })
        c.divide(62)
        c.addView(Ui.settingRow(
            a,
            Ui.iconTile(a, ToolIcon.Kind.SUB_FRAME, Color.parseColor("#2B90FF"), Color.parseColor("#0B6CE3")),
            "Phụ đề",
            subsLabel(p),
        ) { open(a, "subs") })
        c.divide(62)
        c.addView(Ui.settingRow(
            a,
            Ui.iconTile(a, ToolIcon.Kind.GAMEPAD, Color.parseColor("#7CE08A"), Color.parseColor("#4EC263")),
            "Hồ sơ game",
            profileLabel(p),
        ) { open(a, "profile") })
        return c
    }
}
