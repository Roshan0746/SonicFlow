package com.minimalpulse.music.data.remote

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.StreamInfo

/**
 * Device-side YouTube audio extractor powered by NewPipeExtractor.
 * Solves rotating InnerTube clients, signatureCipher, and n-sig throttling
 * directly on the user's Android device IP.
 *
 * V40 Hardening:
 * - Automatic 2-attempt retry on cold InnerTube / transient 403 / timeout errors
 * - Per-candidate probe retry so a single cold googlevideo edge node doesn't fail the track
 * - Unprobed fallback only on final attempt (matching YouTubeInnerTubeClient behavior)
 */
object YouTubeNewPipeExtractor {

    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:153.0) Gecko/20100101 Firefox/153.0"

    @Volatile
    private var initialized = false

    @Volatile
    var lastError: String? = null

    @Volatile
    var preferredQuality: String = "HIGH"

    private val threadLocalClient = ThreadLocal<OkHttpClient?>()

    private fun ensureInitialized(okHttpClient: OkHttpClient) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            NewPipe.init(OkHttpDownloader(okHttpClient), Localization("en", "IN"))
            initialized = true
        }
    }

    fun extractBestAudio(
        okHttpClient: OkHttpClient,
        videoId: String
    ): YouTubeInnerTubeClient.ResolvedStream? {
        ensureInitialized(okHttpClient)
        val previousClient = threadLocalClient.get()
        threadLocalClient.set(okHttpClient)
        return try {
            extractBestAudioWithClient(okHttpClient, videoId)
        } finally {
            if (previousClient != null) {
                threadLocalClient.set(previousClient)
            } else {
                threadLocalClient.remove()
            }
        }
    }

    private fun extractBestAudioWithClient(
        okHttpClient: OkHttpClient,
        videoId: String
    ): YouTubeInnerTubeClient.ResolvedStream? {
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        var lastFailure: String? = null
        var lastUnprobedUrl: String? = null

        for (attempt in 1..2) {
            try {
                val info = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
                val audioStreams = info.audioStreams
                    ?.filter { !it.content.isNullOrBlank() }
                    .orEmpty()
                if (audioStreams.isEmpty()) {
                    lastFailure = "No audio streams found"
                    if (attempt == 1) {
                        Thread.sleep(220L)
                        continue
                    }
                    break
                }

                // Honor user Audio Quality preference (HIGH / MEDIUM / LOW), preferring M4A or Opus WebM
                val preferredPool = audioStreams
                    .filter {
                        it.format == MediaFormat.M4A ||
                            it.format == MediaFormat.WEBMA ||
                            it.format == MediaFormat.WEBMA_OPUS
                    }
                    .ifEmpty { audioStreams }

                val candidates = when (preferredQuality.uppercase()) {
                    "LOW" -> preferredPool.sortedBy { it.averageBitrate.takeIf { b -> b > 0 } ?: Int.MAX_VALUE }
                    "MEDIUM" -> preferredPool.sortedBy {
                        val br = it.averageBitrate.takeIf { b -> b > 0 } ?: 96
                        kotlin.math.abs(br - 96)
                    }
                    else -> {
                        val m4as = audioStreams
                            .filter { it.format == MediaFormat.M4A }
                            .sortedByDescending { it.averageBitrate }
                        val webms = audioStreams
                            .filter { it.format == MediaFormat.WEBMA || it.format == MediaFormat.WEBMA_OPUS }
                            .sortedByDescending { it.averageBitrate }
                        (m4as + webms + audioStreams.sortedByDescending { it.averageBitrate })
                            .distinctBy { it.content }
                    }
                }

                if (lastUnprobedUrl == null) {
                    lastUnprobedUrl = candidates.firstOrNull()?.content
                }

                val chosen = candidates.firstOrNull { stream ->
                    val u = stream.content
                    !u.isNullOrBlank() && probeStreamWithRetry(okHttpClient, u)
                }
                if (chosen != null) {
                    lastError = null
                    return YouTubeInnerTubeClient.ResolvedStream(
                        url = chosen.content,
                        userAgent = USER_AGENT
                    )
                }

                lastFailure = "Stream probe failed (403/451)"
                if (attempt == 1) {
                    // Warm retry gets a fresh signed URL & edge node from YouTube
                    Thread.sleep(260L)
                    continue
                }
            } catch (e: Exception) {
                lastFailure = (e.message ?: e.javaClass.simpleName).take(80)
                if (attempt == 1) {
                    runCatching { Thread.sleep(260L) }
                    continue
                }
            }
        }

        // Last-resort fallback: if probe failed on a strict cold edge, let ExoPlayer/OkHttp try once directly
        if (!lastUnprobedUrl.isNullOrBlank() && lastFailure == "Stream probe failed (403/451)") {
            lastError = null
            return YouTubeInnerTubeClient.ResolvedStream(
                url = lastUnprobedUrl,
                userAgent = USER_AGENT
            )
        }

        lastError = lastFailure
        return null
    }

    private fun probeStreamWithRetry(client: OkHttpClient, url: String): Boolean {
        if (probeStreamOnce(client, url)) return true
        return runCatching {
            Thread.sleep(120L)
            probeStreamOnce(client, url)
        }.getOrDefault(false)
    }

    private fun probeStreamOnce(client: OkHttpClient, url: String): Boolean = runCatching {
        val req = okhttp3.Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Range", "bytes=0-1023")
            .build()
        client.newCall(req).execute().use { resp ->
            resp.code == 200 || resp.code == 206
        }
    }.getOrDefault(false)

    private class OkHttpDownloader(
        private val client: OkHttpClient
    ) : Downloader() {

        override fun execute(request: Request): Response {
            val method = request.httpMethod()
            val url = request.url()
            val headers = request.headers()
            val data = request.dataToSend()
            val body = data?.toRequestBody(null)

            val builder = okhttp3.Request.Builder()
                .method(method, body)
                .url(url)
                .header("User-Agent", USER_AGENT)

            headers.forEach { (name, values) ->
                builder.removeHeader(name)
                values.forEach { value ->
                    builder.addHeader(name, value)
                }
            }

            val activeClient = threadLocalClient.get() ?: client
            activeClient.newCall(builder.build()).execute().use { resp ->
                if (resp.code == 429) {
                    throw ReCaptchaException("reCaptcha Challenge requested", url)
                }
                val respBody = resp.body?.string()
                val latestUrl = resp.request.url.toString()
                return Response(
                    resp.code,
                    resp.message,
                    resp.headers.toMultimap(),
                    respBody,
                    latestUrl
                )
            }
        }
    }
}
