package com.minimalpulse.music.core.network

import android.net.Uri
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Industry-grade hedged parallel stream resolver (V92 hardened):
 * - Network-keyed URL cache (`$networkKey|$cleanId`) with expiry guard (>120s margin) & oldest-expiry eviction
 * - Single-flight deduplication that respects `forceRefresh` (never joins stale non-refresh calls)
 * - Atomic per-lane circuit breaker (3 failures -> 60s cooldown)
 * - Strict total deadline budget (never double-waits 650ms + 14s)
 * - 650ms hedged race between dual-stack and IPv4 lanes (8-thread daemon pool)
 * - Two-strike IPv4 learning + automatic `clearPreferIpv4` recovery if IPv4 degrades
 */
object HedgedStreamResolver {

    private const val HEDGE_DELAY_MS = 650L
    private const val TOTAL_TIMEOUT_MS = 14_000L
    private const val EXPIRY_SAFETY_MARGIN_MS = 120_000L
    private const val DEFAULT_CACHE_TTL_MS = 4L * 60L * 60L * 1000L
    private const val MAX_CACHE_ENTRIES = 120

    private const val BREAKER_FAILURE_THRESHOLD = 3
    private const val BREAKER_COOLDOWN_MS = 60_000L
    private const val IPV4_PROMOTE_WINS_REQUIRED = 2

    data class CachedStream(
        val url: String,
        val userAgent: String,
        val expiresAtMs: Long
    )

    private data class BreakerState(
        val failures: Int = 0,
        val openUntilMs: Long = 0L
    )

    private class LaneBreaker {
        private val state = AtomicReference(BreakerState())

        fun openUntilMs(): Long = state.get().openUntilMs

        fun isOpen(nowMs: Long = System.currentTimeMillis()): Boolean {
            val cur = state.get()
            if (cur.openUntilMs <= 0L) return false
            if (nowMs >= cur.openUntilMs) {
                state.compareAndSet(cur, BreakerState())
                return false
            }
            return true
        }

        fun recordSuccess() {
            state.set(BreakerState())
        }

        fun recordFailure() {
            while (true) {
                val cur = state.get()
                val nextFailures = cur.failures + 1
                val next = if (nextFailures >= BREAKER_FAILURE_THRESHOLD) {
                    BreakerState(failures = 0, openUntilMs = System.currentTimeMillis() + BREAKER_COOLDOWN_MS)
                } else {
                    BreakerState(failures = nextFailures, openUntilMs = cur.openUntilMs)
                }
                if (state.compareAndSet(cur, next)) return
            }
        }
    }

    private data class InFlightEntry(
        val future: CompletableFuture<CachedStream?>,
        val isRefresh: Boolean
    )

    private val defaultBreaker = LaneBreaker()
    private val ipv4Breaker = LaneBreaker()
    private val urlCache = ConcurrentHashMap<String, CachedStream>()
    private val inFlight = ConcurrentHashMap<String, InFlightEntry>()
    private val ipv4WinCounts = ConcurrentHashMap<String, AtomicInteger>()
    private val ipv4FailCounts = ConcurrentHashMap<String, AtomicInteger>()

    private val executor = Executors.newFixedThreadPool(8) { runnable ->
        Thread(runnable, "pp-hedged-resolve").apply { isDaemon = true }
    }

    private fun cacheKey(networkKey: String, cleanId: String): String = "$networkKey|$cleanId"

    fun getCached(cleanId: String, networkKey: String = NetworkProfileStore.currentNetworkKey()): CachedStream? {
        val key = cacheKey(networkKey, cleanId)
        val entry = urlCache[key] ?: return null
        val remaining = entry.expiresAtMs - System.currentTimeMillis()
        return if (remaining > EXPIRY_SAFETY_MARGIN_MS) {
            entry
        } else {
            urlCache.remove(key)
            null
        }
    }

    fun putCached(
        cleanId: String,
        url: String,
        userAgent: String,
        networkKey: String = NetworkProfileStore.currentNetworkKey()
    ) {
        val key = cacheKey(networkKey, cleanId)
        if (urlCache.size >= MAX_CACHE_ENTRIES) {
            val now = System.currentTimeMillis()
            urlCache.entries.removeIf { it.value.expiresAtMs - now <= EXPIRY_SAFETY_MARGIN_MS }
            if (urlCache.size >= MAX_CACHE_ENTRIES) {
                val oldestKey = urlCache.entries.minByOrNull { it.value.expiresAtMs }?.key
                if (oldestKey != null) urlCache.remove(oldestKey)
            }
        }
        val expiresAt = parseExpiryMs(url) ?: (System.currentTimeMillis() + DEFAULT_CACHE_TTL_MS)
        urlCache[key] = CachedStream(
            url = url,
            userAgent = userAgent,
            expiresAtMs = expiresAt
        )
    }

    fun invalidate(cleanId: String) {
        urlCache.entries.removeIf { it.key.endsWith("|$cleanId") }
    }

    /**
     * Resolves a stream using single-flight deduplication and hedged dual-stack vs IPv4 racing.
     */
    fun resolveBlocking(
        cleanId: String,
        forceRefresh: Boolean = false,
        resolveOnLane: (preferIpv4: Boolean) -> Pair<String, String>?
    ): Pair<String, String>? {
        if (cleanId.isBlank()) return null
        val networkKey = NetworkProfileStore.currentNetworkKey()
        val key = cacheKey(networkKey, cleanId)

        if (!forceRefresh) {
            getCached(cleanId, networkKey)?.let { cached ->
                return cached.url to cached.userAgent
            }
        } else {
            urlCache.remove(key)
        }

        val myFuture = CompletableFuture<CachedStream?>()
        val myEntry = InFlightEntry(myFuture, isRefresh = forceRefresh)
        val existing = if (forceRefresh) {
            val cur = inFlight[key]
            if (cur != null && cur.isRefresh) {
                cur
            } else {
                inFlight[key] = myEntry
                null
            }
        } else {
            inFlight.putIfAbsent(key, myEntry)
        }

        if (existing != null) {
            return runCatching {
                existing.future.get(TOTAL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                    ?.let { it.url to it.userAgent }
            }.getOrNull()
        }

        return try {
            val winner = executeHedgedRace(networkKey, resolveOnLane)
            if (winner != null) {
                putCached(cleanId, winner.first, winner.second, networkKey)
                val cached = getCached(cleanId, networkKey) ?: CachedStream(
                    url = winner.first,
                    userAgent = winner.second,
                    expiresAtMs = System.currentTimeMillis() + DEFAULT_CACHE_TTL_MS
                )
                myFuture.complete(cached)
            } else {
                myFuture.complete(null)
            }
            winner
        } catch (t: Throwable) {
            myFuture.complete(null)
            null
        } finally {
            inFlight.remove(key, myEntry)
        }
    }

    private fun executeHedgedRace(
        networkKey: String,
        resolveOnLane: (preferIpv4: Boolean) -> Pair<String, String>?
    ): Pair<String, String>? {
        val nowMs = System.currentTimeMillis()
        val defaultOpen = defaultBreaker.isOpen(nowMs)
        val ipv4Open = ipv4Breaker.isOpen(nowMs)
        val preferIpv4First = NetworkProfileStore.shouldPreferIpv4(networkKey)

        val primaryIsIpv4 = when {
            defaultOpen && ipv4Open -> ipv4Breaker.openUntilMs() < defaultBreaker.openUntilMs()
            preferIpv4First && !ipv4Open -> true
            !preferIpv4First && defaultOpen && !ipv4Open -> true
            else -> false
        }
        val secondaryIsIpv4 = !primaryIsIpv4

        val deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TOTAL_TIMEOUT_MS)
        val winner = CompletableFuture<Pair<String, String>?>()
        val remainingLanes = AtomicInteger(2)
        val secondaryStarted = AtomicBoolean(false)

        fun launchLane(useIpv4: Boolean) {
            val breaker = if (useIpv4) ipv4Breaker else defaultBreaker
            executor.execute {
                if (winner.isDone) {
                    if (remainingLanes.decrementAndGet() == 0) winner.complete(null)
                    return@execute
                }
                val result = runCatching { resolveOnLane(useIpv4) }.getOrNull()
                if (result != null) {
                    breaker.recordSuccess()
                    val firstToWin = winner.complete(result)
                    if (firstToWin) {
                        if (useIpv4 && !primaryIsIpv4) {
                            val wins = ipv4WinCounts.computeIfAbsent(networkKey) { AtomicInteger(0) }.incrementAndGet()
                            ipv4FailCounts.remove(networkKey)
                            if (wins >= IPV4_PROMOTE_WINS_REQUIRED) {
                                NetworkProfileStore.markPreferIpv4(networkKey)
                            }
                        } else if (!useIpv4 && primaryIsIpv4) {
                            val fails = ipv4FailCounts.computeIfAbsent(networkKey) { AtomicInteger(0) }.incrementAndGet()
                            ipv4WinCounts.remove(networkKey)
                            if (fails >= IPV4_PROMOTE_WINS_REQUIRED) {
                                NetworkProfileStore.clearPreferIpv4(networkKey)
                            }
                        }
                    }
                } else {
                    breaker.recordFailure()
                    if (secondaryStarted.compareAndSet(false, true)) {
                        launchLane(secondaryIsIpv4)
                    }
                }
                if (remainingLanes.decrementAndGet() == 0 && !winner.isDone) {
                    winner.complete(null)
                }
            }
        }

        // Launch Lane A immediately
        launchLane(primaryIsIpv4)

        // Wait up to HEDGE_DELAY_MS before launching Lane B backup
        val earlyResult = runCatching {
            winner.get(HEDGE_DELAY_MS, TimeUnit.MILLISECONDS)
        }.getOrNull()
        if (earlyResult != null) return earlyResult

        if (!winner.isDone && secondaryStarted.compareAndSet(false, true)) {
            launchLane(secondaryIsIpv4)
        }

        val remainingMs = TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime()).coerceAtLeast(100L)
        return runCatching {
            winner.get(remainingMs, TimeUnit.MILLISECONDS)
        }.getOrNull()
    }

    private fun parseExpiryMs(url: String): Long? = runCatching {
        val exp = Uri.parse(url).getQueryParameter("expire")?.toLongOrNull() ?: return@runCatching null
        if (exp > 1_000_000_000L) exp * 1000L else null
    }.getOrNull()
}
