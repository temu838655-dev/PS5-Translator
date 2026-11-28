package com.dichgame.app

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/** Âm thanh thô 16 bit. */
class Pcm(val data: ByteArray, val rate: Int, val channels: Int)

/**
 * Giọng đọc AI Gemini qua generateContent — chia sẻ cùng [KeyRing] xoay vòng khóa và xử lý 429/400 với luồng dịch.
 * Hàm chặn luồng, chỉ gọi từ luồng nền.
 */
object AiSpeech {
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta"
    @Volatile private var speechMetadataAccepted = true

    fun resetState() {
        speechMetadataAccepted = true
    }

    /** Đọc nguyên văn [text]. Chỉ dẫn phong cách nằm trong speechMetadata, không trộn vào transcript. */
    fun synth(p: Prefs, text: String, style: String, voiceName: String = p.aiVoice): Pcm {
        val model = AiRetry.sanitizeModel(p.ttsModel)
        if (!model.matches(Regex("[A-Za-z0-9._-]{1,100}"))) {
            throw AiException(400, "Tên model giọng Gemini không hợp lệ. Chỉ dùng mã model, không thêm URL hoặc tham số.")
        }
        val b64 = synthBase64WithKeys(
            keys = p.geminiKeys(),
            model = model,
            text = text,
            style = style,
            voiceName = voiceName,
        ) { url, body, key ->
            Ai.post(url, body, mapOf("x-goog-api-key" to key), metric = "api_giong_gemini")
        }
        return parse(Base64.decode(b64, Base64.DEFAULT))
    }

    /** Request schema chính thức: transcript nguyên văn + speechMetadata tùy chọn ở cùng TextPart. */
    internal fun generateBody(text: String, style: String, voiceName: String): JSONObject {
        val cleanText = AiRetry.sanitizeText(text, 900)
        val cleanStyle = AiRetry.sanitizeText(style, 240)
        val cleanVoice = AiRetry.sanitizeModel(voiceName, stripModelsPrefix = false).ifBlank { "Kore" }
        val part = JSONObject().put("text", cleanText)
        if (cleanStyle.isNotBlank()) part.put("speechMetadata", JSONObject().put("style", cleanStyle))
        val voice = JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", cleanVoice))
        return JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(part))))
            .put("generationConfig", JSONObject()
                .put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", JSONObject().put("voiceConfig", voice)))
    }

    /**
     * Lõi gọi TTS dùng chung [KeyRing] + [Ai.withKeys] (pure-JVM, kiểm thử đơn vị trực tiếp):
     * - Khóa 1 gặp 429 hoặc 400/401/403 hỏng khóa → đánh dấu và xoay ngay sang Khóa 2 trong cùng lượt gọi.
     * - Gặp 400 do speechMetadata không tương thích → thử lại 1 lần không kèm speechMetadata mà không đánh dấu hỏng khóa.
     */
    internal fun synthBase64WithKeys(
        keys: List<String>,
        model: String,
        text: String,
        style: String,
        voiceName: String,
        now: () -> Long = System::currentTimeMillis,
        sleep: (Long) -> Unit = { Thread.sleep(it) },
        postFn: (url: String, body: JSONObject, key: String) -> String,
    ): String {
        val cleanModel = AiRetry.sanitizeModel(model)
        if (!cleanModel.matches(Regex("[A-Za-z0-9._-]{1,100}"))) {
            throw AiException(400, "Tên model giọng Gemini không hợp lệ.")
        }
        val cleanText = AiRetry.sanitizeText(text, 900)
        if (cleanText.isEmpty()) throw AiException(400, "Câu cần thuyết minh trống sau khi làm sạch.")
        val cleanStyle = if (speechMetadataAccepted) AiRetry.sanitizeText(style, 240) else ""
        val url = "$BASE/models/$cleanModel:generateContent"

        val r = AiRetry.run(AiRetry.Plan(maxAttempts = 2, maxWaitMs = 1500L, budgetMs = 14_000L), sleep, now) {
            try {
                Ai.withKeys(keys, cleanModel, flow = AiErrorLog.Flow.SPEECH, now = now) { key ->
                    postFn(url, generateBody(cleanText, cleanStyle, voiceName), key)
                }
            } catch (e: AiException) {
                if (cleanStyle.isNotEmpty() && AiRetry.shouldRetryWithoutSpeechMetadata(e.code, e.message.orEmpty())) {
                    speechMetadataAccepted = false
                    AiErrorLog.log(
                        level = AiErrorLog.Level.INFO,
                        flow = AiErrorLog.Flow.SPEECH,
                        keyLabel = cleanModel,
                        httpCode = 400,
                        summary = "Model TTS không hỗ trợ speechMetadata",
                        action = "Gửi lại không kèm speechMetadata",
                        now = now(),
                    )
                    Ai.withKeys(keys, cleanModel, flow = AiErrorLog.Flow.SPEECH, now = now) { key ->
                        postFn(url, generateBody(cleanText, "", voiceName), key)
                    }
                } else {
                    throw e
                }
            }
        }
        val b64 = JSONObject(r).getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
            .getJSONArray("parts").getJSONObject(0).getJSONObject("inlineData").getString("data")
        if (b64.isBlank()) throw AiException(0, "Phản hồi giọng AI không có dữ liệu âm thanh.")
        return b64
    }

    private fun le16(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
    private fun le32(b: ByteArray, o: Int) = le16(b, o) or (le16(b, o + 2) shl 16)

    /** WAV (có đầu RIFF) thì bóc phần dữ liệu; không có đầu thì coi là PCM 24 kHz, mono, 16 bit. */
    fun parse(b: ByteArray): Pcm {
        val riff = b.size > 44 && b[0] == 'R'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte() && b[3] == 'F'.code.toByte()
        if (!riff) return Pcm(b, 24000, 1)
        var rate = 24000
        var ch = 1
        var pos = 12
        while (pos + 8 <= b.size) {
            val id = String(b, pos, 4, Charsets.US_ASCII)
            val len = le32(b, pos + 4)
            if (id == "fmt " && pos + 16 <= b.size) {
                ch = le16(b, pos + 10).coerceIn(1, 2)
                rate = le32(b, pos + 12)
            }
            if (id == "data") {
                val start = pos + 8
                val end = if (len <= 0 || start + len > b.size) b.size else start + len
                return Pcm(b.copyOfRange(start, end), rate, ch)
            }
            if (len < 0) break
            pos += 8 + len + (len and 1)
        }
        return Pcm(b.copyOfRange(44, b.size), rate, ch)
    }

    /** Thử đọc một câu ngắn (chỉ dùng trong màn hình Cài đặt). Trả về null nếu chạy được, ngược lại là lý do lỗi. */
    fun test(p: Prefs): String? = try {
        val r = synth(p, "Xin chào.", "")
        if (r.data.isEmpty()) "Không nhận được âm thanh." else null
    } catch (e: AiException) {
        when (e.code) {
            401, 403 -> "Lỗi ${e.code}: khóa Gemini sai hoặc không có quyền dùng giọng AI."
            404 -> "Lỗi 404: sai tên model giọng AI (${p.ttsModel})."
            429 -> "Mọi khóa Gemini đang hết lượt giọng AI (429)" + (if (e.retryAfterMs > 0) ", khóa sớm nhất dùng lại sau ${AiRetry.humanWait(e.retryAfterMs)}" else "") + "."
            else -> "Lỗi ${e.code}: ${e.message.orEmpty()}"
        }
    } catch (e: Exception) {
        "Không kết nối được: ${e.message.orEmpty()}"
    }
}
