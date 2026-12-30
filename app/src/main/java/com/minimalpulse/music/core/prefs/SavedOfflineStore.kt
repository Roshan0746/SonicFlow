package com.minimalpulse.music.core.prefs

import android.content.Context
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.domain.model.TrackSource
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Persistent lightweight record of every online song saved offline.
 * Survives uninstall/reinstall via automatic Cloud Sync & JSON Backup,
 * allowing automatic re-download of all offline songs on any phone.
 */
@Serializable
data class SavedOfflineTrack(
    val id: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val streamUrl: String = "",
    val savedAtMs: Long = System.currentTimeMillis()
) {
    fun toDomain(): Track = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        streamUrl = if (id.startsWith("yt:")) "yt://${id.removePrefix("yt:")}" else streamUrl,
        source = TrackSource.ONLINE
    )
}

object SavedOfflineStore {
    private const val PREFS = "pixel_player_saved_offline"
    private const val KEY_LIST = "saved_offline_json"
    private val json = Json { ignoreUnknownKeys = true }

    fun load(context: Context): List<SavedOfflineTrack> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<SavedOfflineTrack>>(raw) }
            .getOrDefault(emptyList())
    }

    fun save(context: Context, list: List<SavedOfflineTrack>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, json.encodeToString(list))
            .apply()
    }

    /**
     * Updates the persistent list from Room's live downloaded online tracks.
     * Returns true when the list actually changed (to trigger debounced auto-sync).
     */
    fun syncFromTracks(context: Context, downloadedTracks: List<Track>): Boolean {
        val existingById = load(context).associateBy { it.id }
        val updated = downloadedTracks
            .filter { !it.isLocal && it.id.isNotBlank() }
            .distinctBy { it.id }
            .map { t ->
                SavedOfflineTrack(
                    id = t.id,
                    title = t.title,
                    artist = t.artist,
                    album = t.album,
                    durationMs = t.durationMs,
                    artworkUrl = t.artworkUrl,
                    streamUrl = if (t.id.startsWith("yt:")) "yt://${t.id.removePrefix("yt:")}" else t.streamUrl,
                    savedAtMs = existingById[t.id]?.savedAtMs ?: System.currentTimeMillis()
                )
            }
        val oldIds = existingById.keys
        val newIds = updated.map { it.id }.toSet()
        if (oldIds == newIds) return false
        save(context, updated)
        return true
    }

    /** Updates album/artwork on a single saved track without touching any other entry. */
    fun updateTrackMetadata(
        context: Context,
        trackId: String,
        newAlbum: String?,
        newArtworkUrl: String?
    ): Boolean {
        val current = load(context)
        var changed = false
        val updated = current.map { item ->
            if (item.id != trackId) {
                item
            } else {
                val alb = newAlbum?.takeIf { it.isNotBlank() } ?: item.album
                val art = newArtworkUrl?.takeIf { it.isNotBlank() } ?: item.artworkUrl
                if (alb != item.album || art != item.artworkUrl) {
                    changed = true
                    item.copy(album = alb, artworkUrl = art)
                } else {
                    item
                }
            }
        }
        if (changed) save(context, updated)
        return changed
    }

    /** Safely merges remote saved offline tracks without losing local entries. */
    fun mergeRemote(context: Context, remote: List<SavedOfflineTrack>): List<SavedOfflineTrack> {
        if (remote.isEmpty()) return load(context)
        val merged = linkedMapOf<String, SavedOfflineTrack>()
        for (item in load(context)) merged[item.id] = item
        for (item in remote) {
            if (item.id.isNotBlank() && !merged.containsKey(item.id)) {
                merged[item.id] = item
            }
        }
        val result = merged.values.toList()
        save(context, result)
        return result
    }
}
