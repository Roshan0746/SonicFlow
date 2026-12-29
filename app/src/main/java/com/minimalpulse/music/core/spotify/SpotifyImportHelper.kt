package com.minimalpulse.music.core.spotify

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class SpotifyTrackSeed(
    val title: String,
    val artist: String
)

data class SpotifyPlaylistData(
    val name: String,
    val tracks: List<SpotifyTrackSeed>
)

/**
 * Extracts public Spotify playlist metadata (playlist name + track list) from Spotify's
 * public embed page without requiring OAuth login or a Spotify API key.
 * Note: Spotify embeds typically expose up to the first 100 tracks of a public playlist.
 */
object SpotifyImportHelper {

    private val playlistUrlRegex = Regex("""(?:open\.spotify\.com/(?:intl-[a-z]{2}/)?(?:embed/)?playlist/|spotify:playlist:)([A-Za-z0-9]{15,30})""")
    private val nextDataRegex = Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL))

    fun extractPlaylistId(rawInput: String?): String? {
        if (rawInput.isNullOrBlank()) return null
        return playlistUrlRegex.find(rawInput)?.groupValues?.getOrNull(1)
    }

    suspend fun fetchPublicPlaylist(
        okHttpClient: OkHttpClient,
        rawInput: String
    ): Result<SpotifyPlaylistData> = withContext(Dispatchers.IO) {
        runCatching {
            val playlistId = extractPlaylistId(rawInput)
                ?: throw IllegalArgumentException("Invalid Spotify playlist link")

            val embedUrl = "https://open.spotify.com/embed/playlist/$playlistId"
            val request = Request.Builder()
                .url(embedUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept", "text/html,application/xhtml+xml")
                .build()

            val html = okHttpClient.newCall(request).execute().use { res ->
                if (!res.isSuccessful) {
                    throw IllegalStateException("Spotify returned HTTP ${res.code} (is the playlist public?)")
                }
                res.body?.string().orEmpty()
            }

            val nextJsonStr = nextDataRegex.find(html)?.groupValues?.getOrNull(1)
                ?: throw IllegalStateException("Could not read Spotify playlist data (make sure it is public)")

            val root = JSONObject(nextJsonStr)
            val entity = root.optJSONObject("props")
                ?.optJSONObject("pageProps")
                ?.optJSONObject("state")
                ?.optJSONObject("data")
                ?.optJSONObject("entity")
                ?: throw IllegalStateException("Playlist entity missing (private playlists cannot be imported)")

            val name = entity.optString("name").trim().ifEmpty { "Spotify Import" }
            val trackList = entity.optJSONArray("trackList")
                ?: throw IllegalStateException("No tracks found in playlist")

            val seeds = ArrayList<SpotifyTrackSeed>(trackList.length())
            for (i in 0 until trackList.length()) {
                val item = trackList.optJSONObject(i) ?: continue
                val title = item.optString("title").trim()
                val subtitle = item.optString("subtitle").trim()
                if (title.isNotEmpty()) {
                    seeds.add(
                        SpotifyTrackSeed(
                            title = title,
                            artist = subtitle.replace('\u00A0', ' ').trim()
                        )
                    )
                }
            }

            if (seeds.isEmpty()) {
                throw IllegalStateException("Playlist appears empty or private")
            }

            SpotifyPlaylistData(name = name, tracks = seeds)
        }
    }
}
