package com.dichgame.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NewSettingsBehaviorTest {

    @Before
    fun setUp() {
        KeyRing.reset()
        AiErrorLog.clear()
    }

    @Test
    fun openAiFallbackRotatesAcrossMultipleKeysOn429() {
        val now = 1_700_000_000_000L
        val tried = mutableListOf<String>()
        val result = Ai.translateWithFallbackKeys(
            geminiKeys = listOf("gkey-1"),
            geminiScope = "gemini-3.5-flash-lite",
            cloudConfigured = true,
            cloudKeys = listOf("sk-key-1", "sk-key-2"),
            cloudScope = "cloud:https://api.openai.com/v1:gpt-5-mini",
            now = { now },
            callGemini = { throw AiException(429, "Rate limit exceeded", retryAfterMs = 60_000L) },
            callCloud = { key ->
                tried.add(key)
                if (key == "sk-key-1") throw AiException(429, "OpenAI RPM limit", retryAfterMs = 60_000L)
                "Xin chào"
            }
        )
        assertEquals("Xin chào", result)
        assertEquals(listOf("sk-key-1", "sk-key-2"), tried)
        assertEquals(KeyRing.State.QUOTA, KeyRing.status("sk-key-1", "cloud:https://api.openai.com/v1:gpt-5-mini", now).state)
        assertEquals(KeyRing.State.OK, KeyRing.status("sk-key-2", "cloud:https://api.openai.com/v1:gpt-5-mini", now).state)
    }

    @Test
    fun dropOldSpeechToggleControlsQueueLimit() {
        assertEquals(2, SpeechPolicy.maxPending(dropOld = true))
        assertEquals(6, SpeechPolicy.maxPending(dropOld = false))
        assertEquals(2, SpeechPolicy.systemMaxBacklog(dropOld = true))
        assertEquals(SpeechPolicy.SYSTEM_MAX_BACKLOG, SpeechPolicy.systemMaxBacklog(dropOld = false))

        val q = SpeechQueue<String>()
        val d1 = q.add("c1", 100L, SpeechPolicy.maxPending(true))
        val d2 = q.add("c2", 200L, SpeechPolicy.maxPending(true))
        val d3 = q.add("c3", 300L, SpeechPolicy.maxPending(true))
        assertTrue(d1.isEmpty())
        assertTrue(d2.isEmpty())
        assertEquals(listOf("c1"), d3)
        assertEquals(2, q.size)
        assertEquals("c2", q.peek())
    }

    @Test
    fun holdSubsControlsMinimumAndImmediateHoldDuration() {
        val pacer = SubtitlePacer()
        val shortLine = "Đi thôi!"
        val held = pacer.holdFor(shortLine, 0L, holdLong = true)
        val fast = pacer.holdFor(shortLine, 0L, holdLong = false)
        assertTrue("Expected holdLong >= 2000ms, got $held", held in 2_000L..8_000L)
        assertEquals(800L, fast)
    }
}
