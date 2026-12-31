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

data class AutoMixTrackProfile(
    val trackId: String,
    val durationMs: Long,
    val introCueMs: Long,
    val outroCueMs: Long,
    val meanVolumeDb: Float,
    val recommendedGain: Float,
    val outroEnergy: String,
    val recommendedFadeSec: Int,
    val bpm: Float = 0f
)

data class AutoMixPlan(
    val smart: Boolean,
    val fadeDurationMs: Long,
    val nextStartMs: Long,
    val outroCueMs: Long,
    val gainOut: Float,
    val gainIn: Float,
    val mixStyle: String,
    val fromBpm: Float = 0f,
    val toBpm: Float = 0f,
    val startSpeedRatio: Float = 1f,
    val vocalSafe: Boolean = false,
    val triggerReason: String = "equal_power"
)

/**
 * Dual-layer AutoMix Brain client:
 * 1. Cloud layer: AWS EC2 FastAPI (/automix/...) backed by SQLite WAL cache.
 * 2. Local offline layer: Persistent SharedPreferences JSON store so trips in
 *    airplane mode still get exact intro/outro trim, loudness match & smart fade.
 */
object AutoMixClient {
    private const val PREFS_NAME = "pixel_player_automix_cache"
    private const val KEY_PROFILES_JSON = "track_profiles_json"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(6000, TimeUnit.MILLISECONDS)
            .writeTimeout(2500, TimeUnit.MILLISECONDS)
            .build()
    }

    @Volatile
    private var loadedFromDisk = false
    private val trackProfiles = ConcurrentHashMap<String, AutoMixTrackProfile>()
    private val pairCache = ConcurrentHashMap<String, AutoMixPlan>()
    private val inFlightIds = ConcurrentHashMap.newKeySet<String>()

    private fun baseUrl(context: Context): String {
        return PlayerSettingsPreferences.getBackendUrl(context).trimEnd('/')
    }

    private fun ensureLoaded(context: Context) {
        if (loadedFromDisk) return
        synchronized(this) {
            if (loadedFromDisk) return
            runCatching {
                val raw = context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(KEY_PROFILES_JSON, null)
                if (!raw.isNullOrBlank()) {
                    val obj = JSONObject(raw)
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val j = obj.optJSONObject(k) ?: continue
                        trackProfiles[k] = AutoMixTrackProfile(
                            trackId = k,
                            durationMs = j.optLong("duration_ms", 0L),
                            introCueMs = j.optLong("intro_cue_ms", 0L).coerceIn(0L, 6000L),
                            outroCueMs = j.optLong("outro_cue_ms", 0L).coerceAtLeast(0L),
                            meanVolumeDb = j.optDouble("mean_volume_db", -14.0).toFloat(),
                            recommendedGain = j.optDouble("recommended_gain", 1.0).toFloat().coerceIn(0.68f, 1.32f),
                            outroEnergy = j.optString("outro_energy", "balanced"),
                            recommendedFadeSec = j.optInt("recommended_fade_sec", 7).coerceIn(2, 12),
                            bpm = j.optDouble("bpm", 0.0).toFloat().coerceIn(0f, 240f)
                        )
                    }
                }
            }
            loadedFromDisk = true
        }
    }

    private fun persistProfile(context: Context, profile: AutoMixTrackProfile) {
        trackProfiles[profile.trackId] = profile
        synchronized(this) {
            runCatching {
                val root = JSONObject()
                for ((k, v) in trackProfiles) {
                    root.put(
                        k,
                        JSONObject().apply {
                            put("duration_ms", v.durationMs)
                            put("intro_cue_ms", v.introCueMs)
                            put("outro_cue_ms", v.outroCueMs)
                            put("mean_volume_db", v.meanVolumeDb.toDouble())
                            put("recommended_gain", v.recommendedGain.toDouble())
                            put("outro_energy", v.outroEnergy)
                            put("recommended_fade_sec", v.recommendedFadeSec)
                            put("bpm", v.bpm.toDouble())
                        }
                    )
                }
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_PROFILES_JSON, root.toString())
                    .apply()
            }
        }
    }

    private fun parseProfile(trackId: String, j: JSONObject): AutoMixTrackProfile? {
        if (!j.has("recommended_gain") && !j.has("intro_cue_ms")) return null
        return AutoMixTrackProfile(
            trackId = trackId,
            durationMs = j.optLong("duration_ms", 0L),
            introCueMs = j.optLong("intro_cue_ms", 0L).coerceIn(0L, 6000L),
            outroCueMs = j.optLong("outro_cue_ms", 0L).coerceAtLeast(0L),
            meanVolumeDb = j.optDouble("mean_volume_db", -14.0).toFloat(),
            recommendedGain = j.optDouble("recommended_gain", 1.0).toFloat().coerceIn(0.68f, 1.32f),
            outroEnergy = j.optString("outro_energy", "balanced"),
            recommendedFadeSec = j.optInt("recommended_fade_sec", 7).coerceIn(2, 12),
            bpm = j.optDouble("bpm", 0.0).toFloat().coerceIn(0f, 240f)
        )
    }

    /**
     * Pure local zero-network AutoMix plan builder (works 100% in flight mode!).
     */
    /**
     * Computes a gentle, pitch-safe tempo ratio to align incoming song's BPM with outgoing song.
     * Supports half-time / double-time matches (e.g. 70 <-> 140 BPM) and clamps to +/-12% so vocals stay natural.
     */
    fun computeStartSpeedRatio(fromBpm: Float, toBpm: Float): Float {
        if (fromBpm < 50f || toBpm < 50f) return 1f
        val candidates = listOf(
            fromBpm / toBpm,
            (fromBpm * 2f) / toBpm,
            fromBpm / (toBpm * 2f)
        )
        val best = candidates.minByOrNull { kotlin.math.abs(it - 1f) } ?: 1f
        return if (best in 0.88f..1.12f) best else 1f
    }

    fun buildLocalPlan(
        context: Context,
        fromTrackId: String,
        toTrackId: String,
        maxFadeSec: Int,
        automixMode: String = "AUTO"
    ): AutoMixPlan? {
        ensureLoaded(context)
        val f = trackProfiles[fromTrackId]
        val t = trackProfiles[toTrackId]
        if (f == null && t == null) return null

        val maxF = maxFadeSec.coerceIn(2, 12)
        val mode = automixMode.uppercase()
        val baseFadeSec = when (mode) {
            "FAST" -> minOf(maxF, 3)
            "SMOOTH" -> minOf(maxOf(maxF, 7), 12)
            else -> if (f != null) minOf(maxF, f.recommendedFadeSec) else maxF
        }
        val isVocalSafeDrop = mode == "AUTO" && (f?.outroEnergy == "soft" || f?.outroEnergy == "loud")
        val mixStyle = when (mode) {
            "FAST" -> "fast_cut"
            "SMOOTH" -> "dreamy_blend"
            else -> when (f?.outroEnergy) {
                "soft" -> "dreamy_blend"
                "loud" -> "tight_handoff"
                else -> if (f != null && t != null) "smooth_mix" else "partial_offline"
            }
        }
        val fBpm = f?.bpm ?: 0f
        val tBpm = t?.bpm ?: 0f
        val speedRatio = computeStartSpeedRatio(fBpm, tBpm)
        val trigger = when {
            mode == "FAST" -> "fast_3s"
            mode == "SMOOTH" -> "smooth_7s"
            isVocalSafeDrop -> "vocal_safe_drop"
            speedRatio != 1f -> "beat_matched"
            else -> "equal_power"
        }
        return AutoMixPlan(
            smart = f != null && t != null,
            fadeDurationMs = maxOf(2, baseFadeSec) * 1000L,
            nextStartMs = t?.introCueMs ?: 0L,
            outroCueMs = f?.outroCueMs ?: 0L,
            gainOut = f?.recommendedGain ?: 1f,
            gainIn = t?.recommendedGain ?: 1f,
            mixStyle = mixStyle,
            fromBpm = fBpm,
            toBpm = tBpm,
            startSpeedRatio = speedRatio,
            vocalSafe = isVocalSafeDrop || mode == "SMOOTH",
            triggerReason = trigger
        )
    }

    fun getCachedPair(fromId: String, toId: String): AutoMixPlan? {
        return pairCache["${fromId}__${toId}"]
    }

    fun getCachedTrackCount(context: Context): Int {
        ensureLoaded(context)
        return trackProfiles.size
    }

    /**
     * Analyzes a track on EC2 /automix/analyze (cached forever on backend SQLite)
     * AND persists the result locally on-device for offline trips.
     */
    suspend fun analyzeIfNeeded(
        context: Context,
        trackId: String,
        streamUrl: String?,
        durationMs: Long
    ) = withContext(Dispatchers.IO) {
        if (trackId.isBlank()) return@withContext
        ensureLoaded(context)
        if (trackProfiles.containsKey(trackId)) return@withContext
        if (durationMs < 20_000L && streamUrl.isNullOrBlank()) return@withContext
        if (!inFlightIds.add(trackId)) return@withContext
        try {
            // 1. Check backend cache quickly first (GET /automix/{id}) if we don't have streamUrl
            val isHttp = !streamUrl.isNullOrBlank() && streamUrl.startsWith("http")
            if (!isHttp) {
                val getReq = Request.Builder()
                    .url("${baseUrl(context)}/automix/$trackId")
                    .get()
                    .build()
                http.newCall(getReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        if (body.isNotBlank()) {
                            parseProfile(trackId, JSONObject(body))?.let {
                                persistProfile(context, it)
                            }
                        }
                    }
                }
                return@withContext
            }

            // 2. Full analyze on EC2 (computes once, cached forever in backend + local phone)
            val payload = JSONObject().apply {
                put("track_id", trackId)
                put("stream_url", streamUrl)
                put("duration_ms", durationMs.coerceAtLeast(0L))
            }.toString()
            val req = Request.Builder()
                .url("${baseUrl(context)}/automix/analyze")
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            http.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.isNotBlank()) {
                        parseProfile(trackId, JSONObject(body))?.let {
                            persistProfile(context, it)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Silent fail — app falls back cleanly to local equal-power crossfade
        } finally {
            inFlightIds.remove(trackId)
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

        // Check persistent local disk store FIRST (instant offline trip performance!)
        val local = buildLocalPlan(context, fromTrackId, toTrackId, maxFadeSec)
        if (local != null && local.smart) {
            pairCache[key] = local
            return@withContext local
        }

        // Otherwise try EC2 /automix/pair (gracefully falls back to partial local plan or null)
        val remote = runCatching {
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
                AutoMixPlan(
                    smart = j.optBoolean("smart", false),
                    fadeDurationMs = j.optLong("fade_duration_ms", maxFadeSec * 1000L).coerceIn(2000L, 12000L),
                    nextStartMs = j.optLong("next_start_ms", 0L).coerceIn(0L, 6000L),
                    outroCueMs = j.optLong("outro_cue_ms", 0L).coerceAtLeast(0L),
                    gainOut = j.optDouble("gain_out", 1.0).toFloat().coerceIn(0.68f, 1.32f),
                    gainIn = j.optDouble("gain_in", 1.0).toFloat().coerceIn(0.68f, 1.32f),
                    mixStyle = j.optString("mix_style", "equal_power_fallback"),
                    fromBpm = j.optDouble("from_bpm", 0.0).toFloat().coerceIn(0f, 240f),
                    toBpm = j.optDouble("to_bpm", 0.0).toFloat().coerceIn(0f, 240f),
                    startSpeedRatio = computeStartSpeedRatio(
                        j.optDouble("from_bpm", 0.0).toFloat(),
                        j.optDouble("to_bpm", 0.0).toFloat()
                    )
                )
            }
        }.getOrNull()

        val chosen = remote ?: local
        if (chosen != null) pairCache[key] = chosen
        chosen
    }
}
