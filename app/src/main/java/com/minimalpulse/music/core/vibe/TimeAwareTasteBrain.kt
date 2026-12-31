package com.minimalpulse.music.core.vibe

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.minimalpulse.music.domain.model.Track
import org.json.JSONObject
import java.util.Calendar

enum class TimeBucket(val key: String, val label: String) {
    MORNING("morning", "Morning"),
    WORK("work", "Work"),
    DRIVE("drive", "Drive"),
    NIGHT("night", "Night")
}

enum class AudioOutputRoute(val key: String, val label: String) {
    EARBUDS("earbuds", "Earbuds"),
    SPEAKER("speaker", "Speaker")
}

/**
 * Time-Aware Taste Brain:
 * Learns listening habits by time bucket (Morning / Work / Drive / Night)
 * and audio output route (Bluetooth/Headset Earbuds vs Phone Speaker).
 * Stored locally in SharedPreferences using .apply() only — zero Room migrations.
 */
object TimeAwareTasteBrain {
    private const val PREFS_NAME = "pixel_time_taste_brain"
    private const val KEY_MOODS_JSON = "bucket_mood_counts_json"
    private const val KEY_ARTISTS_JSON = "bucket_artist_counts_json"

    fun currentBucket(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): TimeBucket {
        return when (hourOfDay) {
            in 5..11 -> TimeBucket.MORNING
            in 12..16 -> TimeBucket.WORK
            in 17..21 -> TimeBucket.DRIVE
            else -> TimeBucket.NIGHT
        }
    }

    fun detectOutputRoute(context: Context): AudioOutputRoute {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return AudioOutputRoute.SPEAKER
        val devices = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }
            .getOrDefault(emptyArray())
        val isHeadsetOrBt = devices.any { dev ->
            when (dev.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET -> true
                else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                } else {
                    false
                }
            }
        }
        return if (isHeadsetOrBt) AudioOutputRoute.EARBUDS else AudioOutputRoute.SPEAKER
    }

    fun currentPillLabel(context: Context): String {
        val bucket = currentBucket()
        val route = detectOutputRoute(context)
        return "${bucket.label} • ${route.label}"
    }

    private fun contextKey(context: Context): String {
        return "${currentBucket().key}_${detectOutputRoute(context).key}"
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun loadNestedMap(context: Context, key: String): MutableMap<String, MutableMap<String, Int>> {
        val result = mutableMapOf<String, MutableMap<String, Int>>()
        val raw = prefs(context).getString(key, null) ?: return result
        runCatching {
            val root = JSONObject(raw)
            val buckets = root.keys()
            while (buckets.hasNext()) {
                val b = buckets.next()
                val innerObj = root.optJSONObject(b) ?: continue
                val inner = mutableMapOf<String, Int>()
                val items = innerObj.keys()
                while (items.hasNext()) {
                    val item = items.next()
                    inner[item] = innerObj.optInt(item, 0).coerceAtLeast(0)
                }
                result[b] = inner
            }
        }
        return result
    }

    private fun saveNestedMap(context: Context, key: String, data: Map<String, Map<String, Int>>) {
        runCatching {
            val root = JSONObject()
            for ((bucket, items) in data) {
                val obj = JSONObject()
                items.entries
                    .sortedByDescending { it.value }
                    .take(24)
                    .forEach { (k, v) -> obj.put(k, v) }
                root.put(bucket, obj)
            }
            prefs(context).edit().putString(key, root.toString()).apply()
        }
    }

    fun recordPlay(context: Context, track: Track) {
        val fp = VibeEngine.classify(track)
        val ctxKey = contextKey(context)

        val moods = loadNestedMap(context, KEY_MOODS_JSON)
        val moodCounts = moods.getOrPut(ctxKey) { mutableMapOf() }
        val moodKey = fp.mood.name.lowercase()
        moodCounts[moodKey] = ((moodCounts[moodKey] ?: 0) + 1).coerceAtMost(500)
        saveNestedMap(context, KEY_MOODS_JSON, moods)

        val artistKey = fp.primaryArtist
        if (artistKey.isNotBlank()) {
            val artists = loadNestedMap(context, KEY_ARTISTS_JSON)
            val artistCounts = artists.getOrPut(ctxKey) { mutableMapOf() }
            artistCounts[artistKey] = ((artistCounts[artistKey] ?: 0) + 1).coerceAtMost(500)
            saveNestedMap(context, KEY_ARTISTS_JSON, artists)
        }
    }

    /**
     * Returns a gentle bonus in [0f, 1f] reflecting how strongly a track fits the
     * user's learned listening habit for the current time bucket and audio output.
     */
    fun contextBonus(context: Context, track: Track): Float {
        val fp = VibeEngine.classify(track)
        val ctxKey = contextKey(context)
        val moodCounts = loadNestedMap(context, KEY_MOODS_JSON)[ctxKey].orEmpty()
        val artistCounts = loadNestedMap(context, KEY_ARTISTS_JSON)[ctxKey].orEmpty()

        val maxMood = moodCounts.values.maxOrNull()?.coerceAtLeast(1) ?: 1
        val moodAffinity = ((moodCounts[fp.mood.name.lowercase()] ?: 0).toFloat() / maxMood.toFloat())
            .coerceIn(0f, 1f)

        val maxArtist = artistCounts.values.maxOrNull()?.coerceAtLeast(1) ?: 1
        val artistAffinity = if (fp.primaryArtist.isNotBlank()) {
            ((artistCounts[fp.primaryArtist] ?: 0).toFloat() / maxArtist.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val bucketDefaultMood = when (currentBucket()) {
            TimeBucket.MORNING -> if (fp.mood == VibeMood.DEVOTIONAL || fp.mood == VibeMood.CHILL || fp.mood == VibeMood.ROMANTIC) 0.35f else 0.10f
            TimeBucket.WORK -> if (fp.mood == VibeMood.CHILL || fp.mood == VibeMood.ROMANTIC) 0.35f else 0.10f
            TimeBucket.DRIVE -> if (fp.mood == VibeMood.PARTY || fp.mood == VibeMood.ENERGETIC) 0.35f else 0.15f
            TimeBucket.NIGHT -> if (fp.mood == VibeMood.SAD || fp.mood == VibeMood.CHILL || fp.mood == VibeMood.ROMANTIC) 0.40f else 0.05f
        }

        val learned = 0.65f * moodAffinity + 0.35f * artistAffinity
        return if (moodCounts.isEmpty() && artistCounts.isEmpty()) bucketDefaultMood else learned.coerceIn(0f, 1f)
    }

    fun rankForRightNow(context: Context, tracks: List<Track>, limit: Int = 12): List<Track> {
        return tracks
            .distinctBy { it.id }
            .sortedByDescending { contextBonus(context, it) }
            .take(limit)
    }
}
