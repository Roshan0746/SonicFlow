package com.minimalpulse.music.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.domain.model.TrackSource

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUrl: String?,
    val streamUrl: String,
    val localPath: String?,
    val source: String,
    val downloadStatus: String,
    val downloadProgress: Float,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun toDomain(): Track = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        streamUrl = streamUrl,
        localPath = localPath,
        source = runCatching { TrackSource.valueOf(source) }.getOrDefault(TrackSource.ONLINE),
        downloadStatus = runCatching { DownloadStatus.valueOf(downloadStatus) }
            .getOrDefault(DownloadStatus.NOT_DOWNLOADED),
        downloadProgress = downloadProgress
    )

    companion object {
        fun fromDomain(track: Track): TrackEntity = TrackEntity(
            id = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs,
            artworkUrl = track.artworkUrl,
            streamUrl = track.streamUrl,
            localPath = track.localPath,
            source = track.source.name,
            downloadStatus = track.downloadStatus.name,
            downloadProgress = track.downloadProgress
        )
    }
}

@Entity(tableName = "recent_searches")
data class RecentSearchEntity(
    @PrimaryKey val query: String,
    val searchedAtMs: Long = System.currentTimeMillis()
)
