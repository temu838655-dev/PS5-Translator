package com.dichgame.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiRequestTest {
    @Test fun generateContentBodyHasRequiredTextAndBoundedOutput() {
        val body = Ai.geminiBody("Translate: hello", withSafety = false)
        val contents = body.getJSONArray("contents")
        val parts = contents.getJSONObject(0).getJSONArray("parts")
        assertEquals("Translate: hello", parts.getJSONObject(0).getString("text"))
        assertEquals(512, body.getJSONObject("generationConfig").getInt("maxOutputTokens"))
        assertTrue(!body.has("safetySettings"))
    }

    @Test fun safetySettingsAreOnlyIncludedWhenRequested() {
        val body = Ai.geminiBody("hello", withSafety = true)
        assertEquals(4, body.getJSONArray("safetySettings").length())
    }

    @Test fun stripsControlCharsAndLoneSurrogatesToPrevent400BadRequest() {
        val dirty = "Hero\u0000 says\u0007: \uD800watch out!\u001F"
        val body = Ai.geminiBody(dirty, withSafety = false)
        val text = body.getJSONArray("contents").getJSONObject(0)
            .getJSONArray("parts").getJSONObject(0).getString("text")
        assertEquals("Hero says: watch out!", text)
    }
}

