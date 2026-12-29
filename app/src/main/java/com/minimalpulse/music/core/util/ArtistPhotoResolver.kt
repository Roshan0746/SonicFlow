package com.minimalpulse.music.core.util

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Resolves real artist portrait headshots via the free public Deezer artist search API
 * (no API key required) and caches results in SharedPreferences.
 */
object ArtistPhotoResolver {
    private const val PREFS = "pixel_artist_photos"
    private const val KEY_PREFIX = "artist_photo_"

    fun getCached(context: Context, artistName: String): String? {
        val key = normalizeKey(artistName) ?: return null
        return context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PREFIX + key, null)
            ?.takeIf { it.isNotBlank() }
    }

    fun isRealArtistPhoto(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.contains("dzcdn.net/images/artist/", ignoreCase = true)
    }

    suspend fun resolveArtistPhoto(context: Context, artistName: String): String? {
        val clean = artistName.trim()
        val key = normalizeKey(clean) ?: return null
        getCached(context, clean)?.let { return it }

        return withContext(Dispatchers.IO) {
            runCatching {
                val encoded = URLEncoder.encode(clean, "UTF-8")
                val url = URL("https://api.deezer.com/search/artist?q=$encoded&limit=1")
                val conn = (url.openConnection() as? HttpURLConnection) ?: return@runCatching null
                conn.connectTimeout = 4000
                conn.readTimeout = 5000
                conn.instanceFollowRedirects = true
                val code = conn.responseCode
                if (code !in 200..299) {
                    conn.disconnect()
                    return@runCatching null
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val data = JSONObject(body).optJSONArray("data") ?: return@runCatching null
                if (data.length() == 0) return@runCatching null
                val first = data.optJSONObject(0) ?: return@runCatching null
                val foundName = first.optString("name", "").trim()
                if (foundName.isNotEmpty() && !namesLooselyMatch(clean, foundName)) {
                    return@runCatching null
                }
                val pic = first.optString("picture_big")
                    .ifBlank { first.optString("picture_medium") }
                    .ifBlank { first.optString("picture") }
                    .trim()
                if (pic.startsWith("https://")) {
                    context.applicationContext
                        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_PREFIX + key, pic)
                        .apply()
                    pic
                } else {
                    null
                }
            }.getOrNull()
        }
    }

    private fun normalizeKey(name: String): String? {
        val k = name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        return k.takeIf { it.isNotEmpty() }
    }

    private fun namesLooselyMatch(requested: String, found: String): Boolean {
        val a = requested.lowercase().trim()
        val b = found.lowercase().trim()
        if (a == b || a.contains(b) || b.contains(a)) return true
        val firstA = a.split(Regex("\\s+")).firstOrNull().orEmpty()
        val firstB = b.split(Regex("\\s+")).firstOrNull().orEmpty()
        return firstA.length >= 3 && firstA == firstB
    }
}
