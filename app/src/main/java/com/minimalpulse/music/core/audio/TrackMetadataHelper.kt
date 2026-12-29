package com.minimalpulse.music.core.audio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.minimalpulse.music.domain.model.Track
import java.io.File
import java.util.Locale

data class AudioSpecInfo(
    val format: String,
    val bitrate: String,
    val sampleRate: String,
    val fileSize: String,
    val duration: String,
    val sourceLabel: String,
    val location: String
)

object TrackMetadataHelper {
    fun inspect(context: Context, track: Track): AudioSpecInfo {
        val localPath = track.localPath?.takeIf { it.isNotBlank() }
        val streamUri = track.streamUrl
        var mime = ""
        var bitrateKbps = 0
        var sampleRateHz = 0
        var fileBytes = 0L

        if (localPath != null) {
            runCatching {
                val f = File(localPath)
                if (f.exists()) fileBytes = f.length()
            }
        }

        val retriever = MediaMetadataRetriever()
        runCatching {
            when {
                localPath != null && File(localPath).exists() -> retriever.setDataSource(localPath)
                streamUri.startsWith("content://") -> retriever.setDataSource(context, Uri.parse(streamUri))
                else -> Unit
            }
            mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE).orEmpty()
            bitrateKbps = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0) / 1000
            sampleRateHz = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
        }
        runCatching { retriever.release() }

        val formatLabel = when {
            mime.contains("flac", true) -> "FLAC (Lossless)"
            mime.contains("mp4", true) || mime.contains("m4a", true) || mime.contains("aac", true) -> "M4A / AAC"
            mime.contains("mpeg", true) || mime.contains("mp3", true) -> "MP3"
            mime.contains("opus", true) || mime.contains("ogg", true) -> "OGG / Opus"
            mime.isNotBlank() -> mime.substringAfter('/').uppercase(Locale.US)
            track.isLocal -> "Device Audio"
            else -> "AAC Stream"
        }

        val bitrateLabel = if (bitrateKbps > 0) "$bitrateKbps kbps" else if (!track.isLocal) "320 kbps (target)" else "Unknown"
        val sampleLabel = if (sampleRateHz > 0) String.format(Locale.US, "%.1f kHz", sampleRateHz / 1000.0) else "—"
        val sizeLabel = when {
            fileBytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", fileBytes / (1024.0 * 1024.0))
            fileBytes > 0L -> String.format(Locale.US, "%.0f KB", fileBytes / 1024.0)
            else -> "Streaming"
        }
        val totalSec = (track.durationMs.coerceAtLeast(0L)) / 1000L
        val durLabel = if (totalSec > 0L) "%d:%02d".format(totalSec / 60L, totalSec % 60L) else "—"
        val srcLabel = when {
            track.isLocal -> "Device Audio"
            track.isDownloaded -> "Offline Download"
            else -> "Online Stream"
        }

        return AudioSpecInfo(
            format = formatLabel,
            bitrate = bitrateLabel,
            sampleRate = sampleLabel,
            fileSize = sizeLabel,
            duration = durLabel,
            sourceLabel = srcLabel,
            location = localPath ?: if (streamUri.startsWith("content://")) "MediaStore Library" else "Remote Stream"
        )
    }
}
