package com.minimalpulse.music.data.remote

import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.domain.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Direct open Audius public API client (zero API key, no AWS backend needed).
 * Great for indie, electronic, lo-fi, and underground remixes.
 */
object AudiusApiClient {

    private val discoveryHosts = listOf(
        "https://discoveryprovider.audius.co",
        "https://discoveryprovider2.audius.co",
        "https://audius-discovery-1.cultur3stake.com"
    )

    suspend fun searchTracks(
        okHttpClient: OkHttpClient,
        query: String,
        limit: Int = 15
    ): List<Track> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(cleanQuery, StandardCharsets.UTF_8.name())

        for (host in discoveryHosts) {
            val result = runCatching {
                val url = "$host/v1/tracks/search?query=$encoded&limit=$limit&app_name=PixelPlayer"
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList<Track>()
                    val body = response.body?.string() ?: return@use emptyList<Track>()
                    parseSearchResponse(host, body)
                }
            }.getOrDefault(emptyList())

            if (result.isNotEmpty()) return@withContext result
        }
        emptyList()
    }

    private fun parseSearchResponse(host: String, rawJson: String): List<Track> {
        val root = JSONObject(rawJson)
        val data = root.optJSONArray("data") ?: return emptyList()
        val tracks = ArrayList<Track>(data.length())

        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val rawId = item.optString("id").trim()
            val title = item.optString("title").trim()
            if (rawId.isEmpty() || title.isEmpty()) continue
            if (item.optBoolean("is_streamable", true).not()) continue

            val user = item.optJSONObject("user")
            val artist = user?.optString("name")?.trim().takeUnless { it.isNullOrEmpty() }
                ?: user?.optString("handle")?.trim().takeUnless { it.isNullOrEmpty() }
                ?: "Audius Artist"

            val durationSec = item.optLong("duration", 0L).coerceAtLeast(0L)
            val artworkObj = item.optJSONObject("artwork")
            val artworkUrl = artworkObj?.optString("480x480")?.takeIf { it.isNotBlank() }
                ?: artworkObj?.optString("150x150")?.takeIf { it.isNotBlank() }

            tracks.add(
                Track(
                    id = "aud:$rawId",
                    title = title,
                    artist = artist,
                    album = "Audius",
                    durationMs = durationSec * 1000L,
                    artworkUrl = artworkUrl,
                    streamUrl = "$host/v1/tracks/$rawId/stream?app_name=PixelPlayer",
                    source = TrackSource.ONLINE
                )
            )
        }
        return tracks
    }
}
