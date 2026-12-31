package com.minimalpulse.music.core.prefs

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.minimalpulse.music.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class HealthPingResult(
    val ok: Boolean,
    val message: String
)

object PlayerSettingsPreferences {
    private const val PREFS_NAME = "pixel_player_prefs"
    private const val KEY_EXTERNAL_EQ = "external_eq_enabled"
    private const val KEY_AUTO_MATCH_ART = "auto_match_album_art"
    private const val KEY_GAPLESS = "gapless_enabled"
    private const val KEY_CROSSFADE_SEC = "crossfade_sec"
    private const val KEY_AUTOMIX_MODE = "automix_mode"
    private const val KEY_APP_TOUR_DONE = "app_tour_done"
    private const val KEY_BACKEND_URL = "backend_url"
    private const val KEY_HIDE_SHORT_CLIPS = "hide_short_clips"
    private const val KEY_BT_AUTO_RESUME = "bt_auto_resume"
    private const val KEY_AUTO_DL_PLAYLIST = "auto_dl_playlist"
    private const val KEY_AUTO_SAVE_30S = "auto_save_30s"
    private const val KEY_AUTO_OFFLINE_WIFI = "auto_offline_wifi_only"
    private const val KEY_SMART_AUTOPLAY = "smart_autoplay_enabled"
    private const val KEY_AUDIO_QUALITY = "audio_quality"
    private const val KEY_OFFLINE_ONLY = "offline_only_mode"
    private const val KEY_OFFLINE_STORAGE_CAP_MB = "offline_storage_cap_mb"
    private const val KEY_DOWNLOAD_NOTIF_MODE = "download_notif_mode"
    private const val KEY_SOFT_VOLUME_PCT = "soft_volume_pct"
    const val ACTION_SOFT_VOLUME_CHANGED = "com.minimalpulse.music.action.SOFT_VOLUME_CHANGED"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isOfflineOnlyEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_OFFLINE_ONLY, false)

    fun setOfflineOnlyEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_OFFLINE_ONLY, enabled).apply()
    }

    /**
     * In-app fine-grained soft volume attenuation in 2% steps (10..100%).
     * Lets users dial volume smoothly below Android hardware step 1 on loud Bluetooth earbuds.
     */
    fun getSoftVolumePercent(context: Context): Int =
        prefs(context).getInt(KEY_SOFT_VOLUME_PCT, 100).coerceIn(10, 100)

    fun setSoftVolumePercent(context: Context, percent: Int) {
        val clamped = percent.coerceIn(10, 100)
        prefs(context).edit().putInt(KEY_SOFT_VOLUME_PCT, clamped).apply()
    }

    /**
     * Perceptual logarithmic-like gain multiplier (x^1.75) so low percentages feel gentle and even.
     */
    fun getEffectiveVolumeMultiplier(context: Context): Float {
        val pct = getSoftVolumePercent(context)
        if (pct >= 100) return 1f
        val norm = (pct / 100.0).coerceIn(0.10, 1.0)
        return Math.pow(norm, 1.75).toFloat().coerceIn(0.018f, 1f)
    }

    /**
     * Offline storage cap in MB: 2048 (2 GB), 5120 (5 GB), 10240 (10 GB), or 0 (Unlimited).
     */
    fun getOfflineStorageCapMb(context: Context): Int =
        prefs(context).getInt(KEY_OFFLINE_STORAGE_CAP_MB, 0).coerceAtLeast(0)

    /**
     * Download notification policy: "ERRORS_ONLY" (default), "OFF" (100% silent), or "ALL".
     */
    fun getDownloadNotifMode(context: Context): String {
        val raw = prefs(context).getString(KEY_DOWNLOAD_NOTIF_MODE, "ERRORS_ONLY") ?: "ERRORS_ONLY"
        return when (raw.uppercase()) {
            "OFF" -> "OFF"
            "ALL" -> "ALL"
            else -> "ERRORS_ONLY"
        }
    }

    fun setDownloadNotifMode(context: Context, mode: String) {
        val normalized = when (mode.uppercase()) {
            "OFF" -> "OFF"
            "ALL" -> "ALL"
            else -> "ERRORS_ONLY"
        }
        prefs(context).edit().putString(KEY_DOWNLOAD_NOTIF_MODE, normalized).apply()
    }

    fun setOfflineStorageCapMb(context: Context, capMb: Int) {
        val normalized = when (capMb) {
            2048, 5120, 10240, 0 -> capMb
            else -> if (capMb <= 0) 0 else capMb
        }
        prefs(context).edit().putInt(KEY_OFFLINE_STORAGE_CAP_MB, normalized).apply()
    }

    fun isExternalEqEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_EXTERNAL_EQ, true)

    fun setExternalEqEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_EXTERNAL_EQ, enabled).apply()
    }

    fun isAutoMatchArtEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_MATCH_ART, true)

    fun setAutoMatchArtEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_MATCH_ART, enabled).apply()
    }

    fun isGaplessEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_GAPLESS, true)

    fun setGaplessEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_GAPLESS, enabled).apply()
    }

    fun getCrossfadeSec(context: Context): Int =
        prefs(context).getInt(KEY_CROSSFADE_SEC, 4).coerceIn(0, 12)

    fun setCrossfadeSec(context: Context, sec: Int) {
        prefs(context).edit().putInt(KEY_CROSSFADE_SEC, sec.coerceIn(0, 12)).apply()
    }

    fun getAutomixMode(context: Context): String {
        val raw = prefs(context).getString(KEY_AUTOMIX_MODE, "AUTO") ?: "AUTO"
        return when (raw.uppercase()) {
            "FAST" -> "FAST"
            "SMOOTH" -> "SMOOTH"
            else -> "AUTO"
        }
    }

    fun setAutomixMode(context: Context, mode: String) {
        val normalized = when (mode.uppercase()) {
            "FAST" -> "FAST"
            "SMOOTH" -> "SMOOTH"
            else -> "AUTO"
        }
        prefs(context).edit().putString(KEY_AUTOMIX_MODE, normalized).apply()
    }

    fun isAppTourCompleted(context: Context): Boolean =
        prefs(context).getBoolean(KEY_APP_TOUR_DONE, false)

    fun setAppTourCompleted(context: Context, done: Boolean) {
        prefs(context).edit().putBoolean(KEY_APP_TOUR_DONE, done).apply()
    }

    fun getBackendUrl(context: Context): String {
        val raw = prefs(context).getString(KEY_BACKEND_URL, null)
        val isLegacyBackend = raw != null && (
            raw.contains(".trycloudflare.com") ||
                raw.contains("56.228.67.242")
            )
        if (isLegacyBackend) {
            val migrated = normalizeBaseUrl(BuildConfig.API_BASE_URL)
            prefs(context).edit().putString(KEY_BACKEND_URL, migrated).apply()
            return migrated
        }
        return normalizeBaseUrl(raw ?: BuildConfig.API_BASE_URL)
    }

    fun isHideShortClipsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HIDE_SHORT_CLIPS, true)

    fun setHideShortClipsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HIDE_SHORT_CLIPS, enabled).apply()
    }

    fun isBluetoothAutoResumeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BT_AUTO_RESUME, false)

    fun isAutoDownloadPlaylistEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_DL_PLAYLIST, false)

    fun setAutoDownloadPlaylistEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_DL_PLAYLIST, enabled).apply()
    }

    fun isAutoSave30sEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_SAVE_30S, false)

    fun setAutoSave30sEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_SAVE_30S, enabled).apply()
    }

    fun isAutoOfflineWifiOnly(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_OFFLINE_WIFI, false)

    fun setAutoOfflineWifiOnly(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_OFFLINE_WIFI, enabled).apply()
    }

    fun isSmartAutoplayEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SMART_AUTOPLAY, true)

    fun setSmartAutoplayEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SMART_AUTOPLAY, enabled).apply()
    }

    fun getAudioQuality(context: Context): String =
        prefs(context).getString(KEY_AUDIO_QUALITY, "HIGH") ?: "HIGH"

    fun setAudioQuality(context: Context, quality: String) {
        val normalized = when (quality.uppercase()) {
            "LOW" -> "LOW"
            "MEDIUM" -> "MEDIUM"
            else -> "HIGH"
        }
        prefs(context).edit().putString(KEY_AUDIO_QUALITY, normalized).apply()
    }

    fun isOnWifi(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    fun setBluetoothAutoResumeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BT_AUTO_RESUME, enabled).apply()
    }

    fun setBackendUrl(context: Context, url: String) {
        prefs(context).edit().putString(KEY_BACKEND_URL, normalizeBaseUrl(url)).apply()
    }

    fun normalizeBaseUrl(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ensureTrailingSlash(BuildConfig.API_BASE_URL)
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return ensureTrailingSlash(withScheme)
    }

    private fun ensureTrailingSlash(url: String): String =
        if (url.endsWith("/")) url else "$url/"

    suspend fun pingBackendHealth(rawUrl: String): HealthPingResult = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(rawUrl)
        val healthUrl = "${base}api/health"
        val client = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
        val start = System.currentTimeMillis()
        runCatching {
            val request = Request.Builder().url(healthUrl).get().build()
            client.newCall(request).execute().use { response ->
                val elapsed = System.currentTimeMillis() - start
                if (response.isSuccessful) {
                    HealthPingResult(ok = true, message = "OK • ${response.code} (${elapsed}ms)")
                } else {
                    HealthPingResult(ok = false, message = "HTTP ${response.code} (${elapsed}ms)")
                }
            }
        }.getOrElse { err ->
            HealthPingResult(ok = false, message = err.message ?: "Unreachable")
        }
    }
}
