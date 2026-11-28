package com.dichgame.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Trang "Cách dịch": chuyển nhanh Dịch/Thuyết minh, chọn bộ dịch (AI Tự động / Google Gemini / OpenAI / Dịch trên máy —
 * KHÔNG dùng Apple Intelligence), quản lý nhiều khóa Gemini & OpenAI tự xoay vòng, chọn model và số câu ngữ cảnh.
 */
class TranslateActivity : Activity() {
    private lateinit var p: Prefs
    private var testStatusText = ""
    private var testStatusColor = Ui.SUB

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = Prefs(this)
        render()
    }

    private fun render() {
        val a = this
        screen("Cách dịch") {
            // Thẻ chuyển nhanh giữa chế độ Dịch và Thuyết minh (giống ảnh mẫu)
            group(null, 0, 6) {
                addView(Ui.actionTextRow(
                    a,
                    if (p.narrate) "Chuyển sang dịch" else "Chuyển sang Thuyết minh",
                    Ui.GOLD,
                    padH = 16,
                    padV = 15
                ) {
                    p.narrate = !p.narrate
                    testStatusText = ""
                    render()
                })
            }
            caption(
                if (p.narrate) "Đang ở chế độ Thuyết minh: chỉ đọc to chữ tiếng Việt trên màn hình, không dịch."
                else "Đang ở chế độ Dịch: đọc phụ đề trên màn hình và dịch sang tiếng Việt."
            )

            // Bộ dịch (KHÔNG có Apple Intelligence)
            group("Bộ dịch", 0, 18) {
                addView(engineOption(
                    tile = Ui.iconTile(a, ToolIcon.Kind.CROWN, Color.parseColor("#F5C784"), Color.parseColor("#E3A752"), 34),
                    title = "AI Tự động",
                    sub = "AI thông minh, có Việt hóa, kết hợp Gemini.",
                    selected = !p.narrate && p.aiAuto,
                ) {
                    p.narrate = false
                    p.aiAuto = true
                    testStatusText = ""
                    render()
                })
                divide(64)
                addView(engineOption(
                    tile = Ui.iconTile(a, ToolIcon.Kind.SPARKLE, Color.parseColor("#F57A8E"), Color.parseColor("#E85472"), 34),
                    title = "Google Gemini",
                    sub = "AI của Google, miễn phí, cần khóa",
                    selected = !p.narrate && !p.aiAuto && p.engine == Prefs.ENGINE_GEMINI,
                ) {
                    p.narrate = false
                    p.aiAuto = false
                    p.engine = Prefs.ENGINE_GEMINI
                    testStatusText = ""
                    render()
                })
                divide(64)
                addView(engineOption(
                    tile = Ui.iconTile(a, ToolIcon.Kind.ROSETTE, Color.parseColor("#7BE089"), Color.parseColor("#4EC263"), 34),
                    title = "OpenAI",
                    sub = "AI của ChatGPT, cần khóa, trả phí theo lượt",
                    selected = !p.narrate && !p.aiAuto && p.engine == Prefs.ENGINE_CLOUD,
                ) {
                    p.narrate = false
                    p.aiAuto = false
                    p.engine = Prefs.ENGINE_CLOUD
                    testStatusText = ""
                    render()
                })
                divide(64)
                addView(engineOption(
                    tile = Ui.iconTile(a, ToolIcon.Kind.CHIP, Color.parseColor("#F5D896"), Color.parseColor("#E0B663"), 34),
                    title = "Dịch trên máy",
                    sub = "Dịch kém: hay sai nghĩa, sai xưng hô, không theo game. Miễn phí, không cần mạng.",
                    selected = !p.narrate && !p.aiAuto && p.engine == Prefs.ENGINE_LOCAL,
                ) {
                    p.narrate = false
                    p.aiAuto = false
                    p.engine = Prefs.ENGINE_LOCAL
                    testStatusText = ""
                    render()
                })
            }

            // Phần khóa API theo bộ dịch đang chọn
            if (!p.narrate) {
                when {
                    p.aiAuto || p.engine == Prefs.ENGINE_GEMINI -> {
                        geminiKeysSection(this)
                        ctxStepperSection(this)
                    }
                    p.engine == Prefs.ENGINE_CLOUD -> {
                        openAiKeysSection(this)
                        ctxStepperSection(this)
                    }
                    else -> {
                        caption(
                            "Đang dùng dịch trên máy: chạy hoàn toàn offline sau khi tải gói ngôn ngữ bên dưới.",
                            top = 12
                        )
                    }
                }

                // Ngôn ngữ & tùy chọn bổ sung
                group("Ngôn ngữ trong game", 0, 18) {
                    val src = Prefs.LANGS.filter { it.first != "vi" }
                    addView(Ui.pickerRow(
                        a,
                        "Ngôn ngữ chữ trong game",
                        { Prefs.langLabel(p.lang) },
                        { src.map { Prefs.langLabel(it.first) } },
                        padH = 16,
                        padV = 14
                    ) { idx ->
                        p.lang = src[idx].first
                        render()
                    })
                    if (p.lang != "vi") {
                        divide(16)
                        addView(packRow())
                    }
                }

                if (p.aiAuto) {
                    group("Tùy chọn AI Tự động", 0, 18) {
                        addView(paddedSwitch("Ghi nhớ bản dịch AI", "Lưu câu đã dịch riêng cho từng game để tránh dịch lại", p.learnTranslations) {
                            p.learnTranslations = it
                        })
                        divide(16)
                        addView(paddedSwitch("Giọng riêng từng nhân vật", "Tự lưu giọng theo nhân vật khi dùng giọng AI", p.characterVoices) {
                            p.characterVoices = it
                        })
                        divide(16)
                        addView(paddedSwitch("Dùng OpenAI/CloudAPI dự phòng", "Tự chuyển sang khóa OpenAI nếu mọi khóa Gemini hết lượt", p.autoCloudFallback) {
                            p.autoCloudFallback = it
                            render()
                        })
                    }
                    if (p.autoCloudFallback) openAiKeysSection(this, title = "Khóa OpenAI dự phòng", forceCloud = true)
                }
            }
        }
    }

    private fun paddedSwitch(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val v = Ui.switchRow(this, title, sub, checked, onChange)
        v.setPadding(Ui.dp(this, 16), Ui.dp(this, 13), Ui.dp(this, 16), Ui.dp(this, 13))
        return v
    }

    private fun engineOption(tile: View, title: String, sub: String, selected: Boolean, onClick: () -> Unit): View {
        val row = Ui.hbox(this)
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14))
        row.addView(tile, Ui.lp(Ui.dp(this, 34), Ui.dp(this, 34)).apply { rightMargin = Ui.dp(this@TranslateActivity, 14) })
        val col = Ui.vbox(this)
        col.addView(Ui.tv(this, title, 16.5f, Ui.TEXT, false))
        col.addView(Ui.tv(this, sub, 13f, Ui.SUB).apply {
            setPadding(0, Ui.dp(this@TranslateActivity, 3), 0, 0)
            setLineSpacing(Ui.dp(this@TranslateActivity, 2).toFloat(), 1f)
        })
        row.addView(col, Ui.lp(0, WRAP_CONTENT, 1f))
        row.addView(
            Ui.tv(this, if (selected) "✓" else "", 20f, Ui.GOLD, true).apply { gravity = Gravity.CENTER },
            Ui.lp(Ui.dp(this, 26), WRAP_CONTENT).apply { leftMargin = Ui.dp(this@TranslateActivity, 8) }
        )
        row.isClickable = true
        row.isFocusable = true
        Ui.ripple(row, 16)
        row.setOnClickListener { onClick() }
        return row
    }

    private fun geminiKeysSection(root: LinearLayout) {
        val a = this
        // Tiêu đề mục
        root.addView(
            Ui.tv(a, "Khóa Gemini", 14f, Ui.SUB, true).apply { setPadding(Ui.dp(a, 12), 0, 0, 0) },
            Ui.lpm(a, 18, 8)
        )
        // Thẻ "Xem video hướng dẫn lấy khóa" (giống ảnh mẫu)
        val guideCard = Ui.card(a, 0)
        val guideRow = Ui.hbox(a).apply {
            setPadding(Ui.dp(a, 16), Ui.dp(a, 14), Ui.dp(a, 16), Ui.dp(a, 14))
            val playBox = android.widget.FrameLayout(a).apply {
                background = Ui.bg(a, Ui.GOLD, 6)
                val sz = Ui.dp(a, 13)
                addView(ToolIcon(a, ToolIcon.Kind.PLAY, Color.parseColor("#21180A")),
                    android.widget.FrameLayout.LayoutParams(sz, sz, Gravity.CENTER))
            }
            addView(playBox, Ui.lp(Ui.dp(a, 28), Ui.dp(a, 20)).apply { rightMargin = Ui.dp(a, 14) })
            addView(Ui.tv(a, "Xem video hướng dẫn lấy khóa", 16f, Ui.GOLD, false), Ui.lp(0, WRAP_CONTENT, 1f))
            isClickable = true
            isFocusable = true
            Ui.ripple(this, 18)
            setOnClickListener { showGeminiGuideDialog() }
        }
        guideCard.addView(guideRow)
        root.addView(guideCard, Ui.lpm(a, 0, 12))

        // Thẻ danh sách khóa Gemini + Thêm khóa + Model
        val keys = p.geminiStoredKeys()
        root.group(null, 0, 0) {
            keys.forEachIndexed { idx, key ->
                val enabled = p.isGeminiKeyEnabled(key)
                val st = KeyRing.status(key, p.geminiModel)
                addView(keyListRow(idx + 1, enabled, st) {
                    showKeyActionsDialog(
                        index = idx,
                        key = key,
                        isGemini = true,
                        enabled = enabled,
                        status = st,
                        allKeys = keys
                    )
                })
                divide(16)
            }
            addView(Ui.plusRow(a, "Thêm khóa") { showAddKeysDialog(isGemini = true) })
            divide(16)
            addView(Ui.pickerRow(
                a,
                "Model",
                { p.geminiModel },
                { Prefs.GEMINI_MODELS + "Nhập model khác…" },
                padH = 16,
                padV = 14
            ) { idx ->
                if (idx < Prefs.GEMINI_MODELS.size) {
                    p.geminiModel = Prefs.GEMINI_MODELS[idx]
                    render()
                } else {
                    showCustomModelDialog(isGemini = true)
                }
            })
            divide(16)
            addView(Ui.actionTextRow(a, "Kiểm tra kết nối", Ui.GOLD, padH = 16, padV = 13) {
                runConnectionTest(forceCloud = false)
            })
            if (testStatusText.isNotEmpty()) {
                addView(Ui.tv(a, testStatusText, 13f, testStatusColor).apply {
                    setPadding(Ui.dp(a, 16), 0, Ui.dp(a, 16), Ui.dp(a, 14))
                })
            }
        }
        root.caption("App tự chia câu cho các khóa và đổi sang khóa còn lượt. Chạm vào khóa để sửa, bật/tắt hoặc xóa.")
    }

    private fun openAiKeysSection(root: LinearLayout, title: String = "Khóa OpenAI", forceCloud: Boolean = false) {
        val a = this
        val keys = p.cloudStoredKeys()
        val scope = Ai.cloudScope(p)
        root.group(title, 0, 18) {
            keys.forEachIndexed { idx, key ->
                val enabled = p.isCloudKeyEnabled(key)
                val st = KeyRing.status(key, scope)
                addView(keyListRow(idx + 1, enabled, st) {
                    showKeyActionsDialog(
                        index = idx,
                        key = key,
                        isGemini = false,
                        enabled = enabled,
                        status = st,
                        allKeys = keys
                    )
                })
                divide(16)
            }
            addView(Ui.plusRow(a, "Thêm khóa") { showAddKeysDialog(isGemini = false) })
            divide(16)
            addView(Ui.pickerRow(
                a,
                "Model",
                { p.cloudModel },
                { Prefs.OPENAI_MODELS + "Nhập model khác…" },
                padH = 16,
                padV = 14
            ) { idx ->
                if (idx < Prefs.OPENAI_MODELS.size) {
                    p.cloudModel = Prefs.OPENAI_MODELS[idx]
                    render()
                } else {
                    showCustomModelDialog(isGemini = false)
                }
            })
            divide(16)
            val hostLabel = if (p.cloudUrl.isBlank() || p.cloudUrl == Prefs.DEFAULT_OPENAI_URL) "OpenAI mặc định"
            else p.cloudUrl.removePrefix("https://")
            addView(Ui.settingRow(a, null, "Máy chủ API", hostLabel) { showCustomUrlDialog() })
            divide(16)
            addView(Ui.actionTextRow(a, "Kiểm tra kết nối", Ui.GOLD, padH = 16, padV = 13) {
                runConnectionTest(forceCloud = forceCloud || p.engine == Prefs.ENGINE_CLOUD)
            })
            if (testStatusText.isNotEmpty()) {
                addView(Ui.tv(a, testStatusText, 13f, testStatusColor).apply {
                    setPadding(Ui.dp(a, 16), 0, Ui.dp(a, 16), Ui.dp(a, 14))
                })
            }
        }
        root.caption("OpenAI tính tiền theo số câu: cần nạp tiền trước. Chạm vào khóa để sửa, bật/tắt hoặc xóa.")
    }

    private fun ctxStepperSection(root: LinearLayout) {
        val a = this
        root.group(null, 0, 18) {
            addView(Ui.stepperRow(a, "Câu trước gửi kèm", p.ctxCount, 0, 10) { p.ctxCount = it })
        }
        root.caption("Số câu trước AI xem để hiểu mạch truyện và giữ cách xưng hô.")
    }

    private fun keyListRow(number: Int, enabled: Boolean, st: KeyRing.Status, onClick: () -> Unit): View {
        val row = Ui.hbox(this)
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12))
        val (dotColor, statusLabel) = when {
            !enabled -> Color.parseColor("#787570") to "Đã tắt"
            st.state == KeyRing.State.BAD -> Ui.DANGER to "Lỗi khóa"
            st.state == KeyRing.State.QUOTA -> Ui.WARN to ((if (st.daily) "Hết lượt ngày · " else "Đang nghỉ · ") + AiRetry.humanWait(st.leftMs))
            st.active -> Ui.OK to "Đang dùng"
            else -> Ui.OK to "Sẵn sàng"
        }
        val dot = View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(dotColor) }
        }
        row.addView(dot, Ui.lp(Ui.dp(this, 8), Ui.dp(this, 8)).apply { rightMargin = Ui.dp(this@TranslateActivity, 14) })
        val col = Ui.vbox(this)
        col.addView(Ui.tv(this, "Khóa $number", 16f, Ui.TEXT, false))
        col.addView(Ui.tv(this, statusLabel, 13.5f, Ui.SUB).apply { setPadding(0, Ui.dp(this@TranslateActivity, 2), 0, 0) })
        row.addView(col, Ui.lp(0, WRAP_CONTENT, 1f))
        row.isClickable = true
        row.isFocusable = true
        Ui.ripple(row, 14)
        row.setOnClickListener { onClick() }
        return row
    }

    private fun mask(k: String): String = if (k.length <= 10) "••••••" else k.take(4) + "…" + k.takeLast(4)

    private fun showAddKeysDialog(isGemini: Boolean) {
        val et = Ui.field(this, if (isGemini) "Dán 1 hoặc nhiều khóa Gemini (mỗi dòng 1 khóa)" else "Dán 1 hoặc nhiều khóa OpenAI (sk-...)", "")
        et.isSingleLine = false
        et.minLines = 3
        et.gravity = Gravity.TOP
        et.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        val box = Ui.vbox(this)
        val pad = Ui.dp(this, 20)
        box.setPadding(pad, pad / 2, pad, 0)
        box.addView(Ui.tv(
            this,
            if (isGemini) "Có thể dán nhiều khóa cùng lúc (mỗi dòng 1 khóa). Tạo khóa ở các dự án Google khác nhau để cộng dồn hạn mức."
            else "Có thể dán nhiều khóa OpenAI hoặc CloudAPI (mỗi dòng 1 khóa). App tự xoay vòng khi gặp giới hạn.",
            12.5f, Ui.SUB
        ))
        box.addView(et, Ui.lpm(this, 10, 0))
        AlertDialog.Builder(this, R.style.DgDialog)
            .setTitle(if (isGemini) "Thêm khóa Gemini" else "Thêm khóa OpenAI")
            .setView(box)
            .setPositiveButton("Thêm") { _, _ ->
                val added = KeyRing.normalizeKeys(et.text.toString().split('\n', '\r', ',', ';'))
                if (added.isEmpty()) {
                    Toast.makeText(this, "Hãy dán ít nhất một khóa hợp lệ.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val ok = if (isGemini) p.setGeminiKeys(p.geminiStoredKeys() + added)
                else p.setCloudKeys(p.cloudStoredKeys() + added)
                if (ok) render() else Toast.makeText(this, "Không lưu được khóa mã hóa.", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showKeyActionsDialog(
        index: Int,
        key: String,
        isGemini: Boolean,
        enabled: Boolean,
        status: KeyRing.Status,
        allKeys: List<String>,
    ) {
        val items = arrayOf(
            "Sửa khóa (${mask(key)})",
            if (enabled) "Tạm tắt khóa này" else "Bật lại khóa này",
            "Đặt lại trạng thái khóa",
            "Xóa khóa này",
        )
        AlertDialog.Builder(this, R.style.DgDialog)
            .setTitle("Khóa ${index + 1}")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showEditKeyDialog(index, key, isGemini, allKeys)
                    1 -> {
                        val ok = if (isGemini) p.setGeminiKeyEnabled(key, !enabled) else p.setCloudKeyEnabled(key, !enabled)
                        if (ok) render() else Toast.makeText(this, "Không lưu được trạng thái khóa.", Toast.LENGTH_SHORT).show()
                    }
                    2 -> {
                        KeyRing.forget(key)
                        Toast.makeText(this, "Đã đặt lại trạng thái Khóa ${index + 1}.", Toast.LENGTH_SHORT).show()
                        render()
                    }
                    3 -> {
                        val next = allKeys.filterIndexed { j, _ -> j != index }
                        val ok = if (isGemini) p.setGeminiKeys(next) else p.setCloudKeys(next)
                        if (ok) render() else Toast.makeText(this, "Không xóa được khóa.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    private fun showEditKeyDialog(index: Int, oldKey: String, isGemini: Boolean, allKeys: List<String>) {
        val et = Ui.field(this, if (isGemini) "Khóa Gemini" else "Khóa OpenAI", oldKey, true)
        val box = Ui.vbox(this).apply { setPadding(Ui.dp(this@TranslateActivity, 20), Ui.dp(this@TranslateActivity, 10), Ui.dp(this@TranslateActivity, 20), 0) }
        box.addView(et)
        AlertDialog.Builder(this, R.style.DgDialog)
            .setTitle("Sửa Khóa ${index + 1}")
            .setView(box)
            .setPositiveButton("Lưu") { _, _ ->
                val updated = KeyRing.normalizeKey(et.text.toString())
                if (updated.isBlank()) {
                    Toast.makeText(this, "Khóa không được để trống.", Toast.LENGTH_SHORT).show()
                } else if (updated != oldKey) {
                    val next = allKeys.toMutableList().also { it[index] = updated }
                    val ok = if (isGemini) p.setGeminiKeys(next) else p.setCloudKeys(next)
                    if (ok) {
                        KeyRing.forget(oldKey)
                        render()
                    } else Toast.makeText(this, "Không lưu được khóa mã hóa.", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showCustomModelDialog(isGemini: Boolean) {
        val et = Ui.field(this, if (isGemini) "vd: gemini-2.5-flash" else "vd: gpt-4o-mini", if (isGemini) p.geminiModel else p.cloudModel)
        val box = Ui.vbox(this).apply { setPadding(Ui.dp(this@TranslateActivity, 20), Ui.dp(this@TranslateActivity, 10), Ui.dp(this@TranslateActivity, 20), 0) }
        box.addView(et)
        AlertDialog.Builder(this, R.style.DgDialog)
            .setTitle("Nhập tên Model")
            .setView(box)
            .setPositiveButton("Lưu") { _, _ ->
                val v = et.text.toString().trim()
                if (v.isNotEmpty()) {
                    if (isGemini) p.geminiModel = v else p.cloudModel = v
                    render()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showCustomUrlDialog() {
        val et = Ui.field(this, Prefs.DEFAULT_OPENAI_URL, p.cloudUrl.ifBlank { Prefs.DEFAULT_OPENAI_URL })
        val box = Ui.vbox(this).apply { setPadding(Ui.dp(this@TranslateActivity, 20), Ui.dp(this@TranslateActivity, 10), Ui.dp(this@TranslateActivity, 20), 0) }
        box.addView(Ui.tv(this, "Để trống hoặc giữ mặc định để dùng OpenAI chính thức. Có thể đổi sang Groq, OpenRouter hoặc máy chủ chuẩn OpenAI (HTTPS).", 12.5f, Ui.SUB))
        box.addView(et, Ui.lpm(this, 8, 0))
        AlertDialog.Builder(this, R.style.DgDialog)
            .setTitle("Máy chủ API")
            .setView(box)
            .setPositiveButton("Lưu") { _, _ ->
                val raw = et.text.toString().trim()
                p.cloudUrl = if (raw == Prefs.DEFAULT_OPENAI_URL) "" else raw
                render()
            }
            .setNeutralButton("Mặc định OpenAI") { _, _ -> p.cloudUrl = ""; render() }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showGeminiGuideDialog() {
        AlertDialog.Builder(this, R.style.DgDialog)
            .setTitle("Hướng dẫn lấy khóa Gemini miễn phí")
            .setMessage(
                "1. Mở trang Google AI Studio (aistudio.google.com/apikey).\n\n" +
                    "2. Đăng nhập tài khoản Google rồi bấm \"Create API key\".\n\n" +
                    "3. Sao chép khóa rồi quay lại đây bấm \"+ Thêm khóa\" để dán.\n\n" +
                    "Mẹo: Bạn có thể tạo nhiều khóa ở các dự án Google khác nhau và thêm hết vào danh sách — app sẽ tự xoay vòng khi một khóa hết lượt."
            )
            .setPositiveButton("Mở aistudio.google.com") { _, _ ->
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }
                catch (_: Exception) { Toast.makeText(this, "Không mở được trình duyệt.", Toast.LENGTH_SHORT).show() }
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun runConnectionTest(forceCloud: Boolean) {
        val ready = if (forceCloud) Ai.hasCloudFallback(p) else Ai.enabled(p)
        if (!ready) {
            testStatusColor = Ui.DANGER
            testStatusText = "Hãy thêm ít nhất một khóa API trước khi kiểm tra."
            render()
            return
        }
        testStatusColor = Ui.SUB
        testStatusText = "Đang kiểm tra kết nối..."
        render()
        Thread {
            val r = Ai.test(p, forceCloud)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                testStatusColor = if (r.startsWith("OK")) Ui.OK else Ui.DANGER
                testStatusText = if (r.startsWith("OK")) "Kết nối tốt · Thử dịch: \"${r.removePrefix("OK: ")}\"" else r
                render()
            }
        }.start()
    }

    /** Hàng "Gói ngôn ngữ X → Việt" với nút tải trước mô hình dịch trên máy. */
    private fun packRow(): View {
        val row = Ui.hbox(this)
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 11), Ui.dp(this, 16), Ui.dp(this, 11))
        row.addView(Ui.tv(this, "Gói offline ${Prefs.langName(p.lang).removePrefix("Tiếng ")} → Việt", 15f, Ui.TEXT, false), Ui.lp(0, WRAP_CONTENT, 1f))
        val b = Ui.button(this, "Kiểm tra...") {}
        b.textSize = 13f
        b.setPadding(Ui.dp(this, 14), Ui.dp(this, 7), Ui.dp(this, 14), Ui.dp(this, 7))
        row.addView(b)
        var busy = false
        fun state(done: Boolean) { busy = false; b.text = if (done) "Đã tải ✓" else "Tải về"; b.isEnabled = !done }
        TextTranslator.isDownloaded(p.lang) { state(it) }
        b.setOnClickListener {
            if (busy || !b.isEnabled || b.text == "Kiểm tra...") return@setOnClickListener
            busy = true
            b.text = "Đang tải..."
            val t = TextTranslator(this, p, p.lang)
            t.prepare { ok ->
                if (ok) state(true) else {
                    state(false)
                    Toast.makeText(this, "Không tải được. Kiểm tra mạng rồi thử lại.", Toast.LENGTH_SHORT).show()
                }
                t.close()
            }
        }
        return row
    }
}
