package com.minimalpulse.music.core.search

import com.minimalpulse.music.domain.model.Track
import kotlin.math.max
import kotlin.math.min

/**
 * Elasticsearch-grade local hybrid search engine tailored for Bollywood/Hindi/English music libraries.
 *
 * Ranking signals combined with BM25-style field boosting (Title > Artist > Album):
 * 1. Exact title / artist match
 * 2. Prefix & substring match ("tum" -> "Tum Hi Ho")
 * 3. Token-order-independent match ("arijit tum" -> "Tum Hi Ho - Arijit Singh")
 * 4. Hinglish phonetic normalization ("arijeet" <-> "arijit", "ishq" <-> "ishk", "pyaar" <-> "pyar")
 * 5. Character Trigram (N-gram) Dice overlap ("tumhiho" -> "Tum Hi Ho", "kesariyaa" -> "Kesariya")
 * 6. Damerau-Levenshtein edit similarity (handles swaps, missing & extra characters)
 */
object FuzzySearchEngine {

    data class ScoredTrack(
        val track: Track,
        val score: Double
    )

    private val NOISE_ALBUMS = setOf("yt music", "youtube", "yt radio", "audius")

    fun search(
        query: String,
        tracks: List<Track>,
        minScore: Double = 0.34,
        limit: Int = 50
    ): List<Track> {
        val normalizedQuery = normalize(query.take(80))
        if (normalizedQuery.isEmpty()) return emptyList()
        val phoneticQuery = toPhonetic(normalizedQuery)
        val compactQuery = normalizedQuery.replace(" ", "")
        val queryTokens = normalizedQuery.split(" ").filter { it.isNotBlank() }
        val phoneticQueryTokens = queryTokens.map { toPhonetic(it) }
        val queryTrigrams = buildTrigrams(compactQuery)

        return tracks.asSequence()
            .mapNotNull { track ->
                val score = scoreTrack(
                    query = normalizedQuery,
                    phoneticQuery = phoneticQuery,
                    compactQuery = compactQuery,
                    queryTokens = queryTokens,
                    phoneticQueryTokens = phoneticQueryTokens,
                    queryTrigrams = queryTrigrams,
                    track = track
                )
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
        phoneticQuery: String,
        compactQuery: String,
        queryTokens: List<String>,
        phoneticQueryTokens: List<String>,
        queryTrigrams: Set<String>,
        track: Track
    ): Double {
        val title = normalize(track.title)
        val artist = normalize(track.artist)
        val rawAlbum = normalize(track.album)
        val album = if (rawAlbum in NOISE_ALBUMS) "" else rawAlbum

        val pTitle = toPhonetic(title)
        val pArtist = toPhonetic(artist)
        val pAlbum = if (album.isNotEmpty()) toPhonetic(album) else ""

        // Strong exact / prefix / substring signals with BM25-style field boosts
        if (title == query) return 1.0
        if (pTitle == phoneticQuery && phoneticQuery.isNotEmpty()) return 0.98
        if (title.startsWith(query)) return 0.96
        if (pTitle.startsWith(phoneticQuery) && phoneticQuery.isNotEmpty()) return 0.93
        if (artist.startsWith(query)) return 0.89
        if (pArtist.startsWith(phoneticQuery) && phoneticQuery.isNotEmpty()) return 0.86
        if (title.contains(query)) return 0.84
        if (pTitle.contains(phoneticQuery) && phoneticQuery.isNotEmpty()) return 0.81
        if (artist.contains(query)) return 0.77
        if (pArtist.contains(phoneticQuery) && phoneticQuery.isNotEmpty()) return 0.74
        if (album.isNotEmpty() && (album.contains(query) || pAlbum.contains(phoneticQuery))) return 0.68

        // Compact substring catch ("tumhiho" inside "tum hi ho")
        val compactTitle = title.replace(" ", "")
        val compactArtist = artist.replace(" ", "")
        if (compactQuery.length >= 4 && compactTitle.contains(compactQuery)) return 0.82
        if (compactQuery.length >= 4 && compactArtist.contains(compactQuery)) return 0.74

        // Token-order-independent + per-token edit & phonetic tolerance
        val titleTokens = title.split(" ").filter { it.isNotBlank() }
        val artistTokens = artist.split(" ").filter { it.isNotBlank() }
        val albumTokens = if (album.isNotEmpty()) album.split(" ").filter { it.isNotBlank() } else emptyList()
        if (titleTokens.isEmpty() && artistTokens.isEmpty() && albumTokens.isEmpty()) return 0.0

        var matchedTokenScore = 0.0
        for (i in queryTokens.indices) {
            val qToken = queryTokens[i]
            val pqToken = phoneticQueryTokens[i]
            var bestForToken = 0.0

            // Title boost = 1.0, Artist boost = 0.92, Album boost = 0.78
            bestForToken = max(bestForToken, bestTokenScore(qToken, pqToken, titleTokens, 1.0))
            if (bestForToken < 1.0) {
                bestForToken = max(bestForToken, bestTokenScore(qToken, pqToken, artistTokens, 0.92))
            }
            if (bestForToken < 0.78 && albumTokens.isNotEmpty()) {
                bestForToken = max(bestForToken, bestTokenScore(qToken, pqToken, albumTokens, 0.78))
            }
            matchedTokenScore += bestForToken
        }

        val tokenAverage = matchedTokenScore / queryTokens.size
        val fullTitleSim = max(
            damerauLevenshteinSimilarity(query, title),
            damerauLevenshteinSimilarity(phoneticQuery, pTitle) * 0.96
        ) * 0.95
        val fullArtistSim = max(
            damerauLevenshteinSimilarity(query, artist),
            damerauLevenshteinSimilarity(phoneticQuery, pArtist) * 0.96
        ) * 0.85

        // Character trigram Dice similarity (catches joined/split/extra-letter spelling mistakes)
        val titleTrigramSim = trigramDice(queryTrigrams, buildTrigrams(compactTitle)) * 0.92
        val artistTrigramSim = trigramDice(queryTrigrams, buildTrigrams(compactArtist)) * 0.84
        val phoneticTrigramSim = trigramDice(
            buildTrigrams(toPhonetic(compactQuery)),
            buildTrigrams(pTitle.replace(" ", ""))
        ) * 0.90

        return max(
            max(tokenAverage, max(fullTitleSim, fullArtistSim)),
            max(titleTrigramSim, max(artistTrigramSim, phoneticTrigramSim))
        )
    }

    private fun bestTokenScore(
        qToken: String,
        pqToken: String,
        targetTokens: List<String>,
        fieldWeight: Double
    ): Double {
        var best = 0.0
        for (tToken in targetTokens) {
            val ptToken = toPhonetic(tToken)
            val sim = when {
                tToken == qToken -> 1.0
                ptToken == pqToken && pqToken.isNotEmpty() -> 0.95
                tToken.startsWith(qToken) -> 0.92
                ptToken.startsWith(pqToken) && pqToken.length >= 2 -> 0.88
                tToken.contains(qToken) -> 0.80
                ptToken.contains(pqToken) && pqToken.length >= 3 -> 0.76
                else -> max(
                    damerauLevenshteinSimilarity(qToken, tToken),
                    damerauLevenshteinSimilarity(pqToken, ptToken) * 0.94
                )
            }
            val weighted = sim * fieldWeight
            if (weighted > best) best = weighted
            if (best >= fieldWeight) break
        }
        return best
    }

    private fun normalize(input: String): String {
        return input
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Lightweight Hinglish + English phonetic normalizer.
     * Maps common spelling variants to the same canonical skeleton:
     * "arijeet" == "arijit", "ishq" == "ishk", "pyaar" == "pyar", "phir" == "fir".
     */
    private fun toPhonetic(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        val replaced = input
            .replace("ph", "f")
            .replace("kh", "k")
            .replace("gh", "g")
            .replace("bh", "b")
            .replace("th", "t")
            .replace("dh", "d")
            .replace("sh", "s")
            .replace("ch", "c")
            .replace("jh", "j")
            .replace("q", "k")
            .replace("v", "w")
            .replace("z", "j")
            .replace("ee", "i")
            .replace("ea", "i")
            .replace("oo", "u")
            .replace("ou", "u")
            .replace("aa", "a")
            .replace("ai", "e")
            .replace("y", "i")
        var prev = ' '
        for (ch in replaced) {
            // Collapse consecutive duplicate letters ("kesariyaa" -> "kesariya", "aashiqui" -> "asiki")
            if (ch == prev && ch != ' ') continue
            sb.append(ch)
            prev = ch
        }
        return sb.toString().trim()
    }

    private fun buildTrigrams(compact: String): Set<String> {
        if (compact.isEmpty()) return emptySet()
        if (compact.length < 3) return setOf(compact)
        val out = HashSet<String>(compact.length)
        for (i in 0..compact.length - 3) {
            out.add(compact.substring(i, i + 3))
        }
        return out
    }

    private fun trigramDice(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var overlap = 0
        val smaller = if (a.size <= b.size) a else b
        val larger = if (a.size <= b.size) b else a
        for (g in smaller) {
            if (g in larger) overlap++
        }
        if (overlap == 0) return 0.0
        return (2.0 * overlap.toDouble()) / (a.size + b.size).toDouble()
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
