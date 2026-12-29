package com.minimalpulse.music.core.search

import com.minimalpulse.music.domain.model.Track
import kotlin.math.max
import kotlin.math.min

/**
 * High-speed hybrid Fuzzy Search engine tailored for music libraries.
 *
 * Scoring priority:
 * 1. Exact title / artist match
 * 2. Prefix match ("tum" -> "Tum Hi Ho")
 * 3. Substring match ("hi ho" -> "Tum Hi Ho")
 * 4. Token-order-independent match ("arijit tum" -> "Tum Hi Ho - Arijit Singh")
 * 5. Typo-tolerant Damerau-Levenshtein similarity ("arjit" -> "Arijit", "kesriya" -> "Kesariya")
 */
object FuzzySearchEngine {

    data class ScoredTrack(
        val track: Track,
        val score: Double
    )

    fun search(
        query: String,
        tracks: List<Track>,
        minScore: Double = 0.34,
        limit: Int = 50
    ): List<Track> {
        val normalizedQuery = normalize(query.take(80))
        if (normalizedQuery.isEmpty()) return emptyList()
        val queryTokens = normalizedQuery.split(" ").filter { it.isNotBlank() }

        return tracks.asSequence()
            .mapNotNull { track ->
                val score = scoreTrack(normalizedQuery, queryTokens, track)
                if (score >= minScore) ScoredTrack(track, score) else null
            }
            .sortedWith(
                compareByDescending<ScoredTrack> { it.score }
                    .thenByDescending { it.track.isDownloaded || it.track.isLocal }

            )
            .take(limit)
            .map { it.track }
            .toList()
    }

    private fun scoreTrack(
        query: String,
        queryTokens: List<String>,
        track: Track
    ): Double {
        val title = normalize(track.title)
        val artist = normalize(track.artist)
        val rawAlbum = normalize(track.album)
        val album = if (rawAlbum in setOf("yt music", "youtube", "yt radio", "audius")) "" else rawAlbum
        val combined = "$title $artist $album"

        // Instant strong signals
        if (title == query) return 1.0
        if (title.startsWith(query)) return 0.96
        if (artist.startsWith(query)) return 0.88
        if (title.contains(query)) return 0.84
        if (artist.contains(query)) return 0.76
        if (album.isNotEmpty() && album.contains(query)) return 0.68

        // Token-order-independent + per-token typo tolerance
        val targetTokens = combined.split(" ").filter { it.isNotBlank() }
        if (targetTokens.isEmpty()) return 0.0

        var matchedTokenScore = 0.0
        for (qToken in queryTokens) {
            var bestForToken = 0.0
            for (tToken in targetTokens) {
                val sim = when {
                    tToken == qToken -> 1.0
                    tToken.startsWith(qToken) -> 0.92
                    tToken.contains(qToken) -> 0.80
                    else -> damerauLevenshteinSimilarity(qToken, tToken)
                }
                if (sim > bestForToken) bestForToken = sim
                if (bestForToken == 1.0) break
            }
            matchedTokenScore += bestForToken
        }

        val tokenAverage = matchedTokenScore / queryTokens.size
        val fullTitleSimilarity = damerauLevenshteinSimilarity(query, title) * 0.95
        val fullArtistSimilarity = damerauLevenshteinSimilarity(query, artist) * 0.85

        return max(tokenAverage, max(fullTitleSimilarity, fullArtistSimilarity))
    }

    private fun normalize(input: String): String {
        return input
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Normalized Damerau-Levenshtein similarity in [0.0, 1.0].
     * Handles insertions, deletions, substitutions, and adjacent transpositions ("arjit" <-> "arijit").
     */
    private fun damerauLevenshteinSimilarity(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0

        val lenA = a.length
        val lenB = b.length
        if (lenA > 64 || lenB > 64) return 0.0
        val maxLen = max(lenA, lenB)

        // Early exit if length gap makes a good match impossible
        if (kotlin.math.abs(lenA - lenB) > max(2, maxLen / 2)) return 0.0

        val dp = Array(lenA + 1) { IntArray(lenB + 1) }
        for (i in 0..lenA) dp[i][0] = i
        for (j in 0..lenB) dp[0][j] = j

        for (i in 1..lenA) {
            for (j in 1..lenB) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    dp[i][j] = min(dp[i][j], dp[i - 2][j - 2] + 1)
                }
            }
        }

        val distance = dp[lenA][lenB]
        return 1.0 - (distance.toDouble() / maxLen.toDouble())
    }
}
