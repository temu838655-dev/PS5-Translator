package com.dichgame.app

import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

/**
 * [retryAfterMs]: máy chủ bảo chờ bao lâu rồi thử lại (0 nếu không nói). [perDay]: hết hạn mức theo ngày (chờ tới hôm sau).
 * [badKey]: chính khóa này sai, hết hạn hoặc bị thu hồi.
 */
class AiException(
    val code: Int, message: String, val retryAfterMs: Long = 0L, val perDay: Boolean = false, val badKey: Boolean = false, val billingLimit: Boolean = false,
) : Exception(message)

/** Dịch bằng AI đám mây: Google Gemini hoặc CloudAPI (chuẩn OpenAI /chat/completions). Hàm ở đây chặn luồng, hãy gọi từ luồng nền. */
object Ai {
    private val requestDeduplicator = RequestDeduplicator<String, String>(recentTtlMs = 4_000L)
    private const val NETWORK_OUTAGE_THRESHOLD = 2
    private const val NETWORK_OUTAGE_COOLDOWN_MS = 6_000L
    private val netLock = Any()
    @Volatile private var consecutiveNetErrors = 0
    @Volatile private var networkOutageUntil = 0L

    /** Xóa trạng thái cooldown / khóa lỗi / bộ đệm trùng lặp (dùng khi người dùng bấm Đặt lại trạng thái khóa). */
    fun resetState() {
        KeyRing.reset()
        cooldownUntil = 0L
        safetyAccepted = true
        synchronized(netLock) {
            consecutiveNetErrors = 0
            networkOutageUntil = 0L
        }
        requestDeduplicator.clear()
    }

    /** Ghi nhận lỗi mạng (DNS/mất kết nối/không tới được máy chủ): sau 2 lỗi liên tiếp, tạm nghỉ 6 giây để lùi nhanh về dịch máy. */
    internal fun recordNetworkFailure(e: Throwable, now: Long = System.currentTimeMillis()) {
        val isNet = e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.NoRouteToHostException
        if (!isNet) return
        synchronized(netLock) {
            consecutiveNetErrors++
            if (consecutiveNetErrors >= NETWORK_OUTAGE_THRESHOLD) {
                networkOutageUntil = maxOf(networkOutageUntil, now + NETWORK_OUTAGE_COOLDOWN_MS)
            }
        }
    }

    /** Khôi phục ngay trạng thái mạng khi một request thành công. */
    internal fun recordNetworkSuccess() {
        synchronized(netLock) {
            consecutiveNetErrors = 0
            networkOutageUntil = 0L
        }
    }

    /** Thời gian còn lại của cửa sổ tránh nghẽn khi mất mạng (0 nếu mạng bình thường). */
    internal fun networkOutageWaitMs(now: Long = System.currentTimeMillis()): Long =
        (networkOutageUntil - now).coerceAtLeast(0L)

    /** Fingerprint request scope and active credentials without retaining secrets in the map key. */
    private fun translationRequestKey(p: Prefs, prompt: String): String {
        val cUrl = p.effectiveCloudUrl()
        val providerScope = when {
            p.aiAuto -> "auto|fallback:${hasCloudFallback(p)}|gemini:${p.geminiModel}|cloud:${cloudEndpoint(cUrl)}|${p.cloudModel}"
            p.engine == Prefs.ENGINE_GEMINI -> "gemini|${p.geminiModel}|cloud:${hasCloudFallback(p)}"
            p.engine == Prefs.ENGINE_CLOUD -> "cloud|${cloudEndpoint(cUrl)}|${p.cloudModel}"
            else -> p.engine
        }
        val cloudCreds = p.cloudKeys().joinToString("\u0000")
        val credentials = when {
            p.aiAuto || p.engine == Prefs.ENGINE_GEMINI -> p.geminiKeys().joinToString("\u0000") + "\u0001" + cloudCreds
            p.engine == Prefs.ENGINE_CLOUD -> cloudCreds
            else -> ""
        }
        val material = providerScope + "\u0000" + credentials + "\u0000" + prompt
        return MessageDigest.getInstance("SHA-256").digest(material.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    fun enabled(p: Prefs): Boolean = if (p.aiAuto) p.geminiKeys().isNotEmpty() || hasCloudFallback(p) else when (p.engine) {
        Prefs.ENGINE_GEMINI -> p.geminiKeys().isNotEmpty() || hasCloudFallback(p)
        Prefs.ENGINE_CLOUD -> p.cloudKeys().isNotEmpty() && p.effectiveCloudUrl().startsWith("https://", ignoreCase = true)
        else -> false
    }

    /**
     * Cắt ngữ cảnh lịch sử hợp lý để tránh phình prompt / vượt token gây HTTP 400.
     */
    internal fun boundedHistory(history: List<String>, budget: Int = 1200): List<String> {
        var remaining = budget.coerceAtLeast(0)
        val kept = ArrayList<String>()
        for (line in history.asReversed()) {
            val clean = AiRetry.sanitizeText(line, 280)
            if (clean.isEmpty()) continue
            if (clean.length + 1 > remaining) break
            kept.add(clean)
            remaining -= clean.length + 1
        }
        return kept.asReversed()
    }

    fun prompt(
        p: Prefs, srcName: String, game: String, history: List<String>, text: String,
        terms: TermMap? = null, cast: List<Character> = emptyList(), emo: Boolean = false, speaker: String? = null,
        strict: String? = null, ui: Boolean = false,
    ): String {
        val cleanText = AiRetry.sanitizeText(text, 1600)
        val cleanGame = AiRetry.sanitizeText(game, 240)
        val cleanSpeaker = speaker?.let { AiRetry.sanitizeText(it, 60) }?.takeIf { it.isNotEmpty() }
        val cleanStrict = strict?.let { AiRetry.sanitizeText(it, 240) }?.takeIf { it.isNotEmpty() }
        val recent = boundedHistory(history)
        return if (ui) uiPrompt(p, srcName, cleanGame, cleanText, terms, cleanStrict) else
        "Bạn dịch phụ đề game từ $srcName sang tiếng Việt." +
            (if (cleanGame.isNotEmpty()) " Game / phong cách: $cleanGame." else "") +
            " " + AiRetry.sanitizeText(p.styleText(), 400) +
            glossaryLine(terms, p, cleanText) +
            Cast.promptLine(cast, recent.joinToString(" ") + " " + cleanText, speaker = cleanSpeaker) +
            (if (cleanSpeaker != null) " Người đang nói câu này: $cleanSpeaker (giữ đúng giọng và cách xưng hô của người này, không đổi tên)." else "") +
            (if (emo) Emo.instruction() else "") +
            " Chọn xưng hô (tôi, anh, em, cậu, ông, bà...) thống nhất với các câu trước và hợp quan hệ nhân vật; nếu câu gốc có lỗi đọc chữ OCR nhỏ (nhầm I/l, 0/O, dính hoặc tách chữ) hãy tự hiểu đúng theo ngữ cảnh game trước khi dịch; giữ nguyên tên riêng." +
            (if (emo) " Chỉ trả về thẻ rồi bản dịch." else " Chỉ trả về bản dịch.") +
            (if (recent.isNotEmpty()) "\nCác câu trước (chỉ để hiểu mạch truyện và giữ xưng hô nhất quán, không dịch lại):\n" + recent.joinToString("\n") else "") +
            "\nCần dịch: $cleanText" +
            (if (cleanStrict != null) "\nLƯU Ý NGHIÊM: bản dịch trước bị loại vì $cleanStrict. Chỉ trả về đúng một bản dịch tiếng Việt của câu cần dịch: không giải thích, không thêm hay bớt ý, giữ nguyên số và tên riêng." else "")
    }

    /** Lời nhắc cho chữ giao diện (menu, vật phẩm, kỹ năng, nhiệm vụ...): ngắn gọn, đúng thuật ngữ, giữ nguyên mã và số liệu. */
    private fun uiPrompt(p: Prefs, srcName: String, game: String, text: String, terms: TermMap?, strict: String?): String =
        "Bạn Việt hoá chữ trong giao diện game từ $srcName sang tiếng Việt (menu, cài đặt, vật phẩm, trang bị, kỹ năng, nhiệm vụ, mục tiêu, thông báo, hướng dẫn, mô tả)." +
            (if (game.isNotEmpty()) " Game: $game." else "") +
            glossaryLine(terms, p, text) +
            " Tên vật phẩm, kỹ năng, chiêu thức: ngắn gọn, dễ hiểu, đúng phong cách game. Mô tả: rõ ràng, giữ đúng ý và cơ chế gameplay, không dịch từng chữ máy móc." +
            " Giữ nguyên các mã dạng ⟦số⟧ (đúng vị trí tương ứng), các con số, đơn vị, ký hiệu, chữ viết tắt chỉ số (HP, MP, ATK, XP...), tên riêng và tên thương hiệu." +
            " Không thêm giải thích. Chỉ trả về bản dịch." +
            "\nCần dịch: $text" +
            (if (strict != null) "\nLƯU Ý NGHIÊM: bản dịch trước bị loại vì $strict. Chỉ trả về đúng một bản dịch tiếng Việt, giữ nguyên các mã ⟦số⟧, số và tên riêng." else "")

    private fun glossaryLine(terms: TermMap?, p: Prefs, text: String): String {
        val list = terms?.relevant(text, 30)
            ?: p.glossary.lines().map { AiRetry.sanitizeText(it, 160) }.filter { it.contains("=") }.take(40)
                .map { it.substringBefore('=').trim() to it.substringAfter('=').trim() }
                .filter { it.first.isNotEmpty() && it.second.isNotEmpty() }
        if (list.isEmpty()) return ""
        return " Bắt buộc dùng đúng các thuật ngữ sau (gốc = tiếng Việt): " + list.joinToString("; ") { it.first + " = " + it.second } + "."
    }

    /** OpenAI/CloudAPI có đủ cấu hình hợp lệ (https URL + ít nhất 1 khóa bật + model) để tự động dự phòng khi mọi khóa Gemini đang nghỉ/hỏng. */
    internal fun hasCloudFallback(p: Prefs): Boolean {
        val url = AiRetry.sanitizeUrl(p.effectiveCloudUrl())
        val keys = p.cloudKeys()
        val model = AiRetry.sanitizeModel(p.cloudModel, stripModelsPrefix = false)
        return url.startsWith("https://", ignoreCase = true) && keys.isNotEmpty() && model.isNotBlank()
    }

    internal fun cloudScope(p: Prefs) = "cloud:" + AiRetry.sanitizeUrl(p.effectiveCloudUrl()) + ":" + AiRetry.sanitizeModel(p.cloudModel, stripModelsPrefix = false)
    private fun cloudWait(p: Prefs) = KeyRing.waitMs(p.cloudKeys(), cloudScope(p))

    fun cloudEndpoint(base: String): String {
        val b = AiRetry.sanitizeUrl(base)
        return if (b.endsWith("/chat/completions")) b else "$b/chat/completions"
    }

    internal fun post(url: String, body: JSONObject, headers: Map<String, String>, metric: String = "api_dich_gemini"): String {
        val cleanUrl = AiRetry.sanitizeUrl(url)
        val c = URL(cleanUrl).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 8000
            c.readTimeout = 20000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            for ((k, v) in headers) c.setRequestProperty(k, v.trim())
            SessionStats.live.inc(metric)
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            recordNetworkSuccess()
            val txt = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) throw AiException(
                code,
                AiRetry.providerErrorMessage(txt),
                AiRetry.retryDelayMs(c.getHeaderField("Retry-After"), txt),
                perDay = code == 429 && KeyRing.isDailyQuota(txt),
                badKey = KeyRing.isBadKey(code, txt),
                billingLimit = (code == 429 || code == 402) && metric == "api_dich_cloud" && KeyRing.isBillingLimit(txt),
            )
            runCatching {
                val json = JSONObject(txt)
                val usage = json.optJSONObject("usageMetadata") ?: json.optJSONObject("usage")
                if (usage != null) {
                    val input = usage.optLong("promptTokenCount", usage.optLong("prompt_tokens", -1))
                    val output = usage.optLong("candidatesTokenCount", usage.optLong("completion_tokens", -1))
                    SessionStats.live.recordTokens(metric, input, output)
                }
            }
            return txt
        } catch (e: java.io.IOException) {
            recordNetworkFailure(e)
            throw e
        } finally {
            c.disconnect()
        }
    }

    /**
     * Lõi xoay vòng khóa không phụ thuộc Android (dùng chung cho dịch chữ, thuyết minh, OCR và kiểm thử đơn vị):
     * - Gặp 429 (RPM/TPM/RPD) hoặc 400/401/403 báo hỏng khóa: lập tức đánh dấu trong [KeyRing], ghi nhật ký vào [AiErrorLog]
     *   và xoay ngay sang khóa kế tiếp trong cùng một lượt gọi mà không trả lỗi ra UI.
     * - Gặp 400 do payload/nội dung/safety (không phải hỏng khóa): không đánh dấu hỏng khóa tốt và không retry vô hạn.
     */
    internal fun <T> withKeys(
        rawKeys: List<String>,
        scope: String,
        flow: AiErrorLog.Flow = AiErrorLog.Flow.TRANSLATE,
        now: () -> Long = System::currentTimeMillis,
        providerName: String = "Gemini",
        call: (String) -> T,
    ): T {
        val keys = KeyRing.normalizeKeys(rawKeys)
        if (keys.isEmpty()) throw AiException(401, "Chưa có khóa $providerName", badKey = true)
        var last: AiException? = null
        while (true) {
            val tNow = now()
            val k = KeyRing.acquire(keys, scope, tNow) ?: break
            val keyIdx = keys.indexOf(k) + 1
            val keyLabel = AiErrorLog.maskKey(k, providerName, keyIdx)
            try {
                val r = call(k)
                if (KeyRing.success(k, scope)) SessionStats.live.inc("khoa_doi")
                return r
            } catch (e: AiException) {
                last = e
                val rotated = KeyRing.report(k, scope, e, now())
                if (!rotated) {
                    val level = if (e.code == 400) AiErrorLog.Level.WARN else AiErrorLog.Level.ERROR
                    val act = if (e.code == 400) "Giữ nguyên khóa, bỏ thử lại payload" else "Giữ nguyên khóa"
                    AiErrorLog.log(
                        level = level,
                        flow = flow,
                        keyLabel = keyLabel,
                        httpCode = e.code,
                        summary = e.message.orEmpty().ifBlank { "Lỗi HTTP ${e.code}" },
                        action = act,
                        now = now(),
                    )
                    throw e
                }
                if (e.billingLimit) {
                    AiErrorLog.log(
                        level = AiErrorLog.Level.ERROR,
                        flow = flow,
                        keyLabel = keyLabel,
                        httpCode = e.code,
                        summary = e.message.orEmpty().ifBlank { "Chạm giới hạn chi tiêu/billing" },
                        action = "Tạm dừng dự phòng",
                        now = now(),
                    )
                    throw e
                }
                val nextKey = KeyRing.pick(keys, scope, now())
                val nextIdx = if (nextKey != null) keys.indexOf(nextKey) + 1 else -1
                val waitText = if (e.code == 429) {
                    val ms = KeyRing.quotaBlockMs(e.retryAfterMs, e.perDay, now())
                    if (e.perDay) "hết lượt ngày" else "nghỉ ${AiRetry.humanWait(ms)}"
                } else "đánh dấu khóa hỏng"
                val action = if (nextIdx > 0) "Đổi sang Khóa #$nextIdx ($waitText)" else "Hết khóa $providerName khả dụng ($waitText)"
                AiErrorLog.log(
                    level = if (e.badKey) AiErrorLog.Level.ERROR else AiErrorLog.Level.WARN,
                    flow = flow,
                    keyLabel = keyLabel,
                    httpCode = e.code,
                    summary = e.message.orEmpty().ifBlank { if (e.code == 429) "Giới hạn tốc độ / hạn mức" else "Khóa API không hợp lệ" },
                    action = action,
                    now = now(),
                )
            } finally {
                KeyRing.release(k, scope)
            }
        }
        val tNow = now()
        if (KeyRing.allBad(keys, tNow)) throw last ?: AiException(401, "Mọi khóa $providerName đều sai hoặc bị thu hồi", badKey = true)
        val billingWait = KeyRing.billingWaitMs(scope, tNow)
        if (billingWait > 0L) {
            throw AiException(429, "Tài khoản/dự án AI đã chạm giới hạn thanh toán hoặc chi tiêu.", billingWait, billingLimit = true)
        }
        if (KeyRing.hasInFlight(keys, scope, tNow)) {
            throw AiException(503, "Các khóa API đang được request khác sử dụng; thử lại sau.", retryAfterMs = 500L)
        }
        throw AiException(429, "Mọi khóa $providerName đều hết lượt", KeyRing.waitMs(keys, scope, tNow), perDay = last?.perDay == true)
    }

    /**
     * Chạy [call] với một khóa Gemini còn dùng được. Khóa hết lượt (429) hay sai thì ghi vào [KeyRing] rồi đổi ngay sang khóa kế,
     * không báo lỗi nếu còn khóa khác chạy được.
     */
    fun <T> withGeminiKey(
        p: Prefs,
        scope: String,
        flow: AiErrorLog.Flow = AiErrorLog.Flow.TRANSLATE,
        call: (String) -> T,
    ): T = withKeys(p.geminiKeys(), scope, flow = flow, call = call)

    private fun geminiPost(p: Prefs, url: String, body: JSONObject, flow: AiErrorLog.Flow = AiErrorLog.Flow.TRANSLATE): String =
        withGeminiKey(p, AiRetry.sanitizeModel(p.geminiModel), flow = flow) { key ->
            post(url, body, mapOf("x-goog-api-key" to key))
        }

    /** Tắt bộ lọc nội dung của Gemini: lời thoại game hay có cảnh đánh nhau, chửi thề... mà bị chặn thì câu đó rơi sang dịch máy. */
    private val SAFETY_CATEGORIES = listOf(
        "HARM_CATEGORY_HARASSMENT", "HARM_CATEGORY_HATE_SPEECH", "HARM_CATEGORY_SEXUALLY_EXPLICIT", "HARM_CATEGORY_DANGEROUS_CONTENT",
    )
    /** Model nào đó từ chối trường safetySettings (lỗi 400) thì thôi không gửi nữa trong phiên này. */
    @Volatile private var safetyAccepted = true

    internal fun geminiBody(prompt: String, withSafety: Boolean): JSONObject {
        val cleanPrompt = AiRetry.sanitizeText(prompt, 4800)
        val body = JSONObject().put("contents", JSONArray().put(
            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", cleanPrompt)))
        ))
        body.put("generationConfig", JSONObject().put("maxOutputTokens", 512))
        if (withSafety) body.put("safetySettings", JSONArray().apply {
            for (c in SAFETY_CATEGORIES) put(JSONObject().put("category", c).put("threshold", "BLOCK_NONE"))
        })
        return body
    }

    /** Một lần gọi AI (không thử lại). Dịch câu thì dùng [translateRetry]. */
    fun translate(p: Prefs, prompt: String, forceCloud: Boolean = false): String {
        val cleanPrompt = AiRetry.sanitizeText(prompt, 4800)
        if (cleanPrompt.isEmpty()) throw AiException(400, "Nội dung gửi dịch trống sau khi làm sạch.")
        val out: String = if (forceCloud || (!p.aiAuto && p.engine == Prefs.ENGINE_CLOUD)) {
            val endpoint = cloudEndpoint(p.effectiveCloudUrl())
            val keys = p.cloudKeys()
            val model = AiRetry.sanitizeModel(p.cloudModel, stripModelsPrefix = false)
            if (!endpoint.startsWith("https://", ignoreCase = true) || keys.isEmpty() || model.isEmpty()) {
                throw AiException(400, "Cấu hình OpenAI/CloudAPI chưa hợp lệ (URL/model/khóa).")
            }
            val body = JSONObject()
                .put("model", model)
                .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", cleanPrompt)))
            val providerName = if (p.cloudUrl.isBlank() || endpoint.contains("openai.com", ignoreCase = true)) "OpenAI" else "CloudAPI"
            val r = withKeys(keys, cloudScope(p), AiErrorLog.Flow.TRANSLATE, providerName = providerName) { key ->
                post(endpoint, body, mapOf("Authorization" to "Bearer $key"), metric = "api_dich_cloud")
            }
            JSONObject(r).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        } else {
            val model = AiRetry.sanitizeModel(p.geminiModel)
            if (!model.matches(Regex("[A-Za-z0-9._-]{1,100}"))) {
                throw AiException(400, "Tên model Gemini không hợp lệ. Chỉ dùng mã model, không thêm URL hoặc tham số.")
            }
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
            val r = try {
                geminiPost(p, url, geminiBody(cleanPrompt, safetyAccepted))
            } catch (e: AiException) {
                if (safetyAccepted && AiRetry.shouldRetryWithoutSafetySettings(e.code, e.message.orEmpty())) {
                    val r2 = geminiPost(p, url, geminiBody(cleanPrompt, false))
                    safetyAccepted = false
                    r2
                } else throw e
            }
            AiRetry.geminiText(r)
        }
        val t = out.trim()
        if (t.isEmpty()) throw AiException(0, "Phản hồi rỗng")
        return t
    }

    /** Đang dịch bằng Gemini (cả chế độ AI Tự động, luôn dùng Gemini) hay bằng CloudAPI. */
    private fun usesGemini(p: Prefs): Boolean = p.aiAuto || p.engine == Prefs.ENGINE_GEMINI

    /** Dịch qua CloudAPI hết lượt: tới mốc này (mili giây) mới thử lại. Gemini thì [KeyRing] giữ mốc cho từng khóa. */
    @Volatile private var cooldownUntil = 0L

    /** Còn bao lâu nữa AI mới được thử lại sau khi hết lượt hoặc mất mạng (0 nếu đang dùng được); trong lúc đó câu dịch thẳng bằng dịch máy, khỏi chờ vô ích. */
    fun coolingMs(p: Prefs): Long {
        val netWait = networkOutageWaitMs()
        if (netWait > 0L) return netWait
        return if (usesGemini(p) && hasCloudFallback(p)) {
            if (p.geminiKeys().isEmpty()) cloudWait(p)
            else minOf(KeyRing.waitMs(p.geminiKeys(), AiRetry.sanitizeModel(p.geminiModel)), cloudWait(p))
        } else if (usesGemini(p)) KeyRing.waitMs(p.geminiKeys(), AiRetry.sanitizeModel(p.geminiModel))
        else maxOf(cloudWait(p), (cooldownUntil - System.currentTimeMillis()).coerceAtLeast(0L))
    }

    /**
     * Lõi điều phối xoay vòng Gemini → OpenAI/CloudAPI dự phòng (pure-JVM, hỗ trợ nhiều khóa).
     */
    internal fun translateWithFallback(
        geminiKeys: List<String>,
        geminiScope: String,
        cloudConfigured: Boolean,
        cloudKey: String,
        cloudScope: String,
        now: () -> Long = System::currentTimeMillis,
        callGemini: (String) -> String,
        callCloud: () -> String,
    ): String = translateWithFallbackKeys(
        geminiKeys = geminiKeys,
        geminiScope = geminiScope,
        cloudConfigured = cloudConfigured,
        cloudKeys = listOf(cloudKey),
        cloudScope = cloudScope,
        now = now,
        callGemini = callGemini,
        callCloud = { _ -> callCloud() },
    )

    internal fun translateWithFallbackKeys(
        geminiKeys: List<String>,
        geminiScope: String,
        cloudConfigured: Boolean,
        cloudKeys: List<String>,
        cloudScope: String,
        now: () -> Long = System::currentTimeMillis,
        callGemini: (String) -> String,
        callCloud: (String) -> String,
    ): String {
        val cleanKeys = KeyRing.normalizeKeys(geminiKeys)
        val cleanCloudKeys = KeyRing.normalizeKeys(cloudKeys)
        var primaryError: Exception? = null
        if (cleanKeys.isNotEmpty() && KeyRing.waitMs(cleanKeys, geminiScope, now()) == 0L) {
            try {
                return AiRetry.run(AiRetry.Plan(maxAttempts = 2), { Thread.sleep(it) }, now) {
                    withKeys(cleanKeys, geminiScope, AiErrorLog.Flow.TRANSLATE, now, "Gemini", callGemini)
                }
            } catch (e: Exception) {
                if (!cloudConfigured || !AiRetry.canFallback(e)) throw e
                primaryError = e
            }
        }
        if (cloudConfigured && cleanCloudKeys.isNotEmpty()) {
            val cWait = KeyRing.waitMs(cleanCloudKeys, cloudScope, now())
            if (cWait > 0L) throw primaryError ?: AiException(429, "OpenAI/CloudAPI đang nghỉ", cWait)
            if (primaryError != null || cleanKeys.isNotEmpty()) {
                AiErrorLog.log(
                    level = AiErrorLog.Level.INFO,
                    flow = AiErrorLog.Flow.TRANSLATE,
                    keyLabel = AiErrorLog.maskKey(cleanCloudKeys.first(), "OpenAI"),
                    httpCode = (primaryError as? AiException)?.code ?: 429,
                    summary = (primaryError?.message ?: "Mọi khóa Gemini đang nghỉ/không khả dụng"),
                    action = "Chuyển sang OpenAI/CloudAPI dự phòng",
                    now = now(),
                )
            }
            try {
                return AiRetry.run(AiRetry.Plan(maxAttempts = 2), { Thread.sleep(it) }, now) {
                    withKeys(cleanCloudKeys, cloudScope, AiErrorLog.Flow.TRANSLATE, now, "OpenAI", callCloud)
                }
            } catch (e: AiException) {
                AiErrorLog.log(
                    level = AiErrorLog.Level.WARN,
                    flow = AiErrorLog.Flow.TRANSLATE,
                    keyLabel = AiErrorLog.maskKey(cleanCloudKeys.first(), "OpenAI"),
                    httpCode = e.code,
                    summary = e.message.orEmpty().ifBlank { "OpenAI/CloudAPI lỗi ${e.code}" },
                    action = "Lùi về dịch máy",
                    now = now(),
                )
                throw e
            }
        }
        throw primaryError ?: AiException(429, "Mọi khóa Gemini đang nghỉ", KeyRing.waitMs(cleanKeys, geminiScope, now()))
    }

    /**
     * Dịch một câu: xoay vòng mọi khóa Gemini ngay trong cùng lượt gọi khi gặp 429/hỏng khóa;
     * nếu mọi khóa Gemini đều cooldown/cạn/hỏng thì tự chuyển sang OpenAI/CloudAPI (hỗ trợ xoay nhiều khóa);
     * nếu vẫn không dùng được thì ném lỗi để [TextTranslator] lùi êm về dịch trên máy (không hiện lỗi lên màn hình game).
     */
    fun translateRetry(p: Prefs, prompt: String): String {
        val cleanPrompt = AiRetry.sanitizeText(prompt, 4800)
        if (cleanPrompt.isEmpty()) throw AiException(400, "Nội dung gửi dịch trống sau khi làm sạch.")
        return requestDeduplicator.execute(translationRequestKey(p, cleanPrompt)) {
            if (usesGemini(p) && hasCloudFallback(p)) {
                val model = AiRetry.sanitizeModel(p.geminiModel)
                val cEndpoint = cloudEndpoint(p.effectiveCloudUrl())
                val cModel = AiRetry.sanitizeModel(p.cloudModel, stripModelsPrefix = false)
                return@execute translateWithFallbackKeys(
                    geminiKeys = p.geminiKeys(),
                    geminiScope = model,
                    cloudConfigured = true,
                    cloudKeys = p.cloudKeys(),
                    cloudScope = cloudScope(p),
                    callGemini = { key ->
                        if (!model.matches(Regex("[A-Za-z0-9._-]{1,100}"))) {
                            throw AiException(400, "Tên model Gemini không hợp lệ.")
                        }
                        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
                        val r = try {
                            post(url, geminiBody(cleanPrompt, safetyAccepted), mapOf("x-goog-api-key" to key))
                        } catch (e: AiException) {
                            if (safetyAccepted && AiRetry.shouldRetryWithoutSafetySettings(e.code, e.message.orEmpty())) {
                                val r2 = post(url, geminiBody(cleanPrompt, false), mapOf("x-goog-api-key" to key))
                                safetyAccepted = false
                                r2
                            } else throw e
                        }
                        AiRetry.geminiText(r)
                    },
                    callCloud = { key ->
                        val body = JSONObject()
                            .put("model", cModel)
                            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", cleanPrompt)))
                        val r = post(cEndpoint, body, mapOf("Authorization" to "Bearer $key"), metric = "api_dich_cloud")
                        JSONObject(r).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
                    },
                )
            }
            try {
                val r = AiRetry.run(AiRetry.Plan(), { Thread.sleep(it) }) { translate(p, cleanPrompt) }
                if (!usesGemini(p)) cooldownUntil = 0L
                r
            } catch (e: Exception) {
                if (!usesGemini(p) && AiRetry.kindOf(e) in setOf(AiRetry.Kind.QUOTA, AiRetry.Kind.BILLING)) {
                    val apiError = e as? AiException
                    val cooldown = if (AiRetry.kindOf(e) == AiRetry.Kind.BILLING) {
                        maxOf(60 * 60_000L, apiError?.retryAfterMs ?: 0L)
                    } else {
                        AiRetry.cooldownMs(apiError?.retryAfterMs ?: 0L)
                    }
                    if (KeyRing.waitMs(p.cloudKeys(), cloudScope(p)) > 0L) {
                        cooldownUntil = System.currentTimeMillis() + cooldown
                    }
                }
                throw e
            }
        }
    }

    /** Thử dịch một câu để kiểm tra khóa (chỉ dùng trong màn hình Cài đặt). Trả về chuỗi bắt đầu bằng "OK" nếu chạy được. */
    fun test(p: Prefs, forceCloud: Boolean = false): String = try {
        "OK: " + translate(p, prompt(p, "tiếng Anh", "", emptyList(), "Hello, how are you?"), forceCloud = forceCloud)
    } catch (e: AiException) {
        when (e.code) {
            400 -> "Lỗi 400: sai tên model hoặc yêu cầu không hợp lệ. ${e.message.orEmpty()}"
            401, 403 -> "Lỗi ${e.code}: khóa API sai hoặc không có quyền."
            404 -> "Lỗi 404: sai địa chỉ hoặc tên model."
            429 -> "Lỗi 429: hết lượt dùng, chờ rồi thử lại hoặc đổi khóa."
            else -> "Lỗi ${e.code}: ${e.message.orEmpty()}"
        }
    } catch (e: Exception) {
        "Không kết nối được: ${e.message.orEmpty()}"
    }
}
