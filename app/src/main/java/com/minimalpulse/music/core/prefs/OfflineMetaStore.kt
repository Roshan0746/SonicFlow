package com.minimalpulse.music.core.prefs

import android.content.Context
import com.minimalpulse.music.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@Serializable
enum class DownloadOrigin {
    PINNED,
    AUTO
}

@Serializable
data class FailedDownloadEntry(
    val track: SavedPlaylistTrack,
    val reason: String,
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun toDomain(liveMap: Map<String, Track> = emptyMap()): Track = track.toDomain(liveMap)
}

/**
 * Lightweight SharedPreferences + JSON metadata store for offline-first features:
 * - Download origin (PINNED vs AUTO) so Smart Storage Cap never evicts pinned tracks.
 * - Failed downloads queue with concise failure reasons.
 * - Hidden local device folders for the Device tab filter bar.
 *
 * Avoids destructive Room migrations while keeping all writes thread-safe.
 */
object OfflineMetaStore {
    private const val PREFS_NAME = "pixel_player_offline_meta"
    private const val KEY_ORIGINS = "download_origins_json"
    private const val KEY_FAILED = "failed_downloads_json"
    private const val KEY_HIDDEN_FOLDERS = "hidden_folders_json"
    private const val MAX_FAILED_ENTRIES = 120

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // --- Download Origins (PINNED vs AUTO) ---

    fun loadOrigins(context: Context): Map<String, DownloadOrigin> = synchronized(lock) {
        val raw = prefs(context).getString(KEY_ORIGINS, null) ?: return emptyMap()
        runCatching {
            json.decodeFromString<Map<String, String>>(raw)
                .mapNotNull { (id, rawOrigin) ->
                    val origin = runCatching { DownloadOrigin.valueOf(rawOrigin) }.getOrNull()
                    if (origin != null) id to origin else null
                }
                .toMap()
        }.getOrDefault(emptyMap())
    }

    fun getOrigin(context: Context, trackId: String): DownloadOrigin? =
        loadOrigins(context)[trackId]

    fun isPinned(context: Context, trackId: String): Boolean =
        getOrigin(context, trackId) == DownloadOrigin.PINNED

    fun setOrigin(
        context: Context,
        trackId: String,
        origin: DownloadOrigin,
        allowDowngrade: Boolean = false
    ): Map<String, DownloadOrigin> = synchronized(lock) {
        val map = loadOrigins(context).toMutableMap()
        val current = map[trackId]
        // Never downgrade a PINNED track to AUTO unless explicitly toggled by the user
        if (!allowDowngrade && current == DownloadOrigin.PINNED && origin == DownloadOrigin.AUTO) {
            return map
        }
        map[trackId] = origin
        saveOriginsLocked(context, map)
        map
    }

    fun togglePin(context: Context, trackId: String): Pair<DownloadOrigin, Map<String, DownloadOrigin>> =
        synchronized(lock) {
            val map = loadOrigins(context).toMutableMap()
            val next = if (map[trackId] == DownloadOrigin.PINNED) {
                DownloadOrigin.AUTO
            } else {
                DownloadOrigin.PINNED
            }
            map[trackId] = next
            saveOriginsLocked(context, map)
            next to map
        }

    fun removeOrigin(context: Context, trackId: String): Map<String, DownloadOrigin> = synchronized(lock) {
        val map = loadOrigins(context).toMutableMap()
        if (map.remove(trackId) != null) {
            saveOriginsLocked(context, map)
        }
        map
    }

    fun clearOrigins(context: Context) = synchronized(lock) {
        prefs(context).edit().remove(KEY_ORIGINS).apply()
    }

    private fun saveOriginsLocked(context: Context, map: Map<String, DownloadOrigin>) {
        val serial = map.mapValues { it.value.name }
        runCatching {
            prefs(context).edit().putString(KEY_ORIGINS, json.encodeToString(serial)).apply()
        }
    }

    // --- Failed Downloads Queue ---

    fun loadFailedDownloads(context: Context): List<FailedDownloadEntry> = synchronized(lock) {
        val raw = prefs(context).getString(KEY_FAILED, null) ?: return emptyList()
        runCatching {
            json.decodeFromString<List<FailedDownloadEntry>>(raw)
        }.getOrDefault(emptyList())
    }

    fun recordFailure(
        context: Context,
        track: Track,
        reason: String
    ): List<FailedDownloadEntry> = synchronized(lock) {
        val list = loadFailedDownloads(context).toMutableList()
        list.removeAll { it.track.id == track.id }
        list.add(
            0,
            FailedDownloadEntry(
                track = SavedPlaylistTrack.fromDomain(track),
                reason = reason.ifBlank { "Download error" },
                timestampMs = System.currentTimeMillis()
            )
        )
        val trimmed = list.take(MAX_FAILED_ENTRIES)
        saveFailedLocked(context, trimmed)
        trimmed
    }

    fun removeFailure(context: Context, trackId: String): List<FailedDownloadEntry> = synchronized(lock) {
        val list = loadFailedDownloads(context).toMutableList()
        if (list.removeAll { it.track.id == trackId }) {
            saveFailedLocked(context, list)
        }
        list
    }

    fun clearFailures(context: Context) = synchronized(lock) {
        prefs(context).edit().remove(KEY_FAILED).apply()
    }

    private fun saveFailedLocked(context: Context, list: List<FailedDownloadEntry>) {
        runCatching {
            prefs(context).edit().putString(KEY_FAILED, json.encodeToString(list)).apply()
        }
    }

    // --- Hidden Local Device Folders ---

    fun loadHiddenFolders(context: Context): Set<String> = synchronized(lock) {
        val raw = prefs(context).getString(KEY_HIDDEN_FOLDERS, null) ?: return emptySet()
        runCatching {
            json.decodeFromString<List<String>>(raw).toSet()
        }.getOrDefault(emptySet())
    }

    fun setHiddenFolders(context: Context, folders: Set<String>) = synchronized(lock) {
        runCatching {
            prefs(context).edit().putString(KEY_HIDDEN_FOLDERS, json.encodeToString(folders.toList())).apply()
        }
    }

    fun toggleFolderHidden(context: Context, folderName: String): Set<String> = synchronized(lock) {
        val current = loadHiddenFolders(context).toMutableSet()
        if (!current.add(folderName)) {
            current.remove(folderName)
        }
        setHiddenFolders(context, current)
        current
    }

    fun shortFailureReason(error: Throwable?): String {
        val msg = error?.message.orEmpty()
        return when {
            msg.contains("403") -> "HTTP 403"
            msg.contains("451") -> "HTTP 451"
            msg.contains("404") -> "HTTP 404"
            msg.contains("429") -> "Rate limited"
            msg.contains("HTTP ") -> {
                Regex("HTTP\\s+\\d{3}").find(msg)?.value ?: "HTTP error"
            }
            error is SocketTimeoutException || error is InterruptedIOException ||
                msg.contains("timeout", ignoreCase = true) -> "Timeout"
            error is UnknownHostException || msg.contains("Unable to resolve host", ignoreCase = true) -> "No internet"
            msg.contains("Short chunk", ignoreCase = true) -> "Interrupted"
            msg.contains("Empty", ignoreCase = true) -> "Empty stream"
            else -> msg.take(28).ifBlank { "Failed" }
        }
    }
}
