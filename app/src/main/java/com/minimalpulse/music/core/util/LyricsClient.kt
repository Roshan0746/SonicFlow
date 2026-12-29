package com.minimalpulse.music.core.util

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class LyricLine(
    val timeMs: Long,
    val text: String
)

data class TrackLyrics(
    val lines: List<LyricLine>,
    val isSynced: Boolean
)

/**
 * Free LRCLIB synced lyrics client with SharedPreferences offline caching.
 * Zero API keys required.
 */
object LyricsClient {
    private const val PREFS = "pixel_player_lyrics_cache"
    private const val MAX_CACHE_ENTRIES = 80

    fun getCached(context: Context, trackId: String): TrackLyrics? {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("lrc_$trackId", null) ?: return null
        return parseStored(raw)
    }

    suspend fun fetchLyrics(
        context: Context,
        trackId: String,
        title: String,
        artist: String,
        durationMs: Long
    ): TrackLyrics? {
        getCached(context, trackId)?.let { return it }
        val cleanTitle = cleanQuery(title)
        val cleanArtist = cleanQuery(artist.split("&", ",", "feat.", "ft.").firstOrNull().orEmpty())
        if (cleanTitle.isBlank()) return null

        return withContext(Dispatchers.IO) {
            val result = tryExactGet(cleanTitle, cleanArtist, durationMs)
                ?: trySearch("$cleanTitle $cleanArtist".trim())
                ?: trySearch(cleanTitle)
            if (result != null && result.lines.isNotEmpty()) {
                saveCache(context, trackId, result)
            }
            result
        }
    }

    private fun tryExactGet(title: String, artist: String, durationMs: Long): TrackLyrics? {
        return runCatching {
            val encT = URLEncoder.encode(title, "UTF-8")
            val encA = URLEncoder.encode(artist, "UTF-8")
            val durSec = if (durationMs > 10_000L) "&duration=${durationMs / 1000L}" else ""
            val body = httpGet("https://lrclib.net/api/get?track_name=$encT&artist_name=$encA$durSec")
                ?: return null
            extractFromJson(JSONObject(body))
        }.getOrNull()
    }

    private fun trySearch(query: String): TrackLyrics? {
        return runCatching {
            val enc = URLEncoder.encode(query, "UTF-8")
            val body = httpGet("https://lrclib.net/api/search?q=$enc") ?: return null
            val arr = JSONArray(body)
            if (arr.length() == 0) return null
            // Prefer synced lyrics if available among top 5 hits
            var plainFallback: TrackLyrics? = null
            for (i in 0 until minOf(arr.length(), 5)) {
                val obj = arr.optJSONObject(i) ?: continue
                val parsed = extractFromJson(obj) ?: continue
                if (parsed.isSynced) return parsed
                if (plainFallback == null) plainFallback = parsed
            }
            plainFallback
        }.getOrNull()
    }

    private fun extractFromJson(obj: JSONObject): TrackLyrics? {
        val synced = obj.optString("syncedLyrics", "").trim()
        if (synced.isNotEmpty() && synced != "null") {
            val parsed = parseLrc(synced)
            if (parsed.isNotEmpty()) return TrackLyrics(lines = parsed, isSynced = true)
        }
        val plain = obj.optString("plainLyrics", "").trim()
        if (plain.isNotEmpty() && plain != "null") {
            val lines = plain.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .mapIndexed { idx, txt -> LyricLine(timeMs = idx * 4_000L, text = txt) }
            if (lines.isNotEmpty()) return TrackLyrics(lines = lines, isSynced = false)
        }
        return null
    }

    private fun parseLrc(raw: String): List<LyricLine> {
        val regex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?\]\s*(.*)""")
        val out = ArrayList<LyricLine>()
        raw.lines().forEach { line ->
            val m = regex.find(line) ?: return@forEach
            val min = m.groupValues[1].toLongOrNull() ?: 0L
            val sec = m.groupValues[2].toLongOrNull() ?: 0L
            val fracStr = m.groupValues[3]
            val ms = when (fracStr.length) {
                0 -> 0L
                1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                else -> fracStr.take(3).toLongOrNull() ?: 0L
            }
            val text = m.groupValues[4].trim()
            if (text.isNotEmpty()) {
                out.add(LyricLine(timeMs = (min * 60L + sec) * 1000L + ms, text = text))
            }
        }
        return out.sortedBy { it.timeMs }
    }

    private fun httpGet(urlStr: String): String? {
        val conn = (URL(urlStr).openConnection() as? HttpURLConnection) ?: return null
        return try {
            conn.connectTimeout = 5000
            conn.readTimeout = 6000
            conn.setRequestProperty("User-Agent", "PixelPlayer-Android/1.0")
            if (conn.responseCode !in 200..299) null
            else conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun cleanQuery(raw: String): String {
        return raw
            .replace(Regex("""\([^)]*\)"""), " ")
            .replace(Regex("""\[[^\]]*\]"""), " ")
            .replace(Regex("""(?i)\b(official|video|audio|lyrics?|full song|hd|4k|from)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun saveCache(context: Context, trackId: String, lyrics: TrackLyrics) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val obj = JSONObject().apply {
            put("synced", lyrics.isSynced)
            val arr = JSONArray()
            lyrics.lines.forEach { l ->
                arr.put(JSONObject().apply {
                    put("t", l.timeMs)
                    put("x", l.text)
                })
            }
            put("lines", arr)
        }
        val editor = prefs.edit()
        val keys = prefs.all.keys.toList()
        if (keys.size >= MAX_CACHE_ENTRIES) {
            keys.take(15).forEach { editor.remove(it) }
        }
        editor.putString("lrc_$trackId", obj.toString()).apply()
    }

    private fun parseStored(raw: String): TrackLyrics? {
        return runCatching {
            val obj = JSONObject(raw)
            val synced = obj.optBoolean("synced", false)
            val arr = obj.optJSONArray("lines") ?: return null
            val lines = ArrayList<LyricLine>(arr.length())
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val txt = item.optString("x", "")
                if (txt.isNotEmpty()) lines.add(LyricLine(item.optLong("t", 0L), txt))
            }
            if (lines.isEmpty()) null else TrackLyrics(lines, synced)
        }.getOrNull()
    }
}
