package com.minimalpulse.music.core.util

import com.minimalpulse.music.domain.model.Track

/**
 * Resolves a meaningful album or movie name for a Track.
 * Handles generic streaming placeholders ("YT Music", "YouTube", etc.)
 * and extracts Bollywood / OST movie titles from patterns like:
 *   "Aakhri Ishq (From \"Dhurandhar The Revenge\")"
 *   "Tum Ho (From 'Rockstar')"
 *   "Nadaan Parinde [From Rockstar]"
 */
object AlbumResolver {

    private val GENERIC_ALBUMS = setOf(
        "",
        "yt music",
        "youtube",
        "youtube music",
        "yt radio",
        "audius",
        "jiosaavn",
        "saavn",
        "unknown",
        "unknown album",
        "single",
        "music",
        "download",
        "downloads",
        "online"
    )

    private val FROM_QUOTED_REGEX = Regex(
        """[\(\[]\s*from\s+["'“”‘’]([^"'“”‘’]{2,80})["'“”‘’]\s*[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val FROM_PLAIN_REGEX = Regex(
        """[\(\[]\s*from\s+([^\)\]]{2,80})\s*[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val FROM_DASH_REGEX = Regex(
        """\s[-–—]\s*from\s+["'“”‘’]?([^"'“”‘’|•·]{2,80})["'“”‘’]?$""",
        RegexOption.IGNORE_CASE
    )

    fun resolveAlbumName(track: Track): String? {
        val rawAlbum = track.album.trim()
        if (rawAlbum.lowercase() !in GENERIC_ALBUMS && rawAlbum.length >= 2) {
            return cleanAlbumText(rawAlbum)
        }
        val title = track.title.trim()
        FROM_QUOTED_REGEX.find(title)?.groupValues?.getOrNull(1)?.let { return cleanAlbumText(it) }
        FROM_PLAIN_REGEX.find(title)?.groupValues?.getOrNull(1)?.let { return cleanAlbumText(it) }
        FROM_DASH_REGEX.find(title)?.groupValues?.getOrNull(1)?.let { return cleanAlbumText(it) }
        return null
    }

    fun matchesAlbum(track: Track, albumName: String): Boolean {
        val target = normalizeKey(albumName)
        if (target.length < 2) return false
        val resolved = resolveAlbumName(track)?.let(::normalizeKey)
        if (resolved != null && (resolved == target || resolved.contains(target) || target.contains(resolved))) {
            return true
        }
        val titleNorm = normalizeKey(track.title)
        return titleNorm.contains("from $target") || (target.length >= 5 && titleNorm.contains(target))
    }

    private fun cleanAlbumText(raw: String): String {
        return raw
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('"', '\'', '“', '”', '‘', '’', '-', ' ')
    }

    private fun normalizeKey(text: String): String {
        return text
            .lowercase()
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
