package com.minimalpulse.music.core.prefs

import android.content.Context
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.domain.model.TrackSource
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class SavedPlaylistTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val streamUrl: String = "",
    val localPath: String? = null,
    val source: String = "ONLINE"
) {
    fun toDomain(downloadedIds: Map<String, Track> = emptyMap()): Track {
        val live = downloadedIds[id]
        if (live != null) return live
        val src = if (source == TrackSource.LOCAL.name) TrackSource.LOCAL else TrackSource.ONLINE
        return Track(
            id = id,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkUrl = artworkUrl,
            streamUrl = streamUrl,
            localPath = localPath,
            source = src,
            downloadStatus = if (!localPath.isNullOrBlank() && src == TrackSource.ONLINE) {
                DownloadStatus.DOWNLOADED
            } else {
                DownloadStatus.NOT_DOWNLOADED
            }
        )
    }

    companion object {
        fun fromDomain(track: Track): SavedPlaylistTrack = SavedPlaylistTrack(
            id = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs,
            artworkUrl = track.artworkUrl,
            streamUrl = track.streamUrl,
            localPath = track.localPath,
            source = track.source.name
        )
    }
}

@Serializable
data class UserPlaylist(
    val id: String,
    val name: String,
    val tracks: List<SavedPlaylistTrack> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis()
)

object PlaylistStore {
    private const val PREFS_NAME = "pixel_player_playlists"
    private const val KEY_PLAYLISTS = "playlists_json"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): List<UserPlaylist> {
        val raw = prefs(context).getString(KEY_PLAYLISTS, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<UserPlaylist>>(raw)
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, playlists: List<UserPlaylist>) {
        val encoded = runCatching { json.encodeToString(playlists) }.getOrNull() ?: return
        prefs(context).edit().putString(KEY_PLAYLISTS, encoded).apply()
    }

    fun createPlaylist(context: Context, name: String): List<UserPlaylist> {
        val clean = name.trim()
        if (clean.isEmpty()) return load(context)
        val current = load(context)
        val created = UserPlaylist(
            id = UUID.randomUUID().toString(),
            name = clean
        )
        val updated = listOf(created) + current
        save(context, updated)
        return updated
    }

    fun deletePlaylist(context: Context, playlistId: String): List<UserPlaylist> {
        val updated = load(context).filterNot { it.id == playlistId }
        save(context, updated)
        return updated
    }

    fun addTrack(context: Context, playlistId: String, track: Track): Pair<List<UserPlaylist>, Boolean> {
        var added = false
        val updated = load(context).map { playlist ->
            if (playlist.id != playlistId) return@map playlist
            if (playlist.tracks.any { it.id == track.id }) return@map playlist
            added = true
            playlist.copy(tracks = playlist.tracks + SavedPlaylistTrack.fromDomain(track))
        }
        save(context, updated)
        return updated to added
    }

    fun renamePlaylist(context: Context, playlistId: String, newName: String): List<UserPlaylist> {
        val clean = newName.trim()
        if (clean.isEmpty()) return load(context)
        val updated = load(context).map { playlist ->
            if (playlist.id == playlistId) playlist.copy(name = clean) else playlist
        }
        save(context, updated)
        return updated
    }

    fun reorderTracks(context: Context, playlistId: String, orderedTrackIds: List<String>): List<UserPlaylist> {
        val updated = load(context).map { playlist ->
            if (playlist.id != playlistId) return@map playlist
            val byId = playlist.tracks.associateBy { it.id }
            val reordered = orderedTrackIds.mapNotNull { byId[it] }
            val remaining = playlist.tracks.filterNot { it.id in orderedTrackIds.toSet() }
            playlist.copy(tracks = reordered + remaining)
        }
        save(context, updated)
        return updated
    }

    fun removeTrack(context: Context, playlistId: String, trackId: String): List<UserPlaylist> {
        val updated = load(context).map { playlist ->
            if (playlist.id != playlistId) return@map playlist
            playlist.copy(tracks = playlist.tracks.filterNot { it.id == trackId })
        }
        save(context, updated)
        return updated
    }
}
