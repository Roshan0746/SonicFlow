package com.minimalpulse.music.core.util

import android.content.Context
import com.minimalpulse.music.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Industry-grade, zero-API-key HD Album Artwork Resolver:
 * 1. Instant URL rewrite for JioSaavn (-500x500), YouTube Music (w1000-h1000), Apple (1200x1200bb)
 * 2. iTunes Search API (country=IN) with strict title + artist scoring -> 1200x1200bb studio art
 * 3. Deezer Track Search API fallback with strict scoring -> cover_xl (1000x1000)
 * 4. Persistent SharedPreferences cache (.apply() only) so offline playback stays crisp.
 */
object ArtworkHdResolver {
    private const val PREFS_NAME = "pixel_hd_art_cache"
    private const val KEY_MAP_PREFIX = "hd_"
    private const val CONNECT_TIMEOUT_MS = 4500
    private const val READ_TIMEOUT_MS = 4500

    private val memoryCache = ConcurrentHashMap<String, String>()
    private val junkWords = listOf(
        "remix", "lofi", "lo-fi", "karaoke", "8d", "slowed",
        "reverb", "cover", "tribute", "ringtone", "instrumental", "mashup"
    )

    fun getCachedHdUrl(context: Context, trackId: String): String? {
        if (trackId.isBlank()) return null
        memoryCache[trackId]?.let { return it }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_MAP_PREFIX + trackId, null)
        if (!saved.isNullOrBlank()) {
            memoryCache[trackId] = saved
            return saved
        }
        return null
    }

    private fun saveCachedHdUrl(context: Context, trackId: String, url: String) {
        if (trackId.isBlank() || url.isBlank()) return
        memoryCache[trackId] = url
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MAP_PREFIX + trackId, url)
            .apply()
    }

    fun upgradeExistingUrl(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        var u = rawUrl.trim()
        if (u.contains("saavncdn.com", ignoreCase = true)) {
            u = u.replace(Regex("-(50x50|150x150|200x200|250x250)\\."), "-500x500.")
        }
        if (u.contains("mzstatic.com", ignoreCase = true)) {
            u = u.replace(Regex("\\d+x\\d+bb"), "1200x1200bb")
        }
        if (u.contains("googleusercontent.com", ignoreCase = true) || u.contains("ggpht.com", ignoreCase = true)) {
            u = u.replace(Regex("w\\d+-h\\d+"), "w1000-h1000")
            u = u.replace(Regex("=s\\d+"), "=s1000")
        }
        return u
    }

    private fun isAlreadyUltraHd(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.contains("1200x1200bb") ||
            url.contains("cover_xl") ||
            url.contains("1000x1000")
    }

    fun cleanQueryText(raw: String): String {
        return raw
            .replace(Regex("\\(from\\s+[^)]+\\)", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\[from\\s+[^\\]]+\\]", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("pagalworld(\\.com)?|320\\s*kbps|128\\s*kbps|official\\s*video|full\\s*song|lyrics?", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\b(feat|ft)\\.?\\s+.*$", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("[()\\[\\]_]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun primaryArtist(raw: String): String {
        return raw.split(",", "&", "feat.", "ft.", ignoreCase = true)
            .firstOrNull()
            .orEmpty()
            .trim()
    }

    private fun scoreCandidate(
        queryTitle: String,
        queryArtist: String,
        candTitle: String,
        candArtist: String,
        rawOriginalTitle: String
    ): Float {
        val qt = queryTitle.lowercase(Locale.ROOT)
        val qa = queryArtist.lowercase(Locale.ROOT)
        val ct = candTitle.lowercase(Locale.ROOT)
        val ca = candArtist.lowercase(Locale.ROOT)
        val origLower = rawOriginalTitle.lowercase(Locale.ROOT)

        // Reject unwanted remix/lofi/karaoke unless user's track title actually asks for it
        for (jw in junkWords) {
            if (ct.contains(jw) && !origLower.contains(jw)) {
                return -1f
            }
        }

        val titleScore = when {
            qt.isBlank() -> 0f
            ct == qt -> 1.0f
            ct.startsWith(qt) || qt.startsWith(ct) -> 0.85f
            ct.contains(qt) || qt.contains(ct) -> 0.72f
            else -> {
                val qWords = qt.split(" ").filter { it.length >= 3 }.toSet()
                val cWords = ct.split(" ").filter { it.length >= 3 }.toSet()
                if (qWords.isEmpty()) 0f
                else (qWords.intersect(cWords).size.toFloat() / qWords.size.toFloat()) * 0.65f
            }
        }

        val artistScore = when {
            qa.isBlank() -> 0.35f
            ca == qa -> 1.0f
            ca.contains(qa) || qa.contains(ca) -> 0.85f
            else -> {
                val qWords = qa.split(" ").filter { it.length >= 3 }.toSet()
                val cWords = ca.split(" ").filter { it.length >= 3 }.toSet()
                if (qWords.isNotEmpty() && qWords.intersect(cWords).isNotEmpty()) 0.55f else 0f
            }
        }

        return (0.62f * titleScore) + (0.38f * artistScore)
    }

    private fun httpGetString(urlStr: String): String? {
        var conn: HttpURLConnection? = null
        return runCatching {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "PixelPlayer/1.0 (Android)")
            }
            if (conn?.responseCode in 200..299) {
                conn?.inputStream?.bufferedReader()?.use { it.readText() }
            } else {
                null
            }
        }.getOrNull().also {
            runCatching { conn?.disconnect() }
        }
    }

    private fun fetchItunesHd(queryTitle: String, queryArtist: String, rawTitle: String): String? {
        val term = URLEncoder.encode("$queryTitle $queryArtist".trim(), "UTF-8")
        val body = httpGetString("https://itunes.apple.com/search?term=$term&entity=song&limit=8&country=IN")
            ?: return null
        return runCatching {
            val results = JSONObject(body).optJSONArray("results") ?: return null
            var bestScore = 0f
            var bestUrl: String? = null
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val cTitle = item.optString("trackName")
                val cArtist = item.optString("artistName")
                val art100 = item.optString("artworkUrl100")
                if (art100.isBlank()) continue
                val s = scoreCandidate(queryTitle, queryArtist, cTitle, cArtist, rawTitle)
                if (s > bestScore) {
                    bestScore = s
                    bestUrl = art100.replace(Regex("\\d+x\\d+bb"), "1200x1200bb")
                }
            }
            if (bestScore >= 0.56f) bestUrl else null
        }.getOrNull()
    }

    private fun fetchDeezerHd(queryTitle: String, queryArtist: String, rawTitle: String): String? {
        val q = URLEncoder.encode("$queryTitle $queryArtist".trim(), "UTF-8")
        val body = httpGetString("https://api.deezer.com/search/track?q=$q&limit=8")
            ?: return null
        return runCatching {
            val data = JSONObject(body).optJSONArray("data") ?: return null
            var bestScore = 0f
            var bestUrl: String? = null
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val cTitle = item.optString("title")
                val cArtist = item.optJSONObject("artist")?.optString("name").orEmpty()
                val album = item.optJSONObject("album")
                val coverXl = album?.optString("cover_xl").orEmpty()
                    .ifBlank { album?.optString("cover_big").orEmpty() }
                if (coverXl.isBlank()) continue
                val s = scoreCandidate(queryTitle, queryArtist, cTitle, cArtist, rawTitle)
                if (s > bestScore) {
                    bestScore = s
                    bestUrl = coverXl
                }
            }
            if (bestScore >= 0.56f) bestUrl else null
        }.getOrNull()
    }

    suspend fun resolveHdArtwork(context: Context, track: Track): String? = withContext(Dispatchers.IO) {
        val cached = getCachedHdUrl(context, track.id)
        if (!cached.isNullOrBlank()) return@withContext cached

        val rewritten = upgradeExistingUrl(track.artworkUrl)
        if (isAlreadyUltraHd(rewritten)) {
            if (rewritten != null) saveCachedHdUrl(context, track.id, rewritten)
            return@withContext rewritten
        }

        val cleanTitle = cleanQueryText(track.title)
        val cleanArtist = primaryArtist(cleanQueryText(track.artist))
        if (cleanTitle.length >= 2) {
            fetchItunesHd(cleanTitle, cleanArtist, track.title)?.let { hd ->
                saveCachedHdUrl(context, track.id, hd)
                return@withContext hd
            }
            fetchDeezerHd(cleanTitle, cleanArtist, track.title)?.let { hd ->
                saveCachedHdUrl(context, track.id, hd)
                return@withContext hd
            }
        }

        rewritten
    }
}
