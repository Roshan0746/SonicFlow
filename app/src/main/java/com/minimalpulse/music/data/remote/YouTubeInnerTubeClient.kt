package com.minimalpulse.music.data.remote

import com.minimalpulse.music.core.network.HedgedStreamResolver
import com.minimalpulse.music.core.network.PreferIpv4Dns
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Direct client-side YouTube Music InnerTube API client.
 * Runs directly from the Android device IP (residential / mobile data) to avoid
 * AWS EC2 datacenter IP bot-blocks.
 *
 * - Search returns Track items with placeholder streamUrl = "yt://<videoId>".
 * - Stream URLs are resolved fresh on demand right before playback or download.
 */
object YouTubeInnerTubeClient {

    private const val SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
    private const val PLAYER_URL = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
    private const val NEXT_URL = "https://music.youtube.com/youtubei/v1/next?prettyPrint=false"
    private const val WEB_SEARCH_URL = "https://www.youtube.com/youtubei/v1/search?prettyPrint=false"
    private const val SONGS_PARAMS = "EgWKAQIIAWoMEA4QChADEAQQCRAF"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    const val DEFAULT_STREAM_USER_AGENT = "com.google.android.apps.youtube.music/7.03.52 (Linux; U; Android 12) gzip"
    @Volatile var lastResolvedUserAgent: String = DEFAULT_STREAM_USER_AGENT
    @Volatile var lastResolveError: String? = null
    private val urlUserAgents: MutableMap<String, String> = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
                return size > 128
            }
        }
    )
    private val internalHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(14, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
    private val ipv4HttpClient by lazy {
        internalHttpClient.newBuilder()
            .dns(PreferIpv4Dns)
            .build()
    }

    data class ResolvedStream(val url: String, val userAgent: String)

    fun getUserAgentForUrl(url: String): String? = urlUserAgents[url]

    fun invalidateStreamCache(videoId: String) {
        val cleanId = videoId.removePrefix("yt://").removePrefix("yt:").trim()
        if (cleanId.isNotEmpty()) {
            HedgedStreamResolver.invalidate(cleanId)
        }
    }

    fun resolveStreamSync(videoId: String, forceRefresh: Boolean = false): ResolvedStream? {
        val cleanId = videoId.removePrefix("yt://").removePrefix("yt:").trim()
        if (cleanId.isEmpty()) return null
        return resolveStreamHedged(internalHttpClient, cleanId, forceRefresh)
    }

    private fun resolveStreamHedged(
        baseClient: OkHttpClient,
        cleanId: String,
        forceRefresh: Boolean = false
    ): ResolvedStream? {
        val ipv4Client = if (baseClient === internalHttpClient) {
            ipv4HttpClient
        } else {
            baseClient.newBuilder().dns(PreferIpv4Dns).build()
        }
        val winner = HedgedStreamResolver.resolveBlocking(
            cleanId = cleanId,
            forceRefresh = forceRefresh
        ) { preferIpv4 ->
            val client = if (preferIpv4) ipv4Client else baseClient
            resolveStreamBlocking(client, cleanId)?.let { it.url to it.userAgent }
        } ?: return null
        rememberUrlUserAgent(winner.first, winner.second)
        return ResolvedStream(url = winner.first, userAgent = winner.second)
    }

    private fun rememberUrlUserAgent(url: String, userAgent: String) {
        urlUserAgents[url] = userAgent
        lastResolvedUserAgent = userAgent
    }

    suspend fun searchSongs(
        okHttpClient: OkHttpClient,
        query: String,
        limit: Int = 15
    ): List<Track> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) return@withContext emptyList()

        runCatching {
            val payload = JSONObject().apply {
                put("context", buildWebRemixContext())
                put("query", cleanQuery)
                put("params", SONGS_PARAMS)
            }
            val request = Request.Builder()
                .url(SEARCH_URL)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList<Track>()
                val raw = response.body?.string() ?: return@use emptyList<Track>()
                parseSearchResults(raw, limit)
            }
        }.getOrDefault(emptyList()).let { ytmResults ->
            // Fallback to general YouTube search for EDM/club mixes/remixes not in YT Music Songs tab
            val webResults = if (ytmResults.size < 8) {
                searchYouTubeWeb(okHttpClient, cleanQuery, limit)
            } else {
                emptyList()
            }
            (ytmResults + webResults).distinctBy { it.id }.take(limit)
        }
    }

    private suspend fun searchYouTubeWeb(
        okHttpClient: OkHttpClient,
        query: String,
        limit: Int
    ): List<Track> = withContext(Dispatchers.IO) {
        runCatching {
            val client = JSONObject().apply {
                put("clientName", "WEB")
                put("clientVersion", "2.20240501.00.00")
                put("hl", "en")
                put("gl", "IN")
            }
            val payload = JSONObject().apply {
                put("context", JSONObject().put("client", client))
                put("query", query)
            }
            val request = Request.Builder()
                .url(WEB_SEARCH_URL)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList<Track>()
                val raw = response.body?.string() ?: return@use emptyList<Track>()
                parseWebVideoResults(raw, limit)
            }
        }.getOrDefault(emptyList())
    }

    private fun parseWebVideoResults(rawJson: String, limit: Int): List<Track> {
        val root = JSONObject(rawJson)
        val collected = ArrayList<JSONObject>()
        collectVideoRenderers(root, collected)
        val out = ArrayList<Track>(limit.coerceAtLeast(1))
        val seen = HashSet<String>()
        for (item in collected) {
            if (out.size >= limit) break
            val vid = item.optString("videoId").trim()
            if (vid.isEmpty() || !seen.add(vid)) continue
            val title = extractRunsText(item.optJSONObject("title"))?.trim() ?: continue
            val channel = extractRunsText(item.optJSONObject("ownerText"))
                ?: extractRunsText(item.optJSONObject("longBylineText"))
                ?: "YouTube"
            val durStr = extractRunsText(item.optJSONObject("lengthText"))
            val durMs = parseDurationMs(durStr)
            // Skip live streams / hour-long mixes unless nothing else matches
            if (durMs == 0L || durMs > 12 * 60 * 1000L) continue
            val thumbs = item.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            val artUrl = if (thumbs != null && thumbs.length() > 0) {
                val u = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                if (u.startsWith("//")) "https:$u" else u.takeIf { it.isNotBlank() }
            } else null

            out.add(
                Track(
                    id = "yt:$vid",
                    title = title,
                    artist = channel.trim(),
                    album = "YouTube",
                    durationMs = durMs,
                    artworkUrl = artUrl,
                    streamUrl = "yt://$vid",
                    source = TrackSource.ONLINE
                )
            )
        }
        return out
    }

    private fun collectVideoRenderers(node: Any?, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("videoRenderer")
                if (renderer != null) {
                    out.add(renderer)
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectVideoRenderers(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectVideoRenderers(node.opt(i), out)
                }
            }
        }
    }

    /**
     * Resolves a fresh direct audio stream URL (prefers M4A / AAC for ExoPlayer + Android compatibility)
     * using mobile InnerTube client profiles from the user's phone IP.
     */
    suspend fun resolveStreamUrl(
        okHttpClient: OkHttpClient,
        videoId: String,
        forceRefresh: Boolean = false
    ): String? = resolveStream(okHttpClient, videoId, forceRefresh = forceRefresh)?.url

    suspend fun resolveStream(
        okHttpClient: OkHttpClient,
        videoId: String,
        forceRefresh: Boolean = false
    ): ResolvedStream? = withContext(Dispatchers.IO) {
        val cleanId = videoId.removePrefix("yt://").removePrefix("yt:").trim()
        if (cleanId.isEmpty()) return@withContext null
        resolveStreamHedged(okHttpClient, cleanId, forceRefresh = forceRefresh)
    }

    private fun resolveStreamBlocking(
        okHttpClient: OkHttpClient,
        cleanId: String
    ): ResolvedStream? {
        // Primary: NewPipeExtractor (runs on phone IP, solves n-sig/cipher & SABR)
        val extracted = YouTubeNewPipeExtractor.extractBestAudio(okHttpClient, cleanId)
        if (extracted != null) {
            lastResolveError = null
            rememberUrlUserAgent(extracted.url, extracted.userAgent)
            return extracted
        }
        lastResolveError = YouTubeNewPipeExtractor.lastError

        // Secondary fallback: direct InnerTube profiles
        val profiles = listOf(
            PlayerProfile(
                clientName = "ANDROID_VR",
                clientNameId = "28",
                clientVersion = "1.60.19",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                androidSdkVersion = 32
            ),
            PlayerProfile(
                clientName = "ANDROID_MUSIC",
                clientNameId = "21",
                clientVersion = "7.03.52",
                userAgent = "com.google.android.apps.youtube.music/7.03.52 (Linux; U; Android 12) gzip",
                androidSdkVersion = 31
            ),
            PlayerProfile(
                clientName = "ANDROID",
                clientNameId = "3",
                clientVersion = "19.45.38",
                userAgent = "com.google.android.youtube/19.45.38 (Linux; U; Android 12) gzip",
                androidSdkVersion = 31
            ),
            PlayerProfile(
                clientName = "IOS",
                clientNameId = "5",
                clientVersion = "19.45.4",
                userAgent = "com.google.ios.youtube/19.45.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X)",
                androidSdkVersion = null
            )
        )

        var firstUnprobed: ResolvedStream? = null
        for (profile in profiles) {
            val resolved = runCatching {
                val clientJson = JSONObject().apply {
                    put("clientName", profile.clientName)
                    put("clientVersion", profile.clientVersion)
                    put("hl", "en")
                    put("gl", "IN")
                    if (profile.androidSdkVersion != null) {
                        put("androidSdkVersion", profile.androidSdkVersion)
                    }
                }
                val payload = JSONObject().apply {
                    put("context", JSONObject().put("client", clientJson))
                    put("videoId", cleanId)
                    put("contentCheckOk", true)
                    put("racyCheckOk", true)
                }
                val request = Request.Builder()
                    .url(PLAYER_URL)
                    .header("User-Agent", profile.userAgent)
                    .header("X-YouTube-Client-Name", profile.clientNameId)
                    .header("X-YouTube-Client-Version", profile.clientVersion)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val raw = response.body?.string() ?: return@use null
                    extractBestAudioUrl(raw)
                }
            }.getOrNull()

            if (!resolved.isNullOrBlank()) {
                val candidate = ResolvedStream(url = resolved, userAgent = profile.userAgent)
                if (firstUnprobed == null) firstUnprobed = candidate
                if (probeStreamUrl(okHttpClient, resolved, profile.userAgent)) {
                    rememberUrlUserAgent(resolved, profile.userAgent)
                    return candidate
                }
            }
        }
        return firstUnprobed?.also { rememberUrlUserAgent(it.url, it.userAgent) }
    }

    private fun probeStreamUrl(
        okHttpClient: OkHttpClient,
        url: String,
        userAgent: String
    ): Boolean = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Range", "bytes=0-1")
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            resp.code == 200 || resp.code == 206
        }
    }.getOrDefault(false)

    private fun buildWebRemixContext(): JSONObject {
        val client = JSONObject().apply {
            put("clientName", "WEB_REMIX")
            put("clientVersion", "1.20240501.01.00")
            put("hl", "en")
            put("gl", "IN")
        }
        return JSONObject().put("client", client)
    }

    private fun parseSearchResults(rawJson: String, limit: Int): List<Track> {
        val root = JSONObject(rawJson)
        val collected = ArrayList<JSONObject>()
        collectResponsiveItems(root, collected)

        val tracks = ArrayList<Track>(limit.coerceAtLeast(1))
        val seenIds = HashSet<String>()

        for (item in collected) {
            if (tracks.size >= limit) break
            val videoId = extractVideoId(item) ?: continue
            if (!seenIds.add(videoId)) continue

            val flexColumns = item.optJSONArray("flexColumns") ?: continue
            val title = extractColumnText(flexColumns, 0)?.trim() ?: continue
            if (title.isEmpty()) continue

            val metaParts = extractColumnRuns(flexColumns, 1)
            val skipTypes = setOf("song", "video", "episode", "album", "single", "playlist")
            val artist = metaParts.firstOrNull { !isDurationToken(it) && it != "•" && it != "·" && it.lowercase() !in skipTypes }
                ?.takeIf { it.isNotBlank() }
                ?: "YouTube Music"
            val durationStr = metaParts.lastOrNull { isDurationToken(it) }
            val durationMs = parseDurationMs(durationStr)
            val artworkUrl = extractBestThumbnail(item)

            tracks.add(
                Track(
                    id = "yt:$videoId",
                    title = title,
                    artist = artist,
                    album = "YT Music",
                    durationMs = durationMs,
                    artworkUrl = artworkUrl,
                    streamUrl = "yt://$videoId",
                    source = TrackSource.ONLINE
                )
            )
        }
        return tracks
    }

    private fun collectResponsiveItems(node: Any?, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("musicResponsiveListItemRenderer")
                if (renderer != null) {
                    out.add(renderer)
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectResponsiveItems(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectResponsiveItems(node.opt(i), out)
                }
            }
        }
    }

    private fun extractVideoId(item: JSONObject): String? {
        val playlistItemData = item.optJSONObject("playlistItemData")
        val idFromPlaylist = playlistItemData?.optString("videoId")?.takeIf { it.isNotBlank() }
        if (idFromPlaylist != null) return idFromPlaylist

        val watchEndpoint = item.optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?.optJSONObject("watchEndpoint")
        return watchEndpoint?.optString("videoId")?.takeIf { it.isNotBlank() }
    }

    private fun extractColumnText(flexColumns: JSONArray, index: Int): String? {
        return extractColumnRuns(flexColumns, index).joinToString(" ").replace(Regex("\\s+"), " ").trim().takeIf { it.isNotBlank() }
    }

    private fun extractColumnRuns(flexColumns: JSONArray, index: Int): List<String> {
        val col = flexColumns.optJSONObject(index) ?: return emptyList()
        val runs = col.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
            ?: return emptyList()
        val out = ArrayList<String>(runs.length())
        for (i in 0 until runs.length()) {
            val text = runs.optJSONObject(i)?.optString("text")?.trim()
            if (!text.isNullOrEmpty()) out.add(text)
        }
        return out
    }

    private fun extractBestThumbnail(item: JSONObject): String? {
        val thumbs = item.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?: return null
        if (thumbs.length() == 0) return null
        val best = thumbs.optJSONObject(thumbs.length() - 1) ?: return null
        val rawUrl = best.optString("url").takeIf { it.isNotBlank() } ?: return null
        return if (rawUrl.startsWith("//")) "https:$rawUrl" else rawUrl
    }

    private fun extractBestAudioUrl(rawJson: String): String? {
        val root = JSONObject(rawJson)
        val status = root.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
        if (status.isNotEmpty() && status != "OK") return null
        val streamingData = root.optJSONObject("streamingData") ?: return null
        val adaptive = streamingData.optJSONArray("adaptiveFormats") ?: return null

        var bestAacUrl: String? = null
        var bestAacBitrate = -1
        var bestOpusUrl: String? = null
        var bestOpusBitrate = -1
        var bestAnyAudioUrl: String? = null
        var bestAnyBitrate = -1

        for (i in 0 until adaptive.length()) {
            val fmt = adaptive.optJSONObject(i) ?: continue
            val mime = fmt.optString("mimeType").lowercase()
            if (!mime.startsWith("audio/")) continue
            if (mime.contains("ec-3") || mime.contains("ac-3") || mime.contains("dtsc")) continue
            val url = fmt.optString("url").takeIf { it.isNotBlank() } ?: continue
            val itag = fmt.optInt("itag", -1)
            val bitrate = fmt.optInt("bitrate", 0)

            if ((itag == 140 || (mime.startsWith("audio/mp4") && mime.contains("mp4a.40"))) && bitrate > bestAacBitrate) {
                bestAacBitrate = bitrate
                bestAacUrl = url
            }
            if ((itag == 251 || mime.startsWith("audio/webm")) && bitrate > bestOpusBitrate) {
                bestOpusBitrate = bitrate
                bestOpusUrl = url
            }
            if (bitrate > bestAnyBitrate) {
                bestAnyBitrate = bitrate
                bestAnyAudioUrl = url
            }
        }
        return bestAacUrl ?: bestOpusUrl ?: bestAnyAudioUrl
    }

    private fun isDurationToken(token: String): Boolean {
        return Regex("""^\d{1,2}:\d{2}(:\d{2})?$""").matches(token.trim())
    }

    private fun parseDurationMs(token: String?): Long {
        if (token.isNullOrBlank()) return 0L
        val parts = token.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }


    /**
     * Fetches YouTube Music's own "Up Next / Radio" similar tracks directly from the phone IP.
     * Returns Track items with placeholder streamUrl = "yt://<videoId>".
     */
    suspend fun fetchRadioUpNext(
        okHttpClient: OkHttpClient,
        seedVideoId: String,
        limit: Int = 20
    ): List<Track> = withContext(Dispatchers.IO) {
        val cleanId = seedVideoId.removePrefix("yt://").removePrefix("yt:").trim()
        if (cleanId.isEmpty()) return@withContext emptyList()

        runCatching {
            val payload = JSONObject().apply {
                put("context", buildWebRemixContext())
                put("videoId", cleanId)
                put("playlistId", "RDAMVM$cleanId")
                put("isAudioOnly", true)
            }
            val request = Request.Builder()
                .url(NEXT_URL)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList<Track>()
                val raw = response.body?.string() ?: return@use emptyList<Track>()
                parseRadioResults(raw, cleanId, limit)
            }
        }.getOrDefault(emptyList())
    }

    private fun parseRadioResults(rawJson: String, seedId: String, limit: Int): List<Track> {
        val root = JSONObject(rawJson)
        val collected = ArrayList<JSONObject>()
        collectPanelRenderers(root, collected)

        val tracks = ArrayList<Track>(limit.coerceAtLeast(1))
        val seen = HashSet<String>()
        seen.add(seedId)

        for (item in collected) {
            if (tracks.size >= limit) break
            val vid = item.optString("videoId").trim()
            if (vid.isEmpty() || !seen.add(vid)) continue
            val title = extractRunsText(item.optJSONObject("title"))?.trim() ?: continue
            if (title.isEmpty()) continue
            val artist = extractRunsText(item.optJSONObject("longBylineText"))
                ?.substringBefore("•")
                ?.substringBefore("·")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: "YouTube Music"
            val durationStr = extractRunsText(item.optJSONObject("lengthText"))
            val thumbs = item.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            val artUrl = if (thumbs != null && thumbs.length() > 0) {
                val u = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                if (u.startsWith("//")) "https:$u" else u.takeIf { it.isNotBlank() }
            } else null

            tracks.add(
                Track(
                    id = "yt:$vid",
                    title = title,
                    artist = artist,
                    album = "YT Radio",
                    durationMs = parseDurationMs(durationStr),
                    artworkUrl = artUrl,
                    streamUrl = "yt://$vid",
                    source = TrackSource.ONLINE
                )
            )
        }
        return tracks
    }

    private fun collectPanelRenderers(node: Any?, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("playlistPanelVideoRenderer")
                if (renderer != null) {
                    out.add(renderer)
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectPanelRenderers(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectPanelRenderers(node.opt(i), out)
                }
            }
        }
    }

    private fun extractRunsText(obj: JSONObject?): String? {
        if (obj == null) return null
        val simple = obj.optString("simpleText")
        if (simple.isNotBlank()) return simple
        val runs = obj.optJSONArray("runs") ?: return null
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString().takeIf { it.isNotBlank() }
    }

    private data class PlayerProfile(
        val clientName: String,
        val clientNameId: String,
        val clientVersion: String,
        val userAgent: String,
        val androidSdkVersion: Int?
    )
}
