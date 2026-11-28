package com.dichgame.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Cài đặt: trang chính (Cài đặt) và các trang con (Giọng đọc, Phụ đề, Hồ sơ game, Nhật ký lỗi, Giới thiệu).
 * Trang "Cách dịch" ở [TranslateActivity].
 */
class SettingsActivity : Activity() {
    private lateinit var p: Prefs
    private var speaker: Speaker? = null
    private var page = "hub"
    private var moreOpen = false
    private var aiVoiceDetailOpen = false
    private var skipResume = true

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = Prefs(this)
        page = intent?.getStringExtra("page") ?: if (intent?.getStringExtra("goto") == "profile") "profile" else "hub"
        speaker = Speaker(this, p)
        speaker?.onAiError = { m -> Toast.makeText(this, m, Toast.LENGTH_LONG).show() }
        render()
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("selftest", false) == true) SelfTest.voice(applicationContext)
    }

    override fun onResume() {
        super.onResume()
        if (!skipResume && (page == "hub" || page == "errorlog" || page == "profile" || page == "voice")) render()
        skipResume = false
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == 7) render()
    }

    override fun onDestroy() {
        speaker?.shutdown()
        super.onDestroy()
    }

    private fun render() {
        when (page) {
            "voice" -> voicePage()
            "subs" -> subsPage()
            "profile" -> profilePage()
            "errorlog" -> errorLogPage()
            "about" -> aboutPage()
            else -> hubPage()
        }
    }

    private fun open(pg: String) {
        startActivity(Intent(this, SettingsActivity::class.java).putExtra("page", pg))
    }

    private fun LinearLayout.row(v: View, top: Number = 10, bottom: Number = 10) {
        addView(v, Ui.lpm(context, top, bottom))
    }

    private fun note(s: String): TextView = Ui.tv(this, s, 13f, Ui.SUB).apply {
        setLineSpacing(Ui.dp(this@SettingsActivity, 2).toFloat(), 1f)
    }

    private fun paddedSwitch(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val v = Ui.switchRow(this, title, sub, checked, onChange)
        v.setPadding(Ui.dp(this, 16), Ui.dp(this, 13), Ui.dp(this, 16), Ui.dp(this, 13))
        return v
    }

    // ---------------- Trang chính (Cài đặt) ----------------

    private fun hubPage() {
        val a = this
        screen(
            title = "Cài đặt",
            back = false,
            rightPillText = "Xong",
            onRightPill = { finish() },
            largeTitle = true,
        ) {
            put(dichGameBanner(), 0, 18)
            put(Hub.card(a, p), 0, 0)

            group(null, 0, 18) {
                val r = Ui.hbox(a)
                r.setPadding(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 12))
                r.addView(
                    Ui.iconTile(a, ToolIcon.Kind.BELL, Color.parseColor("#F05D5E"), Color.parseColor("#D94246")),
                    Ui.lp(Ui.dp(a, 32), Ui.dp(a, 32)).apply { rightMargin = Ui.dp(a, 14) }
                )
                r.addView(Ui.tv(a, "Nhận tin mới", 16f, Ui.TEXT, false), Ui.lp(0, WRAP_CONTENT, 1f))
                r.addView(Ui.goldSwitch(a, p.notifyUpdates) { p.notifyUpdates = it })
                addView(r)
            }
            caption("Thông báo khi có bản mới, tính năng mới hoặc bài viết mới.")

            group(null, 0, 16) {
                addView(Ui.settingRow(
                    a,
                    Ui.iconTile(a, ToolIcon.Kind.ALERT_MSG, Color.parseColor("#BA85FF"), Color.parseColor("#9B59F6")),
                    "Nhật ký lỗi",
                    if (AiErrorLog.count() > 0) "${AiErrorLog.count()}" else null,
                ) { open("errorlog") })
                divide(62)
                addView(Ui.settingRow(
                    a,
                    Ui.iconTile(a, ToolIcon.Kind.DOC, Color.parseColor("#A4A7AE"), Color.parseColor("#83868E")),
                    "Giấy phép mã nguồn mở",
                    null,
                ) { startActivity(Intent(a, LicensesActivity::class.java)) })
            }

            val ver = try { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() } catch (_: Exception) { "" }
            val buildLabel = if (BuildConfig.BUILD_NO > 0) "$ver (bản dựng ${BuildConfig.BUILD_NO})" else ver
            caption(
                "Dịch Game là ứng dụng độc lập, không liên kết hoặc được tài trợ bởi Sony Interactive Entertainment, PlayStation hay bất kỳ nhà phát hành game nào.\nPhiên bản $buildLabel",
                top = 14,
                bottom = 8
            )
        }
    }

    /** Banner thương hiệu Dịch Game viền vàng ở đầu trang Cài đặt; chạm để xem phiên bản & kiểm tra cập nhật. */
    private fun dichGameBanner(): View {
        val a = this
        val card = Ui.hbox(a)
        card.background = Ui.bg(a, Color.parseColor("#211F1C"), 18, Ui.GOLD_EDGE, 1.5f)
        card.setPadding(Ui.dp(a, 14), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 12))
        card.addView(ImageView(a).apply {
            setImageResource(R.drawable.ic_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Biểu tượng PS5Translator"
        }, Ui.lp(Ui.dp(a, 58), Ui.dp(a, 58)))
        val col = Ui.vbox(a)
        col.addView(Ui.tv(a, "PS5TRANSLATOR", 20f, Ui.GOLD, true).apply {
            letterSpacing = 0.04f
        })
        col.addView(Ui.tv(a, "CONSOLE GAME TRANSLATOR", 11.5f, Color.parseColor("#F7DFB5"), true).apply {
            setTypeface(typeface, Typeface.ITALIC)
        })
        col.addView(Ui.tv(a, "Dịch game trực tiếp · MIỄN PHÍ", 12.5f, Color.parseColor("#D5D2CD")).apply {
            setPadding(0, Ui.dp(a, 2), 0, 0)
        })
        card.addView(col, Ui.lp(0, WRAP_CONTENT, 1f).apply { leftMargin = Ui.dp(a, 14) })
        card.addView(Ui.tv(a, "›", 24f, Ui.GOLD))
        card.isClickable = true
        card.isFocusable = true
        Ui.ripple(card, 18)
        card.setOnClickListener { open("about") }
        return card
    }

    // ---------------- Giọng đọc ----------------

    private fun rateText(v: Int) = String.format(Locale.US, "%.1fx", v / 10f)

    private fun voicePage() {
        val a = this
        val hasOfflineInstalled = Voices.installed(a, p.offlineVoice)
        screen("Giọng đọc") {
            put(
                Ui.pillSegment(
                    a,
                    listOf("Giọng cơ bản", "Giọng offline", "Giọng AI"),
                    when (p.voiceEngine) { "offline" -> 1; "ai" -> 2; else -> 0 }
                ) { i ->
                    speaker?.stop()
                    p.voiceEngine = when (i) { 1 -> "offline"; 2 -> "ai"; else -> "system" }
                    speaker?.prepare()
                    render()
                },
                top = 6,
                bottom = 16
            )

            group(null, 0, 0) {
                when (p.voiceEngine) {
                    "ai" -> {
                        addView(Ui.pickerRow(
                            a,
                            "Giọng",
                            { Prefs.aiVoiceLabel(p.aiVoice) },
                            { Prefs.AI_VOICES.map { it.second } },
                            padH = 16,
                            padV = 14
                        ) { i -> p.aiVoice = Prefs.AI_VOICES[i].first })
                        divide(16)
                        addView(Ui.settingRow(a, null, "Giọng theo nhân vật", null) {
                            startActivity(Intent(a, PackActivity::class.java))
                        })
                        divide(16)
                        addView(Ui.settingRow(
                            a,
                            null,
                            "Cấu hình giọng AI (Model & kiểm tra)",
                            if (aiVoiceDetailOpen) "Thu gọn" else p.ttsModel
                        ) {
                            aiVoiceDetailOpen = !aiVoiceDetailOpen
                            render()
                        })
                        if (aiVoiceDetailOpen) {
                            divide(16)
                            aiVoiceAdvancedSection(this)
                        }
                        if (hasOfflineInstalled) {
                            divide(16)
                            addView(Ui.actionTextRow(a, "Xóa giọng tải thêm", Ui.DANGER) { confirmDeleteOfflineVoice() })
                        }
                    }
                    "offline" -> {
                        val pack = Voices.pack(p.offlineVoice) ?: Voices.PACKS[0]
                        addView(Ui.settingRow(a, null, pack.name, if (hasOfflineInstalled) "${Voices.sizeMb(a, pack.id)} MB" else "Chưa tải") {
                            if (!hasOfflineInstalled) downloadVoice(pack)
                        })
                        divide(16)
                        addView(Ui.settingRow(a, null, "Giọng theo nhân vật", null) {
                            startActivity(Intent(a, PackActivity::class.java))
                        })
                        divide(16)
                        if (hasOfflineInstalled) {
                            addView(Ui.actionTextRow(a, "Xóa giọng tải thêm", Ui.DANGER) { confirmDeleteOfflineVoice() })
                        } else {
                            addView(Ui.actionTextRow(a, "Tải giọng offline (${pack.downloadMb} MB)", Ui.GOLD) { downloadVoice(pack) })
                        }
                    }
                    else -> {
                        addView(Ui.pickerRow(
                            a,
                            "Giọng",
                            { p.voice.ifEmpty { "Mặc định" } },
                            { listOf("Mặc định") + (speaker?.voices() ?: emptyList()) },
                            padH = 16,
                            padV = 14
                        ) { i ->
                            val list = listOf("") + (speaker?.voices() ?: emptyList())
                            p.voice = list.getOrElse(i) { "" }
                            speaker?.applyVoice()
                        })
                        divide(16)
                        addView(Ui.settingRow(a, null, "Giọng theo nhân vật", null) {
                            startActivity(Intent(a, PackActivity::class.java))
                        })
                        if (hasOfflineInstalled) {
                            divide(16)
                            addView(Ui.actionTextRow(a, "Xóa giọng tải thêm", Ui.DANGER) { confirmDeleteOfflineVoice() })
                        }
                    }
                }
            }

            group(null, 0, 18) {
                val speedBox = Ui.vbox(a).apply {
                    setPadding(Ui.dp(a, 16), Ui.dp(a, 14), Ui.dp(a, 16), Ui.dp(a, 14))
                }
                val vt = Ui.tv(a, rateText(p.rate10), 15f, Ui.SUB)
                val head = Ui.hbox(a)
                head.addView(Ui.tv(a, "Tốc độ đọc", 16f, Ui.TEXT, false), Ui.lp(0, WRAP_CONTENT, 1f))
                head.addView(vt)
                speedBox.addView(head)
                speedBox.addView(
                    Ui.seekIcons(a, "🐢", "🐇", 5, 30, p.rate10) { p.rate10 = it; vt.text = rateText(it) },
                    Ui.lpm(a, 10, 0)
                )
                addView(speedBox)
                divide(16)
                addView(paddedSwitch("Tự đọc nhanh khi câu dồn lại", null, p.autoFast) { p.autoFast = it })
                divide(16)
                addView(paddedSwitch("Bỏ câu cũ, đọc câu mới nhất", null, p.dropOldSpeech) { p.dropOldSpeech = it })
                divide(16)
                addView(paddedSwitch("Đọc theo cảm xúc", null, p.emotion) { p.emotion = it })
            }

            caption(
                "Bỏ câu cũ, đọc câu mới nhất: khi câu dồn lại, chỉ giữ 2 câu mới nhất để đọc tiếp, bỏ qua các câu cũ hơn. " +
                    "Đọc theo cảm xúc: AI nhận ra câu giận, buồn, vui hay sợ để đổi nhịp và giọng đọc."
            )

            group(null, 0, 16) {
                addView(Ui.actionTextRow(a, "Nghe thử", Ui.GOLD, padH = 16, padV = 15) { listen() })
            }

            group("Tùy chọn khác", 0, 18) {
                if (!p.narrate) {
                    addView(paddedSwitch("Đọc to bản dịch", "Tắt nếu chỉ muốn xem phụ đề", p.speak) { p.speak = it })
                    divide(16)
                }
                addView(paddedSwitch(
                    "Đọc qua loa TV",
                    if (p.tvPaired) "Điện thoại im lặng, tiếng phát ra từ TV." else "Cần ghép TV trước ở mục Phụ đề trên TV.",
                    p.tvSpeak
                ) {
                    p.tvSpeak = it
                    if (it && !p.tvPaired) Toast.makeText(a, "Chưa ghép TV nên vẫn đọc trên điện thoại.", Toast.LENGTH_SHORT).show()
                })
            }
        }
    }

    private fun aiVoiceAdvancedSection(c: LinearLayout) {
        val a = this
        val box = Ui.vbox(a).apply {
            val pad = Ui.dp(a, 16)
            setPadding(pad, Ui.dp(a, 10), pad, Ui.dp(a, 14))
        }
        box.addView(Ui.switchRow(a, "Tự đổi giọng theo nhân vật", null, p.characterVoices) {
            p.characterVoices = it
            render()
        })
        if (p.characterVoices) {
            box.addView(Ui.pickerRow(a, "Giọng nam mặc định",
                { Prefs.aiVoiceLabel(p.maleAiVoice) },
                { Prefs.MALE_AI_VOICES.map { it.second } },
                padV = 10
            ) { i -> p.maleAiVoice = Prefs.MALE_AI_VOICES[i].first })
            box.addView(Ui.pickerRow(a, "Giọng nữ mặc định",
                { Prefs.aiVoiceLabel(p.femaleAiVoice) },
                { Prefs.FEMALE_AI_VOICES.map { it.second } },
                padV = 10
            ) { i -> p.femaleAiVoice = Prefs.FEMALE_AI_VOICES[i].first })
        }
        val n = p.geminiKeys().size
        box.addView(Ui.tv(a, "Khóa Gemini: ${if (n == 0) "Chưa có khóa (thêm ở mục Cách dịch)" else "$n khóa đang bật"}", 13f, Ui.SUB), Ui.lpm(a, 6, 8))
        val model = Ui.field(a, "Model giọng AI", p.ttsModel)
        model.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { p.ttsModel = s?.toString().orEmpty() }
            override fun beforeTextChanged(s: CharSequence?, st: Int, cnt: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, cnt: Int) {}
        })
        box.addView(model, Ui.lpm(a, 0, 8))
        val st = Ui.tv(a, "", 13f, Ui.SUB)
        box.addView(Ui.button(a, "Kiểm tra giọng Gemini") {
            if (p.geminiKeys().isEmpty()) {
                st.setTextColor(Ui.DANGER); st.text = "Hãy thêm khóa Gemini ở mục Cách dịch."; return@button
            }
            st.setTextColor(Ui.SUB); st.text = "Đang kiểm tra..."
            Thread {
                val r = AiSpeech.test(p)
                runOnUiThread {
                    st.setTextColor(if (r == null) Ui.OK else Ui.DANGER)
                    st.text = r ?: "Giọng Gemini hoạt động tốt."
                }
            }.start()
        })
        box.addView(st, Ui.lpm(a, 6, 0))
        c.addView(box)
    }

    private fun confirmDeleteOfflineVoice() {
        val pack = Voices.pack(p.offlineVoice) ?: Voices.PACKS[0]
        AlertDialog.Builder(this, R.style.DgDialog)
            .setTitle("Xóa giọng tải thêm?")
            .setMessage("Giọng offline đã tải sẽ bị xóa khỏi máy, muốn dùng lại cần tải lại.")
            .setPositiveButton("Xóa") { _, _ ->
                speaker?.release()
                Voices.delete(this, pack.id)
                render()
            }
            .setNegativeButton("Giữ lại", null)
            .show()
    }

    private fun listen() {
        val text = "Xin chào, đây là giọng đọc bản dịch trong game."
        val onTv = p.tvSpeak && p.tvPaired && p.playOn == "tv" && speaker?.makesAudio() == true
        if (onTv) {
            speaker?.synthForTv(text) { pcm, speed ->
                val err = if (pcm == null) "giọng đọc lỗi" else TvLink.postAudio(p.tvIp, p.tvToken, pcm, speed)
                runOnUiThread { Toast.makeText(this, if (err == null) "Đã gửi tiếng sang TV." else "Không gửi được sang TV: $err", Toast.LENGTH_LONG).show() }
            }
        } else speaker?.speak(text, interrupt = true)
    }

    private fun downloadVoice(pack: VoicePack) {
        val cancel = AtomicBoolean(false)
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        val msg = Ui.tv(this, "Đang tải 0%...", 14f, Ui.TEXT)
        val box = Ui.vbox(this)
        val pad = Ui.dp(this, 20)
        box.setPadding(pad, pad, pad, pad / 2)
        box.addView(msg, Ui.lpm(this, 0, 10))
        box.addView(bar, Ui.lp(MATCH_PARENT, WRAP_CONTENT))
        val d = AlertDialog.Builder(this, R.style.DgDialog)
            .setTitle("Đang tải giọng đọc")
            .setView(box)
            .setCancelable(false)
            .setNegativeButton("Hủy") { _, _ -> cancel.set(true) }
            .create()
        d.show()
        val app = applicationContext
        Thread {
            val err = Voices.download(app, pack, cancel) { pct ->
                runOnUiThread { bar.progress = pct; msg.text = "Đang tải $pct%..." }
            }
            runOnUiThread {
                try { if (d.isShowing) d.dismiss() } catch (_: Exception) {}
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (err == null) {
                    Toast.makeText(this, "Đã tải xong giọng đọc.", Toast.LENGTH_SHORT).show()
                    speaker?.prepare()
                    render()
                } else {
                    Toast.makeText(this, err, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    // ---------------- Phụ đề ----------------

    private val scanRates = listOf(2.0, 2.5, 3.0, 4.0, 6.0, 8.0)

    private fun formatScanRate(r: Double): String =
        (if (r % 1.0 == 0.0) r.toInt().toString() else r.toString().replace('.', ',')) + " lần"

    private fun currentScanRateLabel(ms: Int): String {
        val nearest = scanRates.minByOrNull { kotlin.math.abs((1000.0 / it) - ms) } ?: 3.0
        return formatScanRate(nearest)
    }

    private fun subsPage() {
        val a = this
        screen("Phụ đề") {
            group(null, 0, 6) {
                addView(paddedSwitch("Hiện câu gốc ${Prefs.srcNameOf(p.lang)}", null, p.showOrig) { p.showOrig = it })
                divide(16)
                addView(paddedSwitch("Giữ câu đủ lâu để đọc", null, p.holdSubs) { p.holdSubs = it })
            }
            caption(
                "Câu chưa đọc xong mà có câu mới thì trượt lên trên một lúc rồi tự tắt, trên điện thoại và TV. " +
                    "Câu cuối của đoạn thoại ở lại 2-8 giây. Câu mới vẫn hiện ngay."
            )

            group("Cỡ chữ phụ đề", 16, 18) {
                val vt = Ui.tv(a, "${p.subScale}%", 15f, Ui.SUB)
                val head = Ui.hbox(a)
                head.addView(Ui.tv(a, "Cỡ chữ", 16f, Ui.TEXT, false), Ui.lp(0, WRAP_CONTENT, 1f))
                head.addView(vt)
                addView(head)
                addView(
                    Ui.seekIcons(a, "A", "A", 50, 200, p.subScale, leftSp = 13f, rightSp = 22f) {
                        p.subScale = it
                        vt.text = "$it%"
                    },
                    Ui.lpm(a, 10, 0)
                )
            }

            group("Nâng cao", 0, 18) {
                addView(Ui.pickerRow(
                    a,
                    "Cách đọc chữ trên hình",
                    { if (p.slow) "Kỹ (nên dùng)" else "Nhanh" },
                    { listOf("Kỹ (nên dùng)", "Nhanh") },
                    stacked = true,
                    padH = 16,
                    padV = 14
                ) { i -> p.slow = (i == 0) })
                divide(16)
                addView(Ui.pickerRow(
                    a,
                    "Mỗi giây đọc phụ đề",
                    { currentScanRateLabel(p.scanMs) },
                    { scanRates.map { formatScanRate(it) } },
                    stacked = false,
                    padH = 16,
                    padV = 14
                ) { i -> p.scanMs = (1000.0 / scanRates[i]).toInt() })
                divide(16)
                addView(paddedSwitch("Giữ câu hiện nhanh (Beta)", null, p.keepFastLines) { p.keepFastLines = it })
            }
            caption(
                "Máy nóng hoặc sót câu thoại thì chỉnh ở đây. Đọc ít lần thì máy mát hơn nhưng có thể sót câu hiện quá nhanh. " +
                    "Giữ câu hiện nhanh (Beta): câu chỉ hiện chưa tới nửa giây mà đọc được giống nhau 2 lần vẫn được dịch, thay vì bị bỏ. Thấy dịch ra câu lạ thì tắt đi."
            )

            group("Hiển thị & điều khiển thêm", 0, 18) {
                addView(Ui.settingRow(a, null, "Kiểu chữ, độ mờ nền, tay cầm, hiệu năng", if (moreOpen) "Thu gọn" else "Mở rộng") {
                    moreOpen = !moreOpen
                    render()
                })
                if (moreOpen) {
                    divide(16)
                    addView(Ui.pickerRow(a, "Kiểu chữ", { Prefs.STYLES[p.style] }, { Prefs.STYLES }, padH = 16, padV = 13) { p.style = it })
                    divide(16)
                    val alphaBox = Ui.vbox(a).apply { setPadding(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 12)) }
                    alphaBox.addView(Ui.seekRow(a, "Độ mờ nền phụ đề", { v -> "$v%" }, 0, 100, p.subAlpha) { p.subAlpha = it })
                    addView(alphaBox)
                    divide(16)
                    addView(paddedSwitch("Hiện câu thoại trước", "Hiện câu vừa dịch bằng chữ nhỏ phía trên", p.showPrev) { p.showPrev = it })
                    divide(16)
                    addView(paddedSwitch("Chỉ nghe, không hiện phụ đề", "Ẩn phụ đề trên điện thoại và TV", p.listenOnly) { p.listenOnly = it })
                    divide(16)
                    addView(paddedSwitch("Dịch bằng tay cầm", "Giữ Create/Share 0,6s rồi thả để dịch toàn màn hình", p.controllerTranslate) { p.controllerTranslate = it })
                    divide(16)
                    addView(paddedSwitch("Thanh công cụ nổi", "Nút tròn gọn khi đang dịch màn hình", p.showDock) { p.showDock = it })
                    divide(16)
                    addView(Ui.pickerRow(a, "Chế độ hiệu năng",
                        { listOf("Tiết kiệm pin", "Cân bằng", "Chất lượng")[p.perf] },
                        { listOf("Tiết kiệm pin", "Cân bằng", "Chất lượng") },
                        padH = 16, padV = 13
                    ) { p.perf = it })
                    divide(16)
                    addView(paddedSwitch("Bỏ qua khi hình đứng yên", "Tiết kiệm pin khi phụ đề không đổi", p.skipStatic) { p.skipStatic = it })
                    divide(16)
                    addView(paddedSwitch("Tự nhận ra game đổi ngôn ngữ", "Tự chuyển khi gặp ngôn ngữ Latin khác", p.autoLang) { p.autoLang = it })
                    divide(16)
                    addView(paddedSwitch("Dịch menu tự động", "Đứng yên ở menu sẽ tự dịch", p.autoMenu) { p.autoMenu = it })
                }
            }

            group("Công cụ", 0, 18) {
                addView(Ui.settingRow(a, null, "Sửa bản dịch vừa rồi", null) {
                    startActivity(Intent(a, CorrectActivity::class.java))
                })
                divide(16)
                addView(Ui.settingRow(a, null, "Số đo lần dịch gần nhất", null) { showReport() })
            }

            group("Nhận dạng lời thoại bằng âm thanh", 16, 18) { asrBlock(this) }
        }
    }

    private fun showReport() {
        val rep = SessionStats.lastReport.ifEmpty { getSharedPreferences("dg", MODE_PRIVATE).getString("lastreport", "").orEmpty() }
            .ifEmpty { "Chưa có lần dịch nào. Bấm bắt đầu dịch một lần, dừng lại rồi quay lại đây." }
        AlertDialog.Builder(this, R.style.DgDialog)
            .setTitle("Số đo lần dịch gần nhất")
            .setMessage(rep + "\n\nĐây là số đếm thật trên máy của bạn từ lần dịch vừa rồi; app không lưu nội dung lời thoại.")
            .setPositiveButton("Đóng", null)
            .show()
    }

    // ---------------- Nhận dạng lời thoại từ âm thanh game ----------------

    private fun asrBlock(card: LinearLayout) {
        val directory = java.io.File(filesDir, "whisper-tiny")
        val files = listOf("encoder.onnx", "decoder.onnx", "tokens.txt").map { java.io.File(directory, it) }
        val installed = WhisperTinyModelInstaller(directory).isInstalled()
        card.addView(Ui.tv(
            this,
            if (installed) "✔ Đã có bộ nhận dạng Whisper Tiny đa ngôn ngữ trên máy."
            else "Chưa tải model. Cần khoảng 104 MB và thêm dung lượng trống để cài đặt.",
            13f,
            if (installed) Ui.OK else Ui.SUB
        ), Ui.lpm(this, 0, 8))
        card.addView(note("Khi đã tải model, app nghe âm thanh game để bổ sung cho chữ trên màn hình. Xử lý hoàn toàn trên máy."), Ui.lpm(this, 0, 10))
        card.divide()
        card.row(Ui.switchRow(this, "Nghe âm thanh game chạy trên điện thoại",
            "Cần Android 10+, quyền ghi âm và model ở trên.", p.phoneAudio) { p.phoneAudio = it; render() }, 12, 4)
        if (p.phoneAudio) {
            card.row(Ui.switchRow(this, "Game chặn thì nghe qua micro",
                "Dùng micro khi game chặn thu âm thanh trong.", p.phoneAudioMic) { p.phoneAudioMic = it }, 8, 4)
        }
        if (installed) {
            card.row(Ui.button(this, "Xóa model Whisper khỏi máy") {
                AlertDialog.Builder(this, R.style.DgDialog)
                    .setTitle("Xóa model nhận dạng?")
                    .setMessage("Bạn cần tải lại khoảng 104 MB nếu muốn dùng nhận dạng lời thoại bằng âm thanh.")
                    .setPositiveButton("Xóa") { _, _ ->
                        files.forEach { runCatching { it.delete() } }
                        render()
                    }
                    .setNegativeButton("Giữ lại", null).show()
            }, 10, 0)
        } else {
            card.row(Ui.button(this, "⬇  Tải model Whisper Tiny (khoảng 104 MB)", true) { downloadWhisperModel() }, 10, 0)
        }
    }

    private fun downloadWhisperModel() {
        val directory = java.io.File(filesDir, "whisper-tiny")
        val installer = WhisperTinyModelInstaller(directory)
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        val message = Ui.tv(this, "Chuẩn bị tải model...", 13f, Ui.TEXT)
        val box = Ui.vbox(this)
        val pad = Ui.dp(this, 20)
        box.setPadding(pad, pad, pad, pad / 2)
        box.addView(message, Ui.lpm(this, 0, 8))
        box.addView(progress, Ui.lp(MATCH_PARENT, WRAP_CONTENT))
        val dialog = AlertDialog.Builder(this, R.style.DgDialog)
            .setTitle("Cài model nhận dạng lời thoại")
            .setView(box)
            .setCancelable(false)
            .setNegativeButton("Hủy") { _, _ -> installer.cancel() }
            .create()
        dialog.show()

        Thread {
            var error: String? = null
            try {
                installer.install { progressInfo ->
                    val total = WhisperTinyModelInstaller.assets().sumOf { it.size }
                    val completedBefore = WhisperTinyModelInstaller.assets().take(progressInfo.fileIndex - 1).sumOf { it.size }
                    val percent = ((completedBefore + progressInfo.downloadedBytes) * 100L / total).toInt().coerceIn(0, 100)
                    runOnUiThread {
                        progress.progress = percent
                        message.text = "Đang tải ${progressInfo.fileName}: $percent%"
                    }
                }
            } catch (e: Throwable) {
                error = e.message ?: "Không tải được model Whisper."
            }
            val resultError = error
            runOnUiThread {
                runCatching { dialog.dismiss() }
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (resultError == null) {
                    Toast.makeText(this, "Đã cài model Whisper Tiny đa ngôn ngữ.", Toast.LENGTH_LONG).show()
                    render()
                } else {
                    Toast.makeText(this, resultError, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    // ---------------- Hồ sơ game ----------------

    private fun profilePage() {
        val a = this
        val currentGame = PackStore.gameName(p)
        screen("Hồ sơ game") {
            group(null, 0, 6) {
                addView(Ui.pickerRow(
                    a,
                    "Hồ sơ",
                    { p.profile },
                    { p.profiles.map { n -> if (p.gameOf(n).isEmpty()) n else "$n · ${p.gameOf(n)}" } },
                    padH = 16,
                    padV = 14
                ) { i ->
                    p.profile = p.profiles[i]
                    render()
                })
                divide(16)
                addView(Ui.actionTextRow(a, "Thêm hồ sơ", Ui.GOLD, padH = 16, padV = 14) { addProfile() })
                if (p.profile != Prefs.DEFAULT_PROFILE) {
                    divide(16)
                    addView(Ui.actionTextRow(a, "Xóa hồ sơ này", Ui.DANGER, padH = 16, padV = 14) {
                        AlertDialog.Builder(a, R.style.DgDialog)
                            .setMessage("Xóa hồ sơ \"${p.profile}\"?")
                            .setPositiveButton("Xóa") { _, _ -> p.deleteProfile(p.profile); render() }
                            .setNegativeButton("Hủy", null).show()
                    })
                }
            }

            group("Game", 16, 18) {
                val head = Ui.hbox(a)
                head.addView(Ui.tv(a, "Game", 16f, Ui.TEXT, true), Ui.lp(0, WRAP_CONTENT, 1f))
                head.addView(Ui.tv(a, currentGame.ifEmpty { "Chưa chọn" }, 15.5f, Ui.SUB).apply {
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    maxWidth = Ui.dp(a, 190)
                })
                head.isClickable = true
                head.setOnClickListener { editGameNameDialog() }
                addView(head, Ui.lpm(a, 0, 12))

                addView(Ui.whitePillButton(a, ToolIcon.Kind.GRID, "Chọn trong Kho game") {
                    @Suppress("DEPRECATION")
                    startActivityForResult(Intent(a, KhoGameActivity::class.java), 7)
                })

                addView(
                    note("Áp dụng cho dịch AI để giữ đúng tên riêng, thuật ngữ và cách xưng hô theo game. Dịch trên máy không dịch theo game."),
                    Ui.lpm(a, 12, 12)
                )

                // Hàng trạng thái gói Việt hóa (miễn phí 100%, không khóa tính năng)
                val hasSpecific = currentGame.isNotEmpty() && VietHoa.hasSpecific(currentGame)
                val genre = if (currentGame.isNotEmpty()) Catalog.genreOf(currentGame).ifEmpty { p.game.substringAfter(',', "").trim() } else ""
                val counts = if (currentGame.isNotEmpty()) PackStore.builtinCounts(currentGame, genre) else Triple(0, 0, 0)
                val packMsg = when {
                    currentGame.isEmpty() -> "Chọn game để tự động dùng gói Việt hóa (thuật ngữ, xưng hô, thẻ nhân vật). Chạm để quản lý gói Việt hóa."
                    !p.packOn -> "Gói Việt hóa cho $currentGame đang tắt. Chạm để bật lại hoặc tùy chỉnh thuật ngữ."
                    hasSpecific -> "Game có bản Việt hóa (${counts.first} thuật ngữ, ${counts.second} nhân vật) và đang bật miễn phí cho dịch AI. Chạm để xem/chỉnh."
                    else -> "Đang dùng gói thể loại (${counts.first} thuật ngữ) cho $currentGame. Chạm để thêm thuật ngữ hoặc thẻ nhân vật riêng."
                }
                val packRow = Ui.hbox(a)
                packRow.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 2))
                packRow.addView(
                    ToolIcon(a, ToolIcon.Kind.CROWN, Ui.GOLD),
                    Ui.lp(Ui.dp(a, 24), Ui.dp(a, 24)).apply { rightMargin = Ui.dp(a, 12) }
                )
                packRow.addView(Ui.tv(a, packMsg, 14f, Ui.GOLD, true).apply {
                    setLineSpacing(Ui.dp(a, 2).toFloat(), 1f)
                }, Ui.lp(0, WRAP_CONTENT, 1f))
                packRow.isClickable = true
                packRow.isFocusable = true
                Ui.ripple(packRow, 12)
                packRow.setOnClickListener { startActivity(Intent(a, PackActivity::class.java)) }
                addView(packRow)
            }

            group(null, 0, 18) {
                addView(Ui.pickerRow(
                    a,
                    "Phong cách dịch",
                    { Prefs.TR_STYLES[p.trStyle].first },
                    { Prefs.TR_STYLES.map { it.first } },
                    padH = 16,
                    padV = 14
                ) { i ->
                    p.trStyle = i
                    if (i == Prefs.CUSTOM_STYLE) promptDialog() else render()
                })
                if (p.trStyle == Prefs.CUSTOM_STYLE) {
                    divide(16)
                    addView(Ui.actionTextRow(a, "Sửa prompt riêng", Ui.GOLD, padH = 16, padV = 13) { promptDialog() })
                }
            }
            caption("Phong cách và prompt áp dụng cho các cách dịch AI.")
        }
    }

    private fun editGameNameDialog() {
        val et = Ui.field(this, "Tên game (vd: Grand Theft Auto VI)", p.game)
        val box = Ui.vbox(this)
        val pad = Ui.dp(this, 20)
        box.setPadding(pad, pad / 2, pad, 0)
        box.addView(et)
        AlertDialog.Builder(this, R.style.DgDialog)
            .setTitle("Nhập tên game thủ công")
            .setView(box)
            .setPositiveButton("Lưu") { _, _ -> p.game = et.text.toString(); render() }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun promptDialog() {
        val et = Ui.field(this, "Viết chỉ dẫn dịch của riêng bạn", p.customPrompt)
        et.minLines = 6
        et.gravity = Gravity.TOP
        et.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
        val box = Ui.vbox(this)
        val pad = Ui.dp(this, 20)
        box.setPadding(pad, pad / 2, pad, 0)
        box.addView(Ui.tv(this, "Ví dụ: Dịch như lính đánh thuê lì lợm, xưng tao – mày với đồng đội, gọi sếp là ông chủ, câu cộc, không văn vẻ.", 12.5f, Ui.SUB))
        box.addView(et, Ui.lpm(this, 8, 0))
        AlertDialog.Builder(this, R.style.DgDialog)
            .setTitle("Prompt riêng").setView(box)
            .setPositiveButton("Lưu") { _, _ -> p.customPrompt = et.text.toString(); render() }
            .setNegativeButton("Hủy", null).show()
    }

    private fun addProfile() {
        val et = Ui.field(this, "Tên hồ sơ (vd: Elden Ring)", "")
        val box = Ui.vbox(this)
        val pad = Ui.dp(this, 20)
        box.setPadding(pad, pad / 2, pad, 0)
        box.addView(et)
        AlertDialog.Builder(this, R.style.DgDialog)
            .setTitle("Thêm hồ sơ")
            .setView(box)
            .setPositiveButton("Thêm") { _, _ ->
                if (p.addProfile(et.text.toString())) render()
                else Toast.makeText(this, "Tên trống hoặc đã có.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Hủy", null).show()
    }

    // ---------------- Nhật ký lỗi & trạng thái khóa ----------------

    private fun keyStatusBadge(enabled: Boolean, st: KeyRing.Status): Pair<String, Int> = when {
        !enabled -> "ĐÃ TẮT" to Ui.SUB
        st.state == KeyRing.State.BAD -> "LỖI" to Ui.DANGER
        st.state == KeyRing.State.QUOTA -> {
            val left = AiRetry.humanWait(st.leftMs)
            (if (st.daily) "HẾT LƯỢT NGÀY · $left" else "NGHỈ · $left") to Ui.WARN
        }
        st.active -> "ĐANG DÙNG" to Ui.OK
        else -> "SẴN SÀNG" to Ui.OK
    }

    private fun errorLogPage() {
        val a = this
        screen("Nhật ký lỗi") {
            val gKeys = p.geminiStoredKeys()
            val cKeys = p.cloudStoredKeys()
            group("Trạng thái khóa API", 16, 4) {
                if (gKeys.isEmpty() && cKeys.isEmpty()) {
                    addView(Ui.tv(a, "Chưa có khóa Gemini hoặc OpenAI nào được lưu.", 13.5f, Ui.SUB))
                } else {
                    val trModel = p.geminiModel
                    val ttsModel = p.ttsModel
                    val showTts = p.aiVoiceOn || ttsModel != trModel
                    gKeys.forEachIndexed { idx, key ->
                        val enabled = p.isGeminiKeyEnabled(key)
                        val trSt = KeyRing.status(key, trModel)
                        val (trLabel, trColor) = keyStatusBadge(enabled, trSt)
                        val row = Ui.hbox(a)
                        row.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6))
                        val col = Ui.vbox(a)
                        col.addView(Ui.tv(a, AiErrorLog.maskKey(key, "Gemini", idx + 1), 15f, Ui.TEXT, true))
                        val detail = buildString {
                            append("Dịch ($trModel): $trLabel")
                            if (trSt.state == KeyRing.State.BAD && trSt.reason.isNotBlank()) append(" (${trSt.reason})")
                            if (showTts) {
                                val ttsSt = KeyRing.status(key, ttsModel)
                                val (ttsLabel, _) = keyStatusBadge(enabled, ttsSt)
                                append("\nGiọng AI ($ttsModel): $ttsLabel")
                            }
                        }
                        col.addView(Ui.tv(a, detail, 12.5f, Ui.SUB))
                        row.addView(col, Ui.lp(0, WRAP_CONTENT, 1f))
                        row.addView(Ui.badge(a, trLabel, trColor))
                        addView(row)
                        if (idx < gKeys.lastIndex || cKeys.isNotEmpty()) divide()
                    }
                    val cScope = Ai.cloudScope(p)
                    val cProv = if (p.cloudUrl.isBlank() || p.cloudUrl.contains("openai.com", ignoreCase = true)) "OpenAI" else "CloudAPI"
                    cKeys.forEachIndexed { idx, key ->
                        val enabled = p.isCloudKeyEnabled(key)
                        val st = KeyRing.status(key, cScope)
                        val (lbl, colr) = keyStatusBadge(enabled, st)
                        val row = Ui.hbox(a)
                        row.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6))
                        val col = Ui.vbox(a)
                        col.addView(Ui.tv(a, AiErrorLog.maskKey(key, cProv, idx + 1), 15f, Ui.TEXT, true))
                        col.addView(Ui.tv(a, "${p.cloudModel} · $lbl", 12.5f, Ui.SUB))
                        row.addView(col, Ui.lp(0, WRAP_CONTENT, 1f))
                        row.addView(Ui.badge(a, lbl, colr))
                        addView(row)
                        if (idx < cKeys.lastIndex) divide()
                    }
                }
                val controls = Ui.hbox(a)
                controls.addView(Ui.button(a, "Đặt lại trạng thái khóa", true) {
                    Ai.resetState()
                    AiSpeech.resetState()
                    AiErrorLog.log(
                        AiErrorLog.Level.INFO,
                        AiErrorLog.Flow.TRANSLATE,
                        "KeyRing",
                        0,
                        "Người dùng đặt lại trạng thái toàn bộ khóa API",
                        "Mở khóa lại tất cả khóa để sử dụng"
                    )
                    Toast.makeText(a, "Đã đặt lại trạng thái toàn bộ khóa API.", Toast.LENGTH_SHORT).show()
                    render()
                }, Ui.lp(0, WRAP_CONTENT, 1f))
                controls.addView(Ui.button(a, "Làm mới") { render() },
                    Ui.lp(WRAP_CONTENT, WRAP_CONTENT).apply { leftMargin = Ui.dp(a, 8) })
                row(controls, 12, 0)
            }

            val entries = AiErrorLog.entries()
            val persistedLines = if (entries.isEmpty()) AiErrorLog.lines() else emptyList()
            val total = if (entries.isNotEmpty()) entries.size else persistedLines.size
            group("Nhật ký sự kiện ($total)", 16) {
                addView(note("Mọi lỗi 429/400/mạng, lần xoay vòng khóa và lùi về dịch máy hoặc giọng offline được ghi riêng ở đây và tuyệt đối không hiện đè lên màn hình chơi game."), Ui.lpm(a, 0, 10))
                val actions = Ui.hbox(a)
                actions.addView(Ui.button(a, "Sao chép nhật ký") {
                    val txt = AiErrorLog.formatAll()
                    if (txt.isEmpty()) {
                        Toast.makeText(a, "Chưa có dòng nhật ký nào để sao chép.", Toast.LENGTH_SHORT).show()
                    } else {
                        val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("DichGame Error Log", txt))
                        Toast.makeText(a, "Đã sao chép nhật ký lỗi.", Toast.LENGTH_SHORT).show()
                    }
                }, Ui.lp(0, WRAP_CONTENT, 1f))
                actions.addView(Ui.button(a, "Xóa nhật ký") {
                    AiErrorLog.clear()
                    Toast.makeText(a, "Đã xóa nhật ký lỗi.", Toast.LENGTH_SHORT).show()
                    render()
                }, Ui.lp(0, WRAP_CONTENT, 1f).apply { leftMargin = Ui.dp(a, 8) })
                row(actions, 0, 10)
                divide()

                if (entries.isNotEmpty()) {
                    entries.forEachIndexed { idx, entry ->
                        val item = Ui.vbox(a)
                        item.setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8))
                        val levelColor = when (entry.level) {
                            AiErrorLog.Level.ERROR -> Ui.DANGER
                            AiErrorLog.Level.WARN -> Ui.GOLD
                            AiErrorLog.Level.INFO -> Ui.OK
                        }
                        item.addView(Ui.tv(a, entry.format(), 12f, levelColor).apply {
                            typeface = Typeface.MONOSPACE
                            setTextIsSelectable(true)
                        })
                        addView(item)
                        if (idx < entries.lastIndex) divide()
                    }
                } else if (persistedLines.isNotEmpty()) {
                    persistedLines.forEachIndexed { idx, line ->
                        val item = Ui.vbox(a)
                        item.setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8))
                        item.addView(Ui.tv(a, line, 12f, Ui.SUB).apply {
                            typeface = Typeface.MONOSPACE
                            setTextIsSelectable(true)
                        })
                        addView(item)
                        if (idx < persistedLines.lastIndex) divide()
                    }
                } else {
                    addView(Ui.tv(a, "Chưa có sự kiện lỗi nào được ghi nhận.", 13.5f, Ui.SUB), Ui.lpm(a, 10, 4))
                }
            }
        }
    }

    // ---------------- Giới thiệu và hỗ trợ ----------------

    private fun aboutPage() {
        val a = this
        screen("Giới thiệu") {
            val ver = try { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() } catch (_: Exception) { "?" }
            group("Phiên bản", 16, 4) {
                addView(Ui.tv(a, "PS5Translator $ver" + (if (BuildConfig.BUILD_NO > 0) " (bản dựng ${BuildConfig.BUILD_NO})" else ""), 16.5f, Ui.TEXT, true))
                addView(Ui.tv(a, "Có bản mới thì app tự báo khi mở, và cập nhật ngay trong app, không cần ra trình duyệt.", 13.5f, Ui.SUB), Ui.lpm(a, 6, 0))
                row(Ui.button(a, "Kiểm tra bản mới", true) { UpdateUi.show(a, check = true) }, 14, 4)
            }
            group("Hỗ trợ", 0) {
                addView(Ui.settingRow(a, null, "Báo lỗi / yêu cầu game", null) { report() })
                divide(16)
                addView(Ui.settingRow(a, null, "Trang dự án trên GitHub", null) { openUrl("https://github.com/" + com.dichgame.update.Update.REPO) })
                divide(16)
                addView(Ui.settingRow(a, null, "Giấy phép mã nguồn mở", null) {
                    startActivity(Intent(a, LicensesActivity::class.java))
                })
            }
        }
    }

    private fun openUrl(u: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u))) }
        catch (_: Exception) { Toast.makeText(this, "Không mở được trình duyệt.", Toast.LENGTH_SHORT).show() }
    }

    private fun report() {
        val body = "Mô tả (lỗi gặp phải, hoặc tên game cần hỗ trợ):\n\n\n---\n" +
            "Phiên bản: " + (try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "?" }) + "\n" +
            "Android: " + android.os.Build.VERSION.RELEASE + "\n" +
            "Máy: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + "\n" +
            "Ngôn ngữ game: " + Prefs.langName(p.lang) + "\n" +
            "Game: " + p.game
        openUrl("https://github.com/" + com.dichgame.update.Update.REPO + "/issues/new?title=" + android.net.Uri.encode("[Lỗi/Yêu cầu game] ") + "&body=" + android.net.Uri.encode(body))
    }
}
