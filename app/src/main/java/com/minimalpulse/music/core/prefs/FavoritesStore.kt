package com.minimalpulse.music.core.prefs

import android.content.Context
import com.minimalpulse.music.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class FavoriteArtistEntry(
    val name: String,
    val artworkUrl: String? = null,
    val followedAtMs: Long = System.currentTimeMillis()
)

@Serializable
data class FavoritesSnapshot(
    val trackIds: List<String> = emptyList(),
    val trackSnapshots: Map<String, SavedPlaylistTrack> = emptyMap(),
    val artists: List<FavoriteArtistEntry> = emptyList(),
    val autoSaveOffline: Boolean = false
)

/**
 * Lightweight SharedPreferences store for liked songs (Favorites) and followed artists.
 * Uses kotlinx.serialization JSON — zero destructive Room migrations.
 */
object FavoritesStore {
    private const val PREFS = "pixel_player_favorites"
    private const val KEY_JSON = "favorites_snapshot_v1"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(context: Context): FavoritesSnapshot {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null) ?: return FavoritesSnapshot()
        return runCatching {
            json.decodeFromString<FavoritesSnapshot>(raw)
        }.getOrDefault(FavoritesSnapshot())
    }

    fun save(context: Context, snapshot: FavoritesSnapshot) {
        val raw = runCatching { json.encodeToString(snapshot) }.getOrNull() ?: return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_JSON, raw)
            .apply()
    }

    fun toggleTrack(context: Context, trackId: String, track: Track? = null): Pair<FavoritesSnapshot, Boolean> {
        val cur = load(context)
        val exists = trackId in cur.trackIds
        val nextSnaps = cur.trackSnapshots.toMutableMap()
        val updated = if (exists) {
            nextSnaps.remove(trackId)
            cur.copy(
                trackIds = cur.trackIds.filterNot { it == trackId },
                trackSnapshots = nextSnaps
            )
        } else {
            if (track != null) nextSnaps[trackId] = SavedPlaylistTrack.fromDomain(track)
            cur.copy(
                trackIds = listOf(trackId) + cur.trackIds.filterNot { it == trackId },
                trackSnapshots = nextSnaps
            )
        }
        save(context, updated)
        return updated to !exists
    }

    fun toggleArtist(context: Context, artistName: String, artworkUrl: String?): Pair<FavoritesSnapshot, Boolean> {
        val clean = artistName.trim()
        val cur = load(context)
        val exists = cur.artists.any { it.name.equals(clean, ignoreCase = true) }
        val updated = if (exists) {
            cur.copy(artists = cur.artists.filterNot { it.name.equals(clean, ignoreCase = true) })
        } else {
            cur.copy(
                artists = listOf(FavoriteArtistEntry(name = clean, artworkUrl = artworkUrl)) +
                    cur.artists.filterNot { it.name.equals(clean, ignoreCase = true) }
            )
        }
        save(context, updated)
        return updated to !exists
    }

    fun updateArtistPhoto(context: Context, artistName: String, photoUrl: String): FavoritesSnapshot {
        val clean = artistName.trim()
        val cur = load(context)
        val idx = cur.artists.indexOfFirst { it.name.equals(clean, ignoreCase = true) }
        if (idx < 0 || cur.artists[idx].artworkUrl == photoUrl) return cur
        val updatedList = cur.artists.toMutableList()
        updatedList[idx] = updatedList[idx].copy(artworkUrl = photoUrl)
        val updated = cur.copy(artists = updatedList)
        save(context, updated)
        return updated
    }

    fun setAutoSaveOffline(context: Context, enabled: Boolean): FavoritesSnapshot {
        val cur = load(context).copy(autoSaveOffline = enabled)
        save(context, cur)
        return cur
    }

    fun parsePrimaryArtist(rawArtist: String): String {
        val first = rawArtist
            .split("&", ",", "feat.", "ft.", " x ", " X ", "/")
            .firstOrNull()
            ?.trim()
            .orEmpty()
        return first.ifBlank { rawArtist.trim() }
    }
}
