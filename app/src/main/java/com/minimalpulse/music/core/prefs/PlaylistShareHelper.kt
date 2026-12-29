package com.minimalpulse.music.core.prefs

import android.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

@Serializable
data class SharedPlaylistPayload(
    val v: Int = 1,
    val name: String,
    val tracks: List<SavedPlaylistTrack>
)

/**
 * Pixel-Player-to-Pixel-Player compact playlist share encoder/decoder.
 * Uses GZIP + Base64 URL-safe so playlists share cleanly over WhatsApp/Telegram
 * with zero backend storage or login required.
 */
object PlaylistShareHelper {
    const val PREFIX = "PPPL1:"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(playlist: UserPlaylist): String? {
        return runCatching {
            val payload = SharedPlaylistPayload(
                v = 1,
                name = playlist.name.trim().ifBlank { "Shared Playlist" },
                // Strip device-only localPath so receivers resolve online cleanly
                tracks = playlist.tracks.map { t ->
                    t.copy(localPath = null, source = "ONLINE")
                }
            )
            val rawBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
            val bos = ByteArrayOutputStream()
            GZIPOutputStream(bos).use { it.write(rawBytes) }
            val b64 = Base64.encodeToString(bos.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            PREFIX + b64
        }.getOrNull()
    }

    fun decode(input: String): SharedPlaylistPayload? {
        val marker = input.indexOf(PREFIX)
        if (marker < 0) return null
        val token = input.substring(marker + PREFIX.length)
            .trim()
            .takeWhile { it.isLetterOrDigit() || it == '-' || it == '_' || it == '=' }
        if (token.isEmpty()) return null
        return runCatching {
            val compressed = Base64.decode(token, Base64.URL_SAFE or Base64.NO_WRAP)
            val rawJson = GZIPInputStream(ByteArrayInputStream(compressed))
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val decoded = json.decodeFromString<SharedPlaylistPayload>(rawJson)
            if (decoded.tracks.isEmpty()) null else decoded
        }.getOrNull()
    }

    fun formatShareText(playlist: UserPlaylist): String {
        val code = encode(playlist)
        val preview = playlist.tracks.take(8).joinToString("\n") { "• ${it.title} — ${it.artist}" }
        val more = if (playlist.tracks.size > 8) "\n…+${playlist.tracks.size - 8} more songs" else ""
        return buildString {
            appendLine("🎧 ${playlist.name} (${playlist.tracks.size} songs)")
            if (preview.isNotBlank()) {
                appendLine()
                appendLine(preview + more)
            }
            if (code != null) {
                appendLine()
                appendLine("Import in Pixel Player → Library → Add new playlist → Import share code:")
                append(code)
            }
        }
    }
}
