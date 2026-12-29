package com.minimalpulse.music.core.sync

import android.content.Context
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class AutoMixPlan(
    val smart: Boolean,
    val fadeDurationMs: Long,
    val nextStartMs: Long,
    val outroCueMs: Long,
    val gainOut: Float,
    val gainIn: Float,
    val mixStyle: String
)

/**
 * Lightweight client for AWS EC2 FastAPI AutoMix Brain (/automix/*).
 * Strict short timeouts + in-memory cache + 100% graceful offline fallback.
 */
object AutoMixClient {
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(4500, TimeUnit.MILLISECONDS)
            .writeTimeout(2500, TimeUnit.MILLISECONDS)
            .build()
    }
    private val pairCache = ConcurrentHashMap<String, AutoMixPlan>()
    private val analyzedIds = ConcurrentHashMap.newKeySet<String>()

    private fun baseUrl(context: Context): String {
        return PlayerSettingsPreferences.getBackendUrl(context).trimEnd('/')
    }

    fun getCachedPair(fromId: String, toId: String): AutoMixPlan? {
        return pairCache["${fromId}__${toId}"]
    }

    suspend fun analyzeIfNeeded(
        context: Context,
        trackId: String,
        streamUrl: String?,
        durationMs: Long
    ) = withContext(Dispatchers.IO) {
        if (trackId.isBlank() || durationMs < 20_000L || !analyzedIds.add(trackId)) return@withContext
        runCatching {
            val payload = JSONObject().apply {
                put("track_id", trackId)
                if (!streamUrl.isNullOrBlank()) put("stream_url", streamUrl)
                put("duration_ms", durationMs)
            }.toString()
            val req = Request.Builder()
                .url("${baseUrl(context)}/automix/analyze")
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            http.newCall(req).execute().use { /* fire-and-forget cache warm */ }
        }.onFailure {
            analyzedIds.remove(trackId)
        }
    }

    suspend fun fetchMixPlan(
        context: Context,
        fromTrackId: String,
        toTrackId: String,
        maxFadeSec: Int
    ): AutoMixPlan? = withContext(Dispatchers.IO) {
        if (fromTrackId.isBlank() || toTrackId.isBlank()) return@withContext null
        val key = "${fromTrackId}__${toTrackId}"
        pairCache[key]?.let { return@withContext it }
        runCatching {
            val payload = JSONObject().apply {
                put("from_track_id", fromTrackId)
                put("to_track_id", toTrackId)
                put("max_fade_sec", maxFadeSec.coerceIn(2, 12))
            }.toString()
            val req = Request.Builder()
                .url("${baseUrl(context)}/automix/pair")
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@withContext null
                val j = JSONObject(body)
                if (!j.optBoolean("ok", false)) return@withContext null
                val plan = AutoMixPlan(
                    smart = j.optBoolean("smart", false),
                    fadeDurationMs = j.optLong("fade_duration_ms", maxFadeSec * 1000L).coerceIn(2000L, 12000L),
                    nextStartMs = j.optLong("next_start_ms", 0L).coerceIn(0L, 6000L),
                    outroCueMs = j.optLong("outro_cue_ms", 0L).coerceAtLeast(0L),
                    gainOut = j.optDouble("gain_out", 1.0).toFloat().coerceIn(0.68f, 1.32f),
                    gainIn = j.optDouble("gain_in", 1.0).toFloat().coerceIn(0.68f, 1.32f),
                    mixStyle = j.optString("mix_style", "equal_power_fallback")
                )
                pairCache[key] = plan
                plan
            }
        }.getOrNull()
    }
}
