package com.dichgame.app

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Sổ theo dõi các khóa Gemini & CloudAPI (thread-safe cho cả luồng Dịch và Thuyết minh chạy song song):
 * - Chuẩn hóa đầu vào nhiều khóa (trim, bỏ dòng trống, bỏ ký tự điều khiển/khoảng trắng thừa, khử trùng lặp).
 * - Ghi nhận khóa đang nghỉ cooldown (RPM/TPM mặc định 60 giây hoặc theo Retry-After; RPD nghỉ hết ngày theo giờ Thái Bình Dương)
 *   và khóa hỏng/không hợp lệ (BAD / INVALID) để xoay ngay sang khóa kế tiếp trong cùng một lượt gọi.
 * - Không phụ thuộc Android nên kiểm thử đơn vị trực tiếp trên JVM.
 */
object KeyRing {
    /** Khóa sai/bị thu hồi: nghỉ chừng này rồi mới thử lại (người dùng sửa khóa hoặc bấm Đặt lại thì dùng ngay). */
    const val BAD_MS = 30 * 60_000L
    /** Hết lượt RPM/TPM mà máy chủ không gửi Retry-After: nghỉ 60 giây. */
    const val DEFAULT_QUOTA_MS = 60_000L
    private const val MIN_QUOTA_MS = 1_000L
    private const val MAX_MINUTE_QUOTA_MS = 10 * 60_000L

    private val CTRL_AND_SPACE = Regex("[\\u0000-\\u0020\\u007F\\u200B-\\u200D\\u2060\\uFEFF\\u00A0]+")
    private val KEY_SPLIT = Regex("[\\r\\n,;]+")

    private val until = HashMap<String, Long>()
    private val dailyBlocked = HashSet<String>()
    private val quotaReason = HashMap<String, String>()
    private val bad = HashMap<String, Long>()
    private val badReason = HashMap<String, String>()
    private val current = HashMap<String, String>()
    /** Provider/model-wide billing cap shared by every key in the same scope. */
    private val billingUntil = HashMap<String, Long>()
    /** Keys leased to in-flight requests, independently per provider/model scope. */
    private val inFlight = HashMap<String, MutableSet<String>>()

    private fun id(key: String, scope: String) = scope + "|" + key

    enum class State { OK, QUOTA, BAD }

    /** Tình trạng một khóa: [state], [leftMs] còn lại (0 nếu đang sẵn sàng), [daily] nếu hết lượt ngày (RPD). */
    class Status(
        val state: State,
        val leftMs: Long,
        val active: Boolean,
        val daily: Boolean = false,
        val reason: String = "",
    )

    /** Chuẩn hóa một API key: bỏ khoảng trắng, ký tự điều khiển và ký tự vô hình. */
    fun normalizeKey(raw: String): String = raw.replace(CTRL_AND_SPACE, "").trim()

    /** Chuẩn hóa danh sách nhiều khóa: tách theo dòng/dấu phẩy, làm sạch, bỏ dòng trống và khử trùng lặp giữ nguyên thứ tự. */
    fun normalizeKeys(raw: Iterable<String>): List<String> {
        val out = LinkedHashSet<String>()
        for (item in raw) {
            for (part in item.split(KEY_SPLIT)) {
                val clean = normalizeKey(part)
                if (clean.isNotEmpty()) out.add(clean)
            }
        }
        return out.toList()
    }

    /** Chuẩn hóa văn bản chứa nhiều khóa (ví dụ ô nhập nhiều dòng). */
    fun normalizeKeys(raw: String): List<String> = normalizeKeys(listOf(raw))

    @Synchronized fun status(key: String, scope: String, now: Long = System.currentTimeMillis()): Status {
        val b = (bad[key] ?: 0L) - now
        if (b > 0) return Status(State.BAD, b, false, daily = false, reason = badReason[key].orEmpty())
        val billing = (billingUntil[scope] ?: 0L) - now
        if (billing > 0) return Status(State.QUOTA, billing, false, daily = false, reason = "Giới hạn thanh toán")
        val kId = id(key, scope)
        val q = (until[kId] ?: 0L) - now
        if (q > 0) return Status(State.QUOTA, q, false, daily = kId in dailyBlocked, reason = quotaReason[kId].orEmpty())
        dailyBlocked.remove(kId)
        quotaReason.remove(kId)
        return Status(State.OK, 0L, current[scope] == key)
    }

    /**
     * Atomically reserve one usable key for a request. The reservation prevents concurrent
     * callers in the same provider/model scope from selecting the same key.
     */
    @Synchronized fun acquire(keys: List<String>, scope: String, now: Long = System.currentTimeMillis()): String? {
        if (keys.isEmpty()) return null
        val busy = inFlight[scope] ?: emptySet<String>()
        val start = current[scope]?.let { keys.indexOf(it) }?.takeIf { it >= 0 } ?: 0
        for (i in keys.indices) {
            val key = keys[(start + i) % keys.size]
            if (key !in busy && status(key, scope, now).state == State.OK) {
                inFlight.getOrPut(scope) { HashSet() }.add(key)
                return key
            }
        }
        return null
    }

    /** Release a request reservation; safe to call from every success and failure path. */
    @Synchronized fun release(key: String, scope: String) {
        val busy = inFlight[scope] ?: return
        busy.remove(key)
        if (busy.isEmpty()) inFlight.remove(scope)
    }

    /** True when usable keys exist but are currently leased by other requests. */
    @Synchronized fun hasInFlight(keys: List<String>, scope: String, now: Long = System.currentTimeMillis()): Boolean {
        val busy = inFlight[scope] ?: return false
        return keys.any { it in busy && status(it, scope, now).state == State.OK }
    }

    /** Khóa dùng được cho lần gọi này, hoặc null nếu mọi khóa đang hết lượt hay sai. Khóa vừa chạy tốt được thử trước. */
    @Synchronized fun pick(keys: List<String>, scope: String, now: Long = System.currentTimeMillis()): String? {
        if (keys.isEmpty()) return null
        val start = current[scope]?.let { keys.indexOf(it) }?.takeIf { it >= 0 } ?: 0
        for (i in keys.indices) {
            val k = keys[(start + i) % keys.size]
            if (status(k, scope, now).state == State.OK) return k
        }
        return null
    }

    /** Khóa [key] gọi được: nhớ là khóa đang dùng. Trả về true nếu vừa phải đổi từ khóa khác sang khóa này. */
    @Synchronized fun success(key: String, scope: String): Boolean {
        val old = current.put(scope, key)
        return old != null && old != key
    }

    /** Khóa hết lượt tới mốc [now] + [ms]. */
    @Synchronized fun blockQuota(
        key: String,
        scope: String,
        ms: Long,
        now: Long = System.currentTimeMillis(),
        daily: Boolean = false,
        reason: String = "",
    ) {
        val kId = id(key, scope)
        val t = now + ms
        if (t > (until[kId] ?: 0L)) {
            until[kId] = t
            if (daily) dailyBlocked.add(kId) else dailyBlocked.remove(kId)
            if (reason.isNotBlank()) quotaReason[kId] = reason
        } else if (daily) {
            dailyBlocked.add(kId)
        }
    }

    /** Billing/spend caps apply to every key in the same provider/model scope. */
    @Synchronized fun blockBilling(scope: String, ms: Long, now: Long = System.currentTimeMillis()) {
        val t = now + ms
        if (t > (billingUntil[scope] ?: 0L)) billingUntil[scope] = t
    }

    @Synchronized fun billingWaitMs(scope: String, now: Long = System.currentTimeMillis()): Long =
        ((billingUntil[scope] ?: 0L) - now).coerceAtLeast(0L)

    /** Clear account-wide billing cooldowns after the user changes CloudAPI credentials. */
    @Synchronized fun clearBilling() { billingUntil.clear() }

    /** Khóa sai (hoặc bị thu hồi): bỏ qua ở mọi model. */
    @Synchronized fun blockBad(key: String, now: Long = System.currentTimeMillis(), reason: String = "") {
        bad[key] = now + BAD_MS
        if (reason.isNotBlank()) badReason[key] = reason
    }

    /** Khóa người dùng vừa sửa hoặc thêm lại thì cho dùng ngay. */
    @Synchronized fun forget(key: String) {
        bad.remove(key)
        badReason.remove(key)
        until.keys.removeAll { it.endsWith("|$key") }
        dailyBlocked.removeAll { it.endsWith("|$key") }
        quotaReason.keys.removeAll { it.endsWith("|$key") }
    }

    @Synchronized fun reset() {
        until.clear()
        dailyBlocked.clear()
        quotaReason.clear()
        bad.clear()
        badReason.clear()
        current.clear()
        inFlight.clear()
        billingUntil.clear()
    }

    /**
     * Mọi khóa đều đang nghỉ: còn bao lâu nữa khóa sớm nhất dùng lại được (mili giây). 0 nếu có khóa dùng được ngay;
     * 0 cả khi chưa có khóa nào (khi đó không có gì để chờ).
     */
    @Synchronized fun waitMs(keys: List<String>, scope: String, now: Long = System.currentTimeMillis()): Long {
        if (keys.isEmpty()) return 0L
        var best = Long.MAX_VALUE
        for (k in keys) {
            val s = status(k, scope, now)
            if (s.state == State.OK) return 0L
            if (s.leftMs < best) best = s.leftMs
        }
        return best
    }

    /** Mọi khóa đều sai (không phải hết lượt): chờ cũng vô ích, phải sửa khóa. */
    @Synchronized fun allBad(keys: List<String>, now: Long = System.currentTimeMillis()): Boolean =
        keys.isNotEmpty() && keys.all { (bad[it] ?: 0L) > now }

    /** Số khóa đang dùng được cho [scope]. */
    @Synchronized fun usable(keys: List<String>, scope: String, now: Long = System.currentTimeMillis()): Int =
        keys.count { status(it, scope, now).state == State.OK }

    // ---- đọc lỗi từ máy chủ

    /** Provider/account-wide billing caps; rotating another key in the same account will not fix these. */
    fun isBillingLimit(body: String): Boolean {
        val b = body.lowercase(Locale.ROOT)
        return listOf(
            "insufficient_quota",
            "credit_balance_exhausted",
            "billing_hard_limit_reached",
            "organization_spend_limit_exceeded",
            "project_spend_limit_exceeded",
            "billing_not_active",
        ).any { b.contains(it) }
    }

    /** Phản hồi lỗi 429 nói hạn mức theo ngày (GenerateRequestsPerDay / RPD). */
    fun isDailyQuota(body: String): Boolean {
        val b = body.lowercase(Locale.ROOT)
        return b.contains("perday") ||
            b.contains("per day") ||
            b.contains("requests_per_day") ||
            b.contains("quota_per_day") ||
            b.contains("daily limit") ||
            b.contains("daily quota") ||
            Regex("\\brpd\\b").containsMatchIn(b)
    }

    /**
     * Lỗi cho biết chính khóa này không dùng được (sai, hết hạn, bị khóa, thu hồi, sai quyền API key).
     * Lỗi 400 do payload/nội dung hoặc 403 khác không liên quan API key sẽ trả về false để không đánh dấu sai cho khóa tốt.
     */
    fun isBadKey(code: Int, body: String): Boolean {
        if (code == 401) return true
        if (code != 400 && code != 403) return false
        val b = body.lowercase(Locale.ROOT)
        if (listOf(
                "api_key_invalid",
                "api key not valid",
                "api key expired",
                "api_key_expired",
                "api key was reported as leaked",
                "reported as leaked",
                "api key is invalid",
                "invalid_api_key",
                "api_key_service_blocked",
                "api key not found",
                "api key is disabled",
                "key_invalid",
                "invalid x-goog-api-key",
                "invalid api key",
                "incorrect api key",
            ).any { b.contains(it) }
        ) return true
        if (code == 403 && (b.contains("api key") || b.contains("apikey") || b.contains("unauthenticated"))) {
            return b.contains("blocked") || b.contains("disabled") || b.contains("revoked") ||
                b.contains("denied") || b.contains("invalid") || b.contains("forbidden")
        }
        return false
    }

    /** Lỗi 400 do nội dung/payload/safety chứ không phải do hỏng API key. */
    fun isPayloadOrContentBadRequest(code: Int, body: String): Boolean =
        code == 400 && !isBadKey(code, body)

    /** Mốc 0 giờ sáng kế tiếp theo giờ Thái Bình Dương (Gemini hồi hạn mức theo ngày vào lúc đó), thêm một phút cho chắc. */
    fun nextPacificMidnight(now: Long): Long {
        val c = Calendar.getInstance(TimeZone.getTimeZone("America/Los_Angeles"))
        c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        c.add(Calendar.DAY_OF_MONTH, 1)
        return c.timeInMillis + 60_000L
    }

    /** Khóa hết lượt phải nghỉ bao lâu: tới nửa đêm Thái Bình Dương nếu hết theo ngày, không thì theo lời máy chủ (không nói thì [DEFAULT_QUOTA_MS]). */
    fun quotaBlockMs(retryAfterMs: Long, daily: Boolean, now: Long): Long = when {
        daily -> (nextPacificMidnight(now) - now).coerceAtLeast(MIN_QUOTA_MS)
        retryAfterMs > 0 -> retryAfterMs.coerceIn(MIN_QUOTA_MS, MAX_MINUTE_QUOTA_MS)
        else -> DEFAULT_QUOTA_MS
    }

    /**
     * Ghi lại kết quả lỗi [e] của một lần gọi bằng [key] ở [scope]. Trả về true nếu lỗi do chính khóa này (hết lượt hoặc sai)
     * và đã đánh dấu: nên đổi sang khóa khác ngay. False nếu lỗi khác (mạng, model, nội dung 400) thì đổi khóa cũng vô ích.
     */
    fun report(key: String, scope: String, e: AiException, now: Long = System.currentTimeMillis()): Boolean = when {
        e.badKey -> {
            blockBad(key, now, reason = "HTTP ${e.code}")
            true
        }
        e.billingLimit -> {
            blockBilling(scope, maxOf(60 * 60_000L, e.retryAfterMs), now)
            true
        }
        e.code == 429 -> {
            val ms = quotaBlockMs(e.retryAfterMs, e.perDay, now)
            val reason = if (e.perDay) "Hết lượt ngày (RPD)" else "Giới hạn tốc độ (429)"
            blockQuota(key, scope, ms, now, daily = e.perDay, reason = reason)
            true
        }
        else -> false
    }
}
