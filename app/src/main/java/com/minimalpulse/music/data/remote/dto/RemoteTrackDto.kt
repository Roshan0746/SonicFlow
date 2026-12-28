package com.minimalpulse.music.data.remote.dto

import com.minimalpulse.music.BuildConfig
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.domain.model.TrackSource
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

@Serializable
data class SearchResponseDto(
    val results: List<RemoteTrackDto> = emptyList()
)

@Serializable
data class RemoteTrackDto(
    val id: String,
    val title: String = "Unknown Track",
    val artist: String = "Unknown Artist",
    val album: String = "",
    @SerialName("duration_ms")
    val durationMs: Long = 0L,
    @SerialName("art_url")
    val artworkUrl: String? = null,
    val source: String = "jiosaavn"
) {
    fun toDomain(): Track {
        val base = BuildConfig.API_BASE_URL.trimEnd('/')
        val encodedId = URLEncoder.encode(id, StandardCharsets.UTF_8.name())
        val fallbackQuery = URLEncoder.encode("$title $artist".trim(), StandardCharsets.UTF_8.name())
        val cleanArt = artworkUrl?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        return Track(
            id = id,
            title = title.ifBlank { "Unknown Track" },
            artist = artist.ifBlank { "Unknown Artist" },
            album = album,
            durationMs = durationMs,
            artworkUrl = cleanArt,
            streamUrl = "$base/api/stream/$encodedId?quality_kbps=320&fallback_query=$fallbackQuery",
            source = TrackSource.ONLINE,
            downloadStatus = DownloadStatus.NOT_DOWNLOADED
        )
    }
}
