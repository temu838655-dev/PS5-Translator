package com.dichgame.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSpeechRequestTest {
    @Test fun ttsUsesVerbatimTranscriptAndStructuredStyleMetadata() {
        val body = AiSpeech.generateBody("Đừng đi!", "urgent, tense", "Kore")
        val part = body.getJSONArray("contents").getJSONObject(0)
            .getJSONArray("parts").getJSONObject(0)

        assertEquals("Đừng đi!", part.getString("text"))
        assertFalse(part.getString("text").contains("Đọc chính xác"))
        assertEquals("urgent, tense", part.getJSONObject("speechMetadata").getString("style"))
        assertEquals("AUDIO", body.getJSONObject("generationConfig")
            .getJSONArray("responseModalities").getString(0))
        assertEquals("Kore", body.getJSONObject("generationConfig")
            .getJSONObject("speechConfig").getJSONObject("voiceConfig")
            .getJSONObject("prebuiltVoiceConfig").getString("voiceName"))
    }

    @Test fun ttsOmitsEmptyStyleMetadata() {
        val body = AiSpeech.generateBody("Xin chào.", "", "Kore")
        val part = body.getJSONArray("contents").getJSONObject(0)
            .getJSONArray("parts").getJSONObject(0)
        assertEquals("Xin chào.", part.getString("text"))
        assertFalse(part.has("speechMetadata"))
        assertTrue(body.getJSONObject("generationConfig").has("speechConfig"))
    }

    private fun audioJson(b64: String) =
        """{"candidates":[{"content":{"parts":[{"inlineData":{"mimeType":"audio/pcm","data":"$b64"}}]}}]}"""

    @Test fun synthBase64WithKeysRotatesFromKey1ToKey2On429() {
        KeyRing.reset()
        AiSpeech.resetState()
        AiErrorLog.clear()
        val keys = listOf("AIzaSpeechKey1111", "AIzaSpeechKey2222")
        val seen = ArrayList<String>()
        val out = AiSpeech.synthBase64WithKeys(keys, "gemini-2.5-flash-preview-tts", "Xin chào", "calm", "Kore") { _, _, key ->
            seen.add(key)
            if (key == keys[0]) throw AiException(429, "RESOURCE_EXHAUSTED", retryAfterMs = 60_000L)
            audioJson("BASE64AUDIO==")
        }
        assertEquals("BASE64AUDIO==", out)
        assertEquals(keys, seen)
        assertEquals(KeyRing.State.QUOTA, KeyRing.status(keys[0], "gemini-2.5-flash-preview-tts").state)
        assertTrue(AiErrorLog.formatAll().contains("[THUYẾT MINH]"))
    }

    @Test fun synthBase64WithKeysRetriesWithoutSpeechMetadataOn400SchemaError() {
        KeyRing.reset()
        AiSpeech.resetState()
        AiErrorLog.clear()
        val keys = listOf("AIzaSpeechGood1111")
        val hadMetadata = ArrayList<Boolean>()
        val out = AiSpeech.synthBase64WithKeys(keys, "gemini-2.5-flash-preview-tts", "Cẩn thận!", "urgent", "Kore") { _, body, _ ->
            val part = body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0)
            val includeMeta = part.has("speechMetadata")
            hadMetadata.add(includeMeta)
            if (includeMeta) throw AiException(400, """{"error":{"message":"Unknown name 'speechMetadata'"}}""")
            audioJson("BASE64OK==")
        }
        assertEquals("BASE64OK==", out)
        assertEquals(listOf(true, false), hadMetadata)
        assertEquals(KeyRing.State.OK, KeyRing.status(keys[0], "gemini-2.5-flash-preview-tts").state)
    }
}

