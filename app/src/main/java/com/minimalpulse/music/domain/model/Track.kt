package com.minimalpulse.music.domain.model

import androidx.compose.runtime.Immutable

enum class TrackSource {
    ONLINE,
    LOCAL
}

enum class DownloadStatus {
    NOT_DOWNLOADED,
    QUEUED,
    DOWNLOADING,
    DOWNLOADED,
    FAILED
}

/**
 * Unified track model shared by Online streaming, Offline downloads, and Local MediaStore audio.
 */
@Immutable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val streamUrl: String,
    val localPath: String? = null,
    val source: TrackSource = TrackSource.ONLINE,
    val downloadStatus: DownloadStatus = DownloadStatus.NOT_DOWNLOADED,
    val downloadProgress: Float = 0f
) {
    val isLocal: Boolean get() = source == TrackSource.LOCAL
    val isDownloaded: Boolean get() = downloadStatus == DownloadStatus.DOWNLOADED && !localPath.isNullOrBlank()

    /**
     * Always prefer offline downloaded file over network stream for instant, zero-data playback.
     */
    val playableUri: String get() = localPath?.takeIf { it.isNotBlank() } ?: streamUrl
}

@Immutable
data class QueueItem(
    val queueId: String,
    val track: Track,
    val addedAtMs: Long = System.currentTimeMillis()
)

enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

@Immutable
data class PlayerUiState(
    val currentTrack: Track? = null,
    val queue: List<QueueItem> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val sleepRemainingSec: Int = 0,
    val sleepEndOfTrack: Boolean = false,
    val crossfadeProgress: Float = 0f,
    val crossfadeNextTitle: String? = null,
    val crossfadeNextArtworkUrl: String? = null
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}
