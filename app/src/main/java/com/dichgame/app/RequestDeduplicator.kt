package com.dichgame.app

import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask

/**
 * Shares one in-flight computation for equal keys and optionally suppresses duplicate
 * back-to-back calls within [recentTtlMs] (0 disables recent-result caching).
 */
internal class RequestDeduplicator<K : Any, V>(
    private val recentTtlMs: Long = 0L,
    private val maxRecent: Int = 64,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class Recent<V>(val value: V, val expiresAt: Long)

    private val inFlight = ConcurrentHashMap<K, FutureTask<V>>()
    private val recent = ConcurrentHashMap<K, Recent<V>>()

    fun execute(key: K, call: () -> V): V {
        if (recentTtlMs > 0L) {
            val now = clock()
            recent[key]?.let { hit ->
                if (now < hit.expiresAt) return hit.value
                recent.remove(key, hit)
            }
        }
        val created = FutureTask(Callable { call() })
        val existing = inFlight.putIfAbsent(key, created)
        val selected = existing ?: created
        if (existing == null) {
            try {
                created.run()
            } finally {
                inFlight.remove(key, created)
            }
        }
        val result = try {
            selected.get()
        } catch (e: ExecutionException) {
            val cause = e.cause
            if (cause is Exception) throw cause
            throw e
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw e
        }
        if (recentTtlMs > 0L && existing == null) {
            val now = clock()
            if (recent.size >= maxRecent) {
                recent.entries.removeIf { it.value.expiresAt <= now }
                if (recent.size >= maxRecent) recent.clear()
            }
            recent[key] = Recent(result, now + recentTtlMs)
        }
        return result
    }

    fun clear() {
        recent.clear()
    }

    fun inFlightCount(): Int = inFlight.size
}
