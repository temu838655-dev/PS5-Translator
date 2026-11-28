package com.dichgame.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrAiErrorTextTest {
    @Test fun billingLimitIsNotReportedAsGeminiKeyQuota() {
        val message = ocrAiErrorText(AiException(429, "billing hard limit", billingLimit = true))
        assertTrue(message.contains("giới hạn thanh toán"))
        assertFalse(message.contains("Mọi khóa Gemini"))
    }

    @Test fun rateLimitUsesProviderNeutralWording() {
        val message = ocrAiErrorText(AiException(429, "rate limit", retryAfterMs = 30_000))
        assertTrue(message.contains("giới hạn tốc độ hoặc hết quota"))
        assertTrue(message.contains("30 giây"))
        assertFalse(message.contains("Mọi khóa Gemini"))
    }

    @Test fun authAndModelErrorsAreNotCalledQuota() {
        assertTrue(ocrAiErrorText(AiException(401, "unauthorized")).contains("khóa API sai"))
        assertTrue(ocrAiErrorText(AiException(404, "model missing")).contains("model hoặc endpoint"))
    }

    @Test fun networkAndServerErrorsHaveDistinctMessages() {
        assertTrue(ocrAiErrorText(AiException(408, "timeout")).contains("thời gian chờ"))
        assertTrue(ocrAiErrorText(AiException(503, "unavailable")).contains("HTTP 503"))
        assertTrue(ocrAiErrorText(java.io.IOException("offline")).contains("offline"))
    }

    @Test fun aiErrorLogFormatsRequiredColumnsAndMasksFullKeys() {
        AiErrorLog.clear()
        val secretKey = "AIzaSySecretFullKey9876543210"
        val entry = AiErrorLog.log(
            level = AiErrorLog.Level.WARN,
            flow = AiErrorLog.Flow.TRANSLATE,
            keyLabel = AiErrorLog.maskKey(secretKey, "Gemini", 1),
            httpCode = 429,
            summary = "Quota exceeded for key $secretKey and sk-secret12345678",
            action = "Đổi sang Khóa #2"
        )
        val line = entry.format()
        assertTrue(line.contains("[WARN]"))
        assertTrue(line.contains("[DỊCH]"))
        assertTrue(line.contains("[Khóa: Gemini #1 (...3210)]"))
        assertTrue(line.contains("[HTTP 429]"))
        assertTrue(line.contains("[Xử lý: Đổi sang Khóa #2]"))
        assertFalse(line.contains(secretKey))
        assertFalse(line.contains("sk-secret12345678"))
    }

    @Test fun overlayErrorGuardBlocksApiErrorsAndAllowsNormalGameSubtitles() {
        assertTrue(AiErrorLog.isOverlayBlockedError("HTTP 429 Too Many Requests"))
        assertTrue(AiErrorLog.isOverlayBlockedError("Lỗi API: 400 Bad Request"))
        assertTrue(AiErrorLog.isOverlayBlockedError("RESOURCE_EXHAUSTED: quota exceeded"))
        assertTrue(AiErrorLog.isOverlayBlockedError("SocketTimeoutException: timeout"))
        assertTrue(AiErrorLog.isOverlayBlockedError("Không tải được mô hình dịch."))
        assertTrue(AiErrorLog.isOverlayBlockedError("429: quota"))

        assertFalse(AiErrorLog.isOverlayBlockedError("Còn 400 vàng trong túi."))
        assertFalse(AiErrorLog.isOverlayBlockedError("429 binh lính đang tiến công thành phố!"))
        assertFalse(AiErrorLog.isOverlayBlockedError("Đừng bỏ cuộc, chúng ta sắp tới nơi rồi."))
    }

    @Test fun webSubServerDropsBlockedErrorStrings() {
        val server = WebSubServer(0)
        server.push("Xin chào chiến binh!", "sub", false)
        assertTrue(server.currentSubtitle().contains("Xin chào chiến binh!"))
        server.push("HTTP 429: RESOURCE_EXHAUSTED", "sub", false)
        assertTrue(server.currentSubtitle().contains("Xin chào chiến binh!"))
        assertFalse(server.currentSubtitle().contains("429"))
    }
}

