package com.minimalpulse.music.core.vibe

import com.minimalpulse.music.domain.model.Track
import java.util.Locale
import kotlin.math.abs

enum class VibeLanguage(val code: String, val label: String) {
    HINDI("hi", "Hindi"),
    MARATHI("mr", "Marathi"),
    PUNJABI("pa", "Punjabi"),
    ENGLISH("en", "English"),
    UNKNOWN("any", "Mix")
}

enum class VibeMood(val label: String, val targetEnergy: Float) {
    SAD("Sad", 0.28f),
    ROMANTIC("Romantic", 0.42f),
    CHILL("Chill", 0.36f),
    PARTY("Party", 0.90f),
    DEVOTIONAL("Devotional", 0.32f),
    ENERGETIC("Energetic", 0.80f),
    GENERAL("Flow", 0.52f)
}

enum class VibeEra(val label: String) {
    RETRO_90S("90s"),
    CLASSIC_2000S("2000s"),
    ERA_2010S("2010s"),
    LATEST("Latest"),
    ANY("Any")
}

data class TrackVibeFingerprint(
    val trackId: String,
    val language: VibeLanguage,
    val mood: VibeMood,
    val era: VibeEra,
    val energy: Float,
    val primaryArtist: String,
    val isRawLocal: Boolean
) {
    val pillLabel: String
        get() = when {
            language != VibeLanguage.UNKNOWN && mood != VibeMood.GENERAL -> "${language.label} • ${mood.label}"
            language != VibeLanguage.UNKNOWN -> language.label
            mood != VibeMood.GENERAL -> mood.label
            else -> "Smart Flow"
        }
}

/**
 * Lightweight on-device Adaptive Vibe Engine (zero heavy ML, zero battery hit).
 * Classifies both online/app-downloaded songs and messy local storage MP3s using:
 * 1. Folder hints (e.g. Marathi_320kbps, EdM, Mood)
 * 2. Artist/composer cluster dictionary (KK, Atif, Ajay-Atul, Amitraj, Badshah, etc.)
 * 3. Cleaned title/filename mood & era keywords
 */
object VibeEngine {

    private val marathiArtists = setOf(
        "ajay atul", "ajay-atul", "amitraj", "avadhoot gupte", "swapnil bandodkar",
        "bela shende", "ketaki mategaonkar", "devdutta manisha baji", "suvarna rathod",
        "harshavardhan wavare", "arya ambekar", "nilesh moharir", "shankar mahadevan"
    )
    private val sad2000sArtists = setOf(
        "kk", "k.k.", "atif aslam", "mohit chauhan", "himesh reshammiya",
        "shafqat amanat ali", "mustafa zahid", "jal", "roop kumar rathod", "ankit tiwari"
    )
    private val romanticArtists = setOf(
        "arijit singh", "pritam", "shreya ghoshal", "jubin nautiyal",
        "armaan malik", "vishal mishra", "darshan raval", "sonu nigam", "javed ali"
    )
    private val partyArtists = setOf(
        "badshah", "yo yo honey singh", "honey singh", "neha kakkar", "mika singh",
        "nucleya", "diljit dosanjh", "guru randhawa", "benny dayal", "dj"
    )
    private val edmArtists = setOf(
        "avicii", "david guetta", "calvin harris", "zedd", "martin garrix",
        "alan walker", "marshmello", "skrillex", "tiesto", "chainsmokers"
    )

    private val sadWords = listOf(
        "sad", "alone", "heartbreak", "bewafa", "dard", "tadap", "judai", "alvida",
        "bhula", "khamosh", "tanha", "aansoo", "rona", "yaad", "abhi abhi", "zara sa",
        "aadat", "aaj bhi", "maula mere", "unplugged", "acoustic", "silent"
    )
    private val romanticWords = listOf(
        "love", "pyar", "ishq", "dil", "mohabbat", "hawayein", "romantic", "tum hi",
        "tera hone", "ved", "sukh kalale", "preet", "aatach baya", "jagana he nyara",
        "saajna", "dhadak", "jaan", "sanam", "rehna", "tula"
    )
    private val partyWords = listOf(
        "party", "dj", "remix", "club", "mashup", "dance", "bass", "chull",
        "chashma", "badtameez", "thumakda", "bhangra", "edm", "drop", "banger"
    )
    private val chillWords = listOf("lofi", "lo-fi", "slowed", "reverb", "chill", "night", "rain", "sleep", "mood")
    private val devotionalWords = listOf("aarti", "bhajan", "mantra", "chalisa", "shiva", "ganpati", "deva", "vitthal")
    private val marathiWords = listOf(
        "marathi", "marathe", "sairat", "natarang", "apsara", "dagadi", "jhala",
        "shivaray", "sher shivraj", "subhedar", "ved", "man mandira", "tula", "majha", "aai"
    )
    private val punjabiWords = listOf("punjabi", "patiala", "bhangra", "mundeya", "jatt", "sohneya", "ve kamleya")

    @Volatile
    private var currentAnchor: TrackVibeFingerprint? = null

    private val sessionPenalizedArtists = mutableSetOf<String>()

    fun setAnchor(track: Track): TrackVibeFingerprint {
        val fp = classify(track)
        currentAnchor = fp
        return fp
    }

    fun getAnchor(): TrackVibeFingerprint? = currentAnchor

    fun penalizeSkippedArtist(track: Track) {
        val primary = normalizeArtist(track.artist)
        if (primary.isNotBlank()) {
            sessionPenalizedArtists.add(primary)
        }
    }

    fun resetSessionPenalties() {
        sessionPenalizedArtists.clear()
    }

    fun isRawLocalTrack(track: Track): Boolean = track.isLocal && !track.isDownloaded

    fun cleanText(raw: String): String {
        return raw.lowercase(Locale.ROOT)
            .replace(Regex("pagalworld(\\.com)?|320\\s*kbps|128\\s*kbps|192\\s*kbps|official\\s*video|lyrics?|full\\s*song"), " ")
            .replace(Regex("[_\\-.()\\[\\]]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun normalizeArtist(raw: String): String {
        return raw.lowercase(Locale.ROOT)
            .split(",", "&", "feat.", "ft.")
            .firstOrNull()
            .orEmpty()
            .trim()
    }

    fun classify(track: Track): TrackVibeFingerprint {
        val cleanTitle = cleanText(track.title)
        val cleanArtist = cleanText(track.artist)
        val cleanAlbum = cleanText(track.album)
        val folderHint = cleanText(track.localPath.orEmpty().substringBeforeLast('/', ""))
        val combined = "$cleanTitle $cleanArtist $cleanAlbum $folderHint"
        val primaryArtist = normalizeArtist(track.artist)

        val language = when {
            folderHint.contains("marathi") || marathiWords.any { combined.contains(it) } ||
                marathiArtists.any { cleanArtist.contains(it) } -> VibeLanguage.MARATHI
            folderHint.contains("punjabi") || punjabiWords.any { combined.contains(it) } -> VibeLanguage.PUNJABI
            edmArtists.any { cleanArtist.contains(it) } || folderHint.contains("english") -> VibeLanguage.ENGLISH
            sad2000sArtists.any { cleanArtist.contains(it) } ||
                romanticArtists.any { cleanArtist.contains(it) } ||
                partyArtists.any { cleanArtist.contains(it) } ||
                folderHint.contains("hindi") || folderHint.contains("bollywood") -> VibeLanguage.HINDI
            else -> VibeLanguage.UNKNOWN
        }

        val mood = when {
            devotionalWords.any { combined.contains(it) } -> VibeMood.DEVOTIONAL
            folderHint.contains("edm") || edmArtists.any { cleanArtist.contains(it) } ||
                partyWords.any { combined.contains(it) } || partyArtists.any { cleanArtist.contains(it) } -> VibeMood.PARTY
            sadWords.any { combined.contains(it) } -> VibeMood.SAD
            chillWords.any { combined.contains(it) } -> VibeMood.CHILL
            romanticWords.any { combined.contains(it) } -> VibeMood.ROMANTIC
            sad2000sArtists.any { cleanArtist.contains(it) } -> VibeMood.SAD
            romanticArtists.any { cleanArtist.contains(it) } || marathiArtists.any { cleanArtist.contains(it) } -> VibeMood.ROMANTIC
            else -> VibeMood.GENERAL
        }

        val era = when {
            sad2000sArtists.any { cleanArtist.contains(it) } -> VibeEra.CLASSIC_2000S
            combined.contains("90s") -> VibeEra.RETRO_90S
            partyArtists.any { cleanArtist.contains(it) } || edmArtists.any { cleanArtist.contains(it) } -> VibeEra.LATEST
            else -> VibeEra.ERA_2010S
        }

        val energy = when (mood) {
            VibeMood.PARTY -> 0.92f
            VibeMood.ENERGETIC -> 0.80f
            VibeMood.ROMANTIC -> 0.42f
            VibeMood.CHILL -> 0.34f
            VibeMood.DEVOTIONAL -> 0.30f
            VibeMood.SAD -> 0.28f
            VibeMood.GENERAL -> 0.52f
        }

        return TrackVibeFingerprint(
            trackId = track.id,
            language = language,
            mood = mood,
            era = era,
            energy = energy,
            primaryArtist = primaryArtist,
            isRawLocal = isRawLocalTrack(track)
        )
    }

    /**
     * Scores candidate track similarity against the current Vibe Anchor.
     * Weighted formula: 35% mood + 25% language (hard penalty on mismatch) + 15% era + 15% energy + 10% artist cluster.
     */
    fun scoreCandidate(anchor: TrackVibeFingerprint, candidate: Track): Float {
        if (candidate.id == anchor.trackId) return -1f
        val fp = classify(candidate)

        val moodScore = when {
            anchor.mood == fp.mood -> 1.0f
            (anchor.mood == VibeMood.SAD && fp.mood == VibeMood.CHILL) ||
                (anchor.mood == VibeMood.CHILL && fp.mood == VibeMood.SAD) ||
                (anchor.mood == VibeMood.SAD && fp.mood == VibeMood.ROMANTIC) -> 0.65f
            (anchor.mood == VibeMood.PARTY && fp.mood == VibeMood.ENERGETIC) -> 0.82f
            else -> 0.15f
        }

        val langScore = when {
            anchor.language == VibeLanguage.UNKNOWN || fp.language == VibeLanguage.UNKNOWN -> 0.60f
            anchor.language == fp.language -> 1.0f
            else -> -0.60f // Hard language continuity gate
        }

        val eraScore = when {
            anchor.era == fp.era -> 1.0f
            anchor.era == VibeEra.ANY || fp.era == VibeEra.ANY -> 0.70f
            else -> 0.40f
        }

        val energyScore = (1f - abs(anchor.energy - fp.energy)).coerceIn(0f, 1f)
        val artistBonus = if (anchor.primaryArtist.isNotBlank() && anchor.primaryArtist == fp.primaryArtist) 0.45f else 0.75f
        val skipPenalty = if (fp.primaryArtist in sessionPenalizedArtists) 0.55f else 0f

        return (0.35f * moodScore +
            0.25f * langScore +
            0.15f * eraScore +
            0.15f * energyScore +
            0.10f * artistBonus - skipPenalty)
    }

    fun rankCandidates(anchorTrack: Track, candidates: List<Track>, limit: Int = 12): List<Track> {
        val anchor = classify(anchorTrack)
        return candidates
            .distinctBy { it.id }
            .filter { it.id != anchorTrack.id }
            .sortedByDescending { scoreCandidate(anchor, it) }
            .take(limit)
    }
}
