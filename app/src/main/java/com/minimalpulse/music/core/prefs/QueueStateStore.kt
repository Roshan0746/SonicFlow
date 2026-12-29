package com.minimalpulse.music.core.prefs

import android.content.Context
import com.minimalpulse.music.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PersistedQueueState(
    val tracks: List<SavedPlaylistTrack> = emptyList(),
    val currentIndex: Int = -1,
    val positionMs: Long = 0L
)

/**
 * Persists the user's manual queue, current track index, and playback position
 * so cold starts and device reboots restore cleanly right where you left off.
 */
object QueueStateStore {
    private const val PREFS_NAME = "pixel_player_queue_state"
    private const val KEY_STATE = "queue_state_json"

    private val json = Json { ignoreUnknownKeys = true }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(context: Context, tracks: List<Track>, currentIndex: Int, positionMs: Long) {
        if (tracks.isEmpty()) {
            prefs(context).edit().remove(KEY_STATE).apply()
            return
        }
        val safeTracks = tracks.take(150).map { SavedPlaylistTrack.fromDomain(it) }
        val payload = PersistedQueueState(
            tracks = safeTracks,
            currentIndex = currentIndex.coerceIn(0, safeTracks.lastIndex),
            positionMs = positionMs.coerceAtLeast(0L)
        )
        runCatching {
            prefs(context).edit().putString(KEY_STATE, json.encodeToString(payload)).apply()
        }
    }

    fun load(context: Context): PersistedQueueState? {
        val raw = prefs(context).getString(KEY_STATE, null) ?: return null
        return runCatching {
            val parsed = json.decodeFromString<PersistedQueueState>(raw)
            if (parsed.tracks.isEmpty()) null else parsed
        }.getOrNull()
    }
}
