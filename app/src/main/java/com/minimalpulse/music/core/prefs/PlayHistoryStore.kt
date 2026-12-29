package com.minimalpulse.music.core.prefs

import android.content.Context
import com.minimalpulse.music.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PlayHistoryEntry(
    val track: SavedPlaylistTrack,
    val playCount: Int = 1,
    val lastPlayedAtMs: Long = System.currentTimeMillis()
) {
    fun toDomain(liveMap: Map<String, Track> = emptyMap()): Track = track.toDomain(liveMap)
}

/**
 * Lightweight local play history tracker (Recently Played + Most Played).
 * Persists up to 60 unique tracks cleanly in SharedPreferences as JSON.
 */
object PlayHistoryStore {
    private const val PREFS_NAME = "pixel_player_history"
    private const val KEY_HISTORY = "history_json"
    private const val MAX_ENTRIES = 60

    private val json = Json { ignoreUnknownKeys = true }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): List<PlayHistoryEntry> {
        val raw = prefs(context).getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<PlayHistoryEntry>>(raw)
        }.getOrDefault(emptyList())
    }

    fun recordPlay(context: Context, track: Track): List<PlayHistoryEntry> {
        val current = load(context).toMutableList()
        val now = System.currentTimeMillis()
        val existingIdx = current.indexOfFirst { it.track.id == track.id }
        val updatedEntry = if (existingIdx >= 0) {
            val prev = current.removeAt(existingIdx)
            prev.copy(
                track = SavedPlaylistTrack.fromDomain(track),
                playCount = prev.playCount + 1,
                lastPlayedAtMs = now
            )
        } else {
            PlayHistoryEntry(
                track = SavedPlaylistTrack.fromDomain(track),
                playCount = 1,
                lastPlayedAtMs = now
            )
        }
        current.add(0, updatedEntry)
        val trimmed = current.take(MAX_ENTRIES)
        runCatching {
            prefs(context).edit().putString(KEY_HISTORY, json.encodeToString(trimmed)).apply()
        }
        return trimmed
    }

    fun formatRelativeTime(timestampMs: Long): String {
        val diffMs = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
        val mins = diffMs / 60_000L
        val hours = mins / 60L
        val days = hours / 24L
        return when {
            mins < 1L -> "Just now"
            mins < 60L -> "${mins}m ago"
            hours < 24L -> "${hours}h ago"
            days == 1L -> "Yesterday"
            else -> "${days}d ago"
        }
    }
}
