package com.minimalpulse.music.data.remote

import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.domain.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class YouTubePlaylistData(
    val name: String,
    val tracks: List<Track>
)

/**
 * Direct client-side YouTube Music / YouTube public playlist importer via InnerTube browse API.
 * Returns exact Track objects (yt:<videoId>) with artwork & duration — zero fuzzy matching needed.
 */
object YouTubePlaylistImportHelper {

    private const val BROWSE_URL = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val listParamRegex = Regex("""[?&]list=([A-Za-z0-9_-]{10,80})""")
    private val rawIdRegex = Regex("""^(?:VL)?((?:PL|OLAK5uy_|RDCLAK5uy_|UU|FL)[A-Za-z0-9_-]{8,80})$""")

    fun extractPlaylistId(rawInput: String?): String? {
        if (rawInput.isNullOrBlank()) return null
        val trimmed = rawInput.trim()
        listParamRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        return rawIdRegex.find(trimmed)?.groupValues?.getOrNull(1)
    }

    suspend fun fetchPublicPlaylist(
        okHttpClient: OkHttpClient,
        rawInput: String,
        maxTracks: Int = 200
    ): Result<YouTubePlaylistData> = withContext(Dispatchers.IO) {
        runCatching {
            val playlistId = extractPlaylistId(rawInput)
                ?: throw IllegalArgumentException("Invalid YouTube Music playlist link")

            val browseId = if (playlistId.startsWith("VL")) playlistId else "VL$playlistId"
            val firstPayload = JSONObject().apply {
                put("context", buildClientContext())
                put("browseId", browseId)
            }
            val firstJson = postJson(okHttpClient, BROWSE_URL, firstPayload)

            val playlistName = extractPlaylistTitle(firstJson)
                ?.takeIf { it.isNotBlank() }
                ?: "YouTube Playlist"

            val collected = ArrayList<Track>()
            val seenIds = HashSet<String>()

            parseTracksDeep(firstJson, collected, seenIds, maxTracks)

            // Follow continuation tokens (up to 4 extra pages, maxTracks total)
            var nextToken = findContinuationToken(firstJson)
            var page = 0
            while (!nextToken.isNullOrBlank() && collected.size < maxTracks && page < 4) {
                val contPayload = JSONObject().apply {
                    put("context", buildClientContext())
                    put("continuation", nextToken)
                }
                val contJson = runCatching { postJson(okHttpClient, BROWSE_URL, contPayload) }.getOrNull()
                    ?: break
                val beforeCount = collected.size
                parseTracksDeep(contJson, collected, seenIds, maxTracks)
                if (collected.size == beforeCount) break
                nextToken = findContinuationToken(contJson)
                page++
            }

            if (collected.isEmpty()) {
                throw IllegalStateException("No playable tracks found (make sure playlist is Public or Unlisted)")
            }

            YouTubePlaylistData(
                name = playlistName,
                tracks = collected
            )
        }
    }

    private fun buildClientContext(): JSONObject = JSONObject().apply {
        put("client", JSONObject().apply {
            put("clientName", "WEB_REMIX")
            put("clientVersion", "1.20241125.01.00")
            put("hl", "en")
            put("gl", "IN")
        })
    }

    private fun postJson(okHttpClient: OkHttpClient, url: String, payload: JSONObject): JSONObject {
        val body = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
        val req = Request.Builder()
            .url(url)
            .post(body)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || raw.isBlank()) {
                throw IllegalStateException("YouTube Music returned HTTP ${resp.code}")
            }
            return JSONObject(raw)
        }
    }

    private fun extractPlaylistTitle(root: JSONObject): String? {
        val header = root.optJSONObject("header") ?: return null
        val responsive = header.optJSONObject("musicEditablePlaylistDetailHeaderRenderer")
            ?.optJSONObject("header")
            ?.optJSONObject("musicResponsiveHeaderRenderer")
            ?: header.optJSONObject("musicResponsiveHeaderRenderer")
            ?: header.optJSONObject("musicDetailHeaderRenderer")
        val titleObj = responsive?.optJSONObject("title") ?: return null
        return extractRunsText(titleObj)
    }

    private fun parseTracksDeep(
        node: Any?,
        out: MutableList<Track>,
        seen: MutableSet<String>,
        maxTracks: Int
    ) {
        if (node == null || out.size >= maxTracks) return
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("musicResponsiveListItemRenderer")
                if (renderer != null) {
                    parseListItemRenderer(renderer)?.let { track ->
                        if (seen.add(track.id)) {
                            out.add(track)
                        }
                    }
                    if (out.size >= maxTracks) return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k == "musicResponsiveListItemRenderer") continue
                    parseTracksDeep(node.opt(k), out, seen, maxTracks)
                    if (out.size >= maxTracks) return
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    parseTracksDeep(node.opt(i), out, seen, maxTracks)
                    if (out.size >= maxTracks) return
                }
            }
        }
    }

    private fun parseListItemRenderer(renderer: JSONObject): Track? {
        val videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
            ?: renderer.optJSONObject("overlay")
                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?.optString("videoId")
                ?.takeIf { it.isNotBlank() }
            ?: return null

        val flexCols = renderer.optJSONArray("flexColumns") ?: return null
        val title = flexCols.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let(::extractRunsText)
            ?.takeIf { it.isNotBlank() }
            ?: return null

        val artistRaw = flexCols.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let(::extractRunsText)
            .orEmpty()
        val artist = artistRaw
            .split("•")
            .firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "Unknown Artist"

        var durationMs = 0L
        val fixedCols = renderer.optJSONArray("fixedColumns")
        if (fixedCols != null) {
            val durText = fixedCols.optJSONObject(0)
                ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                ?.optJSONObject("text")
                ?.let(::extractRunsText)
            if (!durText.isNullOrBlank()) {
                durationMs = parseDurationMs(durText)
            }
        }

        val thumbs = renderer.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        var artworkUrl: String? = null
        if (thumbs != null && thumbs.length() > 0) {
            artworkUrl = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
                ?.takeIf { it.isNotBlank() }
        }

        return Track(
            id = "yt:$videoId",
            title = title,
            artist = artist,
            album = "YouTube Music",
            durationMs = durationMs,
            streamUrl = "yt://$videoId",
            artworkUrl = artworkUrl,
            source = TrackSource.ONLINE
        )
    }

    private fun extractRunsText(obj: JSONObject): String {
        val runs = obj.optJSONArray("runs") ?: return obj.optString("simpleText").orEmpty()
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            val part = runs.optJSONObject(i)?.optString("text").orEmpty()
            sb.append(part)
        }
        return sb.toString().trim()
    }

    private fun parseDurationMs(raw: String): Long {
        val parts = raw.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }

    private fun findContinuationToken(node: Any?): String? {
        if (node == null) return null
        when (node) {
            is JSONObject -> {
                node.optJSONObject("nextContinuationData")?.optString("continuation")
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                node.optJSONObject("continuationCommand")?.optString("token")
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findContinuationToken(node.opt(keys.next()))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findContinuationToken(node.opt(i))?.let { return it }
                }
            }
        }
        return null
    }
}
