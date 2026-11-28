package com.dichgame.app

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Nhật ký riêng cho luồng Dịch / Thuyết minh / OCR:
 * - Lưu vòng trong RAM (tối đa 250 dòng) + tệp xoay vòng nhẹ trong bộ nhớ riêng của app.
 * - Tuyệt đối không lộ khóa API đầy đủ (chỉ hiện nhãn + 4 ký tự cuối và tự che token trong nội dung lỗi).
 * - Cung cấp bộ lọc [isOverlayBlockedError] để chặn tuyệt đối mọi chuỗi lỗi lọt ra màn hình game / TV / WebSubServer.
 */
object AiErrorLog {
    private const val FILE_NAME = "dg-ai-errors.log"
    private const val MAX_ENTRIES = 250
    private const val MAX_FILE_BYTES = 64 * 1024

    enum class Level { INFO, WARN, ERROR }

    enum class Flow(val label: String) {
        TRANSLATE("DỊCH"),
        SPEECH("THUYẾT MINH"),
        OCR("OCR"),
    }

    data class Entry(
        val timestampMs: Long,
        val level: Level,
        val flow: Flow,
        val keyLabel: String,
        val httpCode: Int,
        val summary: String,
        val action: String,
    ) {
        fun format(): String {
            val time = synchronized(TIME_FMT) { TIME_FMT.format(Date(timestampMs)) }
            val keyPart = keyLabel.ifBlank { "Không có" }
            val httpPart = if (httpCode > 0) "HTTP $httpCode" else "HTTP -"
            val sumPart = summary.ifBlank { "Không rõ nguyên nhân" }
            val actPart = action.ifBlank { "Ghi nhận" }
            return "[$time] | [${level.name}] | [${flow.label}] | [Khóa: $keyPart] | [$httpPart] | [$sumPart] | [Xử lý: $actPart]"
        }
    }

    private val TIME_FMT = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val SECRET_AIZA = Regex("AIza[0-9A-Za-z_\\-]{10,}")
    private val SECRET_SK = Regex("\\bsk-[0-9A-Za-z_\\-]{8,}")
    private val SECRET_BEARER = Regex("(?i)Bearer\\s+[0-9A-Za-z._\\-]{8,}")
    private val SECRET_PARAM = Regex("(?i)([?&](?:key|api_key|token)=)[0-9A-Za-z._\\-]{8,}")
    private val CTRL_CHARS = Regex("[\\u0000-\\u001F\\u007F]")

    // Các mẫu nhận diện chuỗi báo lỗi kỹ thuật/API để chặn tuyệt đối khỏi phụ đề game, TV và WebSubServer.
    private val BLOCKED_ERROR_PATTERNS = listOf(
        Regex("(?i)\\bHTTP\\s*[45]\\d\\d\\b"),
        Regex("(?i)\\b(?:lỗi|error)\\s*(?:api|http)?\\s*[:\\-]?\\s*(?:400|401|403|404|408|429|500|502|503|504)\\b"),
        Regex("(?i)\\b(?:RESOURCE_EXHAUSTED|API_KEY_INVALID|INVALID_ARGUMENT|PERMISSION_DENIED|UNAUTHENTICATED)\\b"),
        Regex("(?i)\\b(?:AiException|IOException|SocketTimeoutException|UnknownHostException|SSLHandshakeException|Exception:)\\b"),
        Regex("(?i)\\b(?:rate\\s*limit|quota\\s*exceeded|too\\s*many\\s*requests|bad\\s*request|insufficient_quota)\\b"),
        Regex("(?i)(?:lỗi\\s*api|ai\\s*lỗi|giọng\\s*ai\\s*lỗi|nhà\\s*cung\\s*cấp\\s*ai|gemini\\s*từ\\s*chối|khóa\\s*(?:ai|gemini|api)\\s*(?:sai|hỏng|hết)|mọi\\s*khóa\\s*gemini)"),
        Regex("(?i)(?:không\\s*tải\\s*được\\s*mô\\s*hình|không\\s*lấy\\s*được\\s*khung\\s*hình|không\\s*dịch\\s*được\\s*:|không\\s*kết\\s*nối\\s*được\\s*dịch\\s*vụ\\s*ai|bộ\\s*đọc\\s*chữ\\s*đã\\s*dừng)"),
        Regex("(?i)(?:tài\\s*khoản\\s*hoặc\\s*dự\\s*án\\s*ai\\s*đã\\s*chạm\\s*giới\\s*hạn|tạm\\s*dịch\\s*bằng\\s*dịch\\s*máy|đang\\s*dùng\\s*dịch\\s*máy)"),
        Regex("(?i)^\\s*(?:400|401|403|429|500|502|503|504)\\s*(?:[:\\-]|bad\\s*request|quota|timeout|error)"),
    )

    private val lock = Any()
    private val ring = ArrayDeque<Entry>(MAX_ENTRIES)
    @Volatile private var logFile: File? = null

    fun init(ctx: Context) {
        val f = File(ctx.applicationContext.filesDir, FILE_NAME)
        synchronized(lock) {
            logFile = f
        }
    }

    /** Tạo nhãn khóa an toàn: chỉ giữ tên nhà cung cấp, số thứ tự (nếu có) và 4 ký tự cuối. */
    fun maskKey(key: String, provider: String = "Gemini", index: Int? = null): String {
        val clean = key.trim()
        val tail = when {
            clean.isEmpty() -> "trống"
            clean.length <= 4 -> "...****"
            else -> "..." + clean.takeLast(4)
        }
        val num = if (index != null && index > 0) " #$index" else ""
        return "$provider$num ($tail)"
    }

    /** Che toàn bộ chuỗi giống API key / Bearer token khỏi nội dung lỗi trước khi ghi log. */
    fun scrubSecrets(raw: String): String {
        if (raw.isEmpty()) return ""
        var s = raw
            .replace(SECRET_AIZA, "AIza***")
            .replace(SECRET_SK, "sk-***")
            .replace(SECRET_BEARER, "Bearer ***")
            .replace(SECRET_PARAM, "$1***")
            .replace(CTRL_CHARS, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (s.length > 260) s = s.take(260) + "…"
        return s
    }

    /**
     * Trả về true nếu [text] trông giống thông báo lỗi API/hệ thống và KHÔNG ĐƯỢC PHÉP hiển thị trên
     * overlay phụ đề game, TV hoặc WebSubServer.
     */
    fun isOverlayBlockedError(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        return BLOCKED_ERROR_PATTERNS.any { it.containsMatchIn(t) }
    }

    fun log(
        level: Level,
        flow: Flow,
        keyLabel: String = "",
        httpCode: Int = 0,
        summary: String,
        action: String = "",
        now: Long = System.currentTimeMillis(),
    ): Entry {
        val entry = Entry(
            timestampMs = now,
            level = level,
            flow = flow,
            keyLabel = scrubSecrets(keyLabel),
            httpCode = httpCode,
            summary = scrubSecrets(summary),
            action = scrubSecrets(action),
        )
        val line = entry.format()
        synchronized(lock) {
            while (ring.size >= MAX_ENTRIES) ring.removeFirst()
            ring.addLast(entry)
            appendFileLocked(line)
        }
        return entry
    }

    fun record(
        level: Level,
        flow: Flow,
        keyLabel: String = "",
        httpCode: Int = 0,
        summary: String,
        action: String = "",
        now: Long = System.currentTimeMillis(),
    ): Entry = log(level, flow, keyLabel, httpCode, summary, action, now)

    /** Danh sách nhật ký mới nhất lên đầu. */
    fun entries(limit: Int = MAX_ENTRIES): List<Entry> = synchronized(lock) {
        if (ring.isEmpty()) emptyList() else ring.asReversed().take(limit.coerceAtLeast(1))
    }

    fun count(): Int = synchronized(lock) { ring.size }

    /** Trả về các dòng nhật ký đã định dạng (mới nhất lên đầu), tự đọc lại tệp nếu RAM chưa có. */
    fun lines(limit: Int = MAX_ENTRIES): List<String> {
        val items = entries(limit)
        if (items.isNotEmpty()) return items.map { it.format() }
        return synchronized(lock) {
            val f = logFile
            if (f != null && f.exists()) {
                runCatching { f.readLines().filter { it.isNotBlank() }.takeLast(limit.coerceAtLeast(1)).asReversed() }
                    .getOrDefault(emptyList())
            } else emptyList()
        }
    }

    /** Xuất toàn bộ nhật ký dạng văn bản (mới nhất lên đầu) để hiển thị hoặc sao chép. */
    fun formatAll(limit: Int = MAX_ENTRIES): String = lines(limit).joinToString("\n")

    fun clear() {
        synchronized(lock) {
            ring.clear()
            runCatching { logFile?.delete() }
        }
    }

    private fun appendFileLocked(line: String) {
        val f = logFile ?: return
        runCatching {
            if (f.exists() && f.length() > MAX_FILE_BYTES) {
                val keep = f.readLines().takeLast(MAX_ENTRIES / 2)
                f.writeText(keep.joinToString("\n", postfix = "\n"))
            }
            f.appendText(line + "\n")
        }
    }
}
