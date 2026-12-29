package com.minimalpulse.music.core.backup

import android.content.Context
import android.net.Uri
import com.minimalpulse.music.core.prefs.PlayHistoryEntry
import com.minimalpulse.music.core.prefs.PlayHistoryStore
import com.minimalpulse.music.core.prefs.PlaylistStore
import com.minimalpulse.music.core.prefs.SavedOfflineStore
import com.minimalpulse.music.core.prefs.SavedOfflineTrack
import com.minimalpulse.music.core.prefs.TasteProfile
import com.minimalpulse.music.core.prefs.TasteProfileStore
import com.minimalpulse.music.core.prefs.UserPlaylist
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PixelBackupPayload(
    val version: Int = 1,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val playlists: List<UserPlaylist> = emptyList(),
    val history: List<PlayHistoryEntry> = emptyList(),
    val tasteProfile: TasteProfile? = null,
    val savedOfflineTracks: List<SavedOfflineTrack> = emptyList()
)

object BackupHelper {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun exportToUri(context: Context, uri: Uri): Result<String> = runCatching {
        val payload = PixelBackupPayload(
            playlists = PlaylistStore.load(context),
            history = PlayHistoryStore.load(context),
            tasteProfile = TasteProfileStore.load(context),
            savedOfflineTracks = SavedOfflineStore.load(context)
        )
        val encoded = json.encodeToString(payload)
        val out = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Could not open backup destination")
        out.use { it.write(encoded.toByteArray(Charsets.UTF_8)) }
        "Exported ${payload.playlists.size} playlist(s), ${payload.savedOfflineTracks.size} offline song(s)"
    }

    fun importFromUri(context: Context, uri: Uri): Result<PixelBackupPayload> = runCatching {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not read backup file")
        val raw = stream.use { it.readBytes().toString(Charsets.UTF_8) }
        val payload = json.decodeFromString<PixelBackupPayload>(raw)
        if (payload.playlists.isNotEmpty()) {
            PlaylistStore.save(context, payload.playlists)
        }
        if (payload.history.isNotEmpty()) {
            val prefs = context.getSharedPreferences("pixel_player_history", Context.MODE_PRIVATE)
            prefs.edit().putString("history_json", json.encodeToString(payload.history)).apply()
        }
        payload.tasteProfile?.let { TasteProfileStore.mergeRemote(context, it) }
        if (payload.savedOfflineTracks.isNotEmpty()) {
            SavedOfflineStore.mergeRemote(context, payload.savedOfflineTracks)
        }
        payload
    }
}
