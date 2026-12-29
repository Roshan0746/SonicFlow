package com.minimalpulse.music.core.prefs

import android.content.Context
import com.minimalpulse.music.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

@Serializable
data class TasteProfile(
    val dayArtistScores: Map<String, Int> = emptyMap(),
    val nightArtistScores: Map<String, Int> = emptyMap(),
    val morningArtistScores: Map<String, Int> = emptyMap(),
    val afternoonArtistScores: Map<String, Int> = emptyMap(),
    val eveningArtistScores: Map<String, Int> = emptyMap(),
    val trackScores: Map<String, Int> = emptyMap(),
    val recentPlayedIds: List<String> = emptyList(),
    val artistSkipCooldownMs: Map<String, Long> = emptyMap(),
    val artistSkipStreak: Map<String, Int> = emptyMap(),
    val transitions: Map<String, Map<String, Int>> = emptyMap(),
    val lastCompletedTrackId: String? = null,
    val lastDecayAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

/**
 * Offline Taste Brain V2 (100% on-device & backwards-compatible with Cloud Sync):
 * - 4-Window Mood Profile (Morning 05-11, Afternoon 12-16, Evening 17-21, Night 22-04)
 *   + mirrors into legacy day/night maps for full backwards compatibility
 * - Multi-artist credit (credits every collaborating artist instead of only the first)
 * - Co-play transition graph (tracks natural A -> B session flow)
 * - Same-album / movie soundtrack bonus (+8)
 * - 7-day gentle score decay (* 0.92) so taste stays current
 * - Diversity guard (max 2 songs per primary artist in a batch)
 */
object TasteProfileStore {
    private const val PREFS_NAME = "pixel_player_taste"
    private const val KEY_PROFILE_JSON = "taste_profile_json"
    private const val MAX_RECENT = 40
    private const val MAX_TRANSITION_SOURCES = 80
    private const val MAX_TRANSITIONS_PER_SOURCE = 8
    private const val COOLDOWN_MS = 30 * 60 * 1000L
    private const val DECAY_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L

    private val ARTIST_SPLIT_REGEX = Regex(",|&|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bwith\\b|\\s+x\\s+", RegexOption.IGNORE_CASE)
    private val FROM_REGEX = Regex("from\\s+[\"'(\\[]?([^\"')\\]]+)", RegexOption.IGNORE_CASE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private enum class MoodWindow { MORNING, AFTERNOON, EVENING, NIGHT }

    private fun currentMoodWindow(): MoodWindow {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..11 -> MoodWindow.MORNING
            in 12..16 -> MoodWindow.AFTERNOON
            in 17..21 -> MoodWindow.EVENING
            else -> MoodWindow.NIGHT
        }
    }

    fun isNightWindow(): Boolean = currentMoodWindow() == MoodWindow.NIGHT

    private fun splitArtists(raw: String): List<String> {
        return raw.split(ARTIST_SPLIT_REGEX)
            .map { it.trim().lowercase().take(40) }
            .filter { it.length >= 2 }
            .distinct()
            .take(5)
    }

    private fun primaryArtistKey(raw: String): String {
        return splitArtists(raw).firstOrNull().orEmpty()
    }

    private fun extractAlbumKey(track: Track): String {
        val explicit = track.album.trim().lowercase()
        if (explicit.length >= 3 && explicit != "unknown" && explicit != "unknown album" && explicit != "single") {
            return explicit.take(40)
        }
        val m = FROM_REGEX.find(track.title)
        return m?.groupValues?.getOrNull(1)?.trim()?.lowercase()?.take(40).orEmpty()
    }

    private fun applyDecayIfDue(p: TasteProfile, nowMs: Long): TasteProfile {
        if (p.lastDecayAtMs == 0L) return p.copy(lastDecayAtMs = nowMs)
        if (nowMs - p.lastDecayAtMs < DECAY_INTERVAL_MS) return p
        fun decayMap(m: Map<String, Int>): Map<String, Int> = m.mapValues { (_, v) ->
            (v * 0.92f).roundToInt()
        }.filterValues { it != 0 }
        return p.copy(
            dayArtistScores = decayMap(p.dayArtistScores),
            nightArtistScores = decayMap(p.nightArtistScores),
            morningArtistScores = decayMap(p.morningArtistScores),
            afternoonArtistScores = decayMap(p.afternoonArtistScores),
            eveningArtistScores = decayMap(p.eveningArtistScores),
            trackScores = decayMap(p.trackScores),
            lastDecayAtMs = nowMs
        )
    }

    fun load(context: Context): TasteProfile {
        val raw = prefs(context).getString(KEY_PROFILE_JSON, null) ?: return TasteProfile()
        val decoded = runCatching { json.decodeFromString<TasteProfile>(raw) }.getOrDefault(TasteProfile())
        return applyDecayIfDue(decoded, System.currentTimeMillis())
    }

    fun save(context: Context, profile: TasteProfile) {
        val stamped = profile.copy(updatedAtMs = System.currentTimeMillis())
        prefs(context).edit().putString(KEY_PROFILE_JSON, json.encodeToString(stamped)).apply()
    }

    fun reset(context: Context) {
        prefs(context).edit().remove(KEY_PROFILE_JSON).apply()
    }

    fun recordCompletion(context: Context, track: Track) {
        val p = load(context)
        val artists = splitArtists(track.artist)
        val wasRecent = p.recentPlayedIds.take(10).contains(track.id)
        val delta = if (wasRecent) 4 else 3

        // Update co-play transition graph: lastCompleted -> current
        val nextTransitions = p.transitions.toMutableMap()
        val prevId = p.lastCompletedTrackId
        if (!prevId.isNullOrBlank() && prevId != track.id) {
            val edges = (nextTransitions[prevId] ?: emptyMap()).toMutableMap()
            edges[track.id] = ((edges[track.id] ?: 0) + 1).coerceAtMost(20)
            // Keep top transitions per source
            nextTransitions[prevId] = edges.entries
                .sortedByDescending { it.value }
                .take(MAX_TRANSITIONS_PER_SOURCE)
                .associate { it.key to it.value }
            // Cap total sources
            if (nextTransitions.size > MAX_TRANSITION_SOURCES) {
                val trimKey = nextTransitions.keys.firstOrNull { it != prevId }
                if (trimKey != null) nextTransitions.remove(trimKey)
            }
        }

        val updated = updateScores(
            p = p.copy(transitions = nextTransitions, lastCompletedTrackId = track.id),
            trackId = track.id,
            artists = artists,
            trackDelta = delta,
            artistDelta = delta,
            addRecent = true,
            resetSkipStreak = true
        )
        save(context, updated)
    }

    fun recordPlaylistOrOfflineSave(context: Context, track: Track) {
        val p = load(context)
        val artists = splitArtists(track.artist)
        save(
            context,
            updateScores(
                p = p,
                trackId = track.id,
                artists = artists,
                trackDelta = 5,
                artistDelta = 4,
                addRecent = false,
                resetSkipStreak = true
            )
        )
    }

    fun recordEarlySkip(context: Context, track: Track) {
        val p = load(context)
        val artists = splitArtists(track.artist)
        val streaks = p.artistSkipStreak.toMutableMap()
        val cooldowns = p.artistSkipCooldownMs.toMutableMap()
        val now = System.currentTimeMillis()
        artists.forEach { artistKey ->
            val newStreak = (streaks[artistKey] ?: 0) + 1
            streaks[artistKey] = newStreak
            if (newStreak >= 2) {
                cooldowns[artistKey] = now + COOLDOWN_MS
                streaks[artistKey] = 0
            }
        }
        val base = updateScores(
            p = p,
            trackId = track.id,
            artists = artists,
            trackDelta = -3,
            artistDelta = -1,
            addRecent = true,
            resetSkipStreak = false
        )
        save(context, base.copy(artistSkipStreak = streaks, artistSkipCooldownMs = cooldowns))
    }

    fun scoreCandidate(
        context: Context,
        track: Track,
        radioOrderBonus: Int,
        seedTrack: Track? = null
    ): Int {
        val p = load(context)
        val artists = splitArtists(track.artist)
        val window = currentMoodWindow()
        val windowMap = when (window) {
            MoodWindow.MORNING -> p.morningArtistScores
            MoodWindow.AFTERNOON -> p.afternoonArtistScores
            MoodWindow.EVENING -> p.eveningArtistScores
            MoodWindow.NIGHT -> p.nightArtistScores
        }
        val legacyMap = if (window == MoodWindow.NIGHT) p.nightArtistScores else p.dayArtistScores

        // Average multi-artist affinity (falls back smoothly to legacy day/night maps)
        val artistScore = if (artists.isEmpty()) 0 else {
            val sum = artists.sumOf { key ->
                val winVal = windowMap[key] ?: 0
                val legVal = legacyMap[key] ?: 0
                if (winVal != 0) winVal else legVal
            }
            (sum / artists.size).coerceIn(-15, 30)
        }

        val trackScore = (p.trackScores[track.id] ?: 0).coerceIn(-15, 25)
        val now = System.currentTimeMillis()
        val cooldownPenalty = if (artists.any { (p.artistSkipCooldownMs[it] ?: 0L) > now }) 25 else 0
        val recentIdx = p.recentPlayedIds.indexOf(track.id)
        val repeatPenalty = when {
            recentIdx in 0..19 -> 40
            recentIdx >= 20 -> 15
            else -> 0
        }

        // Co-play transition bonus (A -> B flow)
        val transitionCount = if (seedTrack != null) p.transitions[seedTrack.id]?.get(track.id) ?: 0 else 0
        val transitionBonus = (transitionCount * 6).coerceAtMost(24)

        // Same-album / movie soundtrack bonus
        val albumBonus = if (seedTrack != null) {
            val seedAlbum = extractAlbumKey(seedTrack)
            val candAlbum = extractAlbumKey(track)
            if (seedAlbum.isNotEmpty() && seedAlbum == candAlbum) 8 else 0
        } else 0

        return radioOrderBonus + artistScore + trackScore + transitionBonus + albumBonus - cooldownPenalty - repeatPenalty
    }

    /**
     * Diversity Guard: prevents a single artist from flooding Made For You / Suggestions.
     * Keeps at most [maxPerArtist] tracks per primary artist in the first pass, then fills remaining slots.
     */
    fun applyDiversityGuard(ranked: List<Track>, maxPerArtist: Int = 2, limit: Int = 18): List<Track> {
        val primary = ArrayList<Track>(minOf(ranked.size, limit))
        val overflow = ArrayList<Track>()
        val artistCounts = HashMap<String, Int>()

        for (track in ranked) {
            val key = primaryArtistKey(track.artist)
            val count = if (key.isEmpty()) 0 else (artistCounts[key] ?: 0)
            if (key.isEmpty() || count < maxPerArtist) {
                primary.add(track)
                if (key.isNotEmpty()) artistCounts[key] = count + 1
            } else {
                overflow.add(track)
            }
            if (primary.size >= limit) return primary
        }
        for (track in overflow) {
            if (primary.size >= limit) break
            primary.add(track)
        }
        return primary
    }

    fun mergeRemote(context: Context, remote: TasteProfile) {
        val local = load(context)
        val mergedDay = mergeScoreMaps(local.dayArtistScores, remote.dayArtistScores)
        val mergedNight = mergeScoreMaps(local.nightArtistScores, remote.nightArtistScores)
        val mergedMorning = mergeScoreMaps(local.morningArtistScores, remote.morningArtistScores)
        val mergedAfternoon = mergeScoreMaps(local.afternoonArtistScores, remote.afternoonArtistScores)
        val mergedEvening = mergeScoreMaps(local.eveningArtistScores, remote.eveningArtistScores)
        val mergedTracks = mergeScoreMaps(local.trackScores, remote.trackScores)
        val mergedRecent = (local.recentPlayedIds + remote.recentPlayedIds).distinct().take(MAX_RECENT)
        val mergedCooldown = (local.artistSkipCooldownMs.keys + remote.artistSkipCooldownMs.keys).associateWith { k ->
            maxOf(local.artistSkipCooldownMs[k] ?: 0L, remote.artistSkipCooldownMs[k] ?: 0L)
        }.filterValues { it > System.currentTimeMillis() }

        val mergedTransitions = (local.transitions.keys + remote.transitions.keys)
            .take(MAX_TRANSITION_SOURCES)
            .associateWith { srcKey ->
                val a = local.transitions[srcKey] ?: emptyMap()
                val b = remote.transitions[srcKey] ?: emptyMap()
                (a.keys + b.keys).associateWith { dstKey -> maxOf(a[dstKey] ?: 0, b[dstKey] ?: 0) }
            }

        save(
            context,
            TasteProfile(
                dayArtistScores = mergedDay,
                nightArtistScores = mergedNight,
                morningArtistScores = mergedMorning,
                afternoonArtistScores = mergedAfternoon,
                eveningArtistScores = mergedEvening,
                trackScores = mergedTracks,
                recentPlayedIds = mergedRecent,
                artistSkipCooldownMs = mergedCooldown,
                artistSkipStreak = local.artistSkipStreak,
                transitions = mergedTransitions,
                lastCompletedTrackId = local.lastCompletedTrackId ?: remote.lastCompletedTrackId,
                lastDecayAtMs = maxOf(local.lastDecayAtMs, remote.lastDecayAtMs),
                updatedAtMs = maxOf(local.updatedAtMs, remote.updatedAtMs)
            )
        )
    }

    private fun mergeScoreMaps(a: Map<String, Int>, b: Map<String, Int>): Map<String, Int> {
        val keys = a.keys + b.keys
        return keys.associateWith { k ->
            val av = a[k] ?: 0
            val bv = b[k] ?: 0
            if (abs(av) >= abs(bv)) av else bv
        }
    }

    private fun updateScores(
        p: TasteProfile,
        trackId: String,
        artists: List<String>,
        trackDelta: Int,
        artistDelta: Int,
        addRecent: Boolean,
        resetSkipStreak: Boolean
    ): TasteProfile {
        val trackScores = p.trackScores.toMutableMap()
        trackScores[trackId] = ((trackScores[trackId] ?: 0) + trackDelta).coerceIn(-30, 60)

        val window = currentMoodWindow()
        val dayArtists = p.dayArtistScores.toMutableMap()
        val nightArtists = p.nightArtistScores.toMutableMap()
        val morningArtists = p.morningArtistScores.toMutableMap()
        val afternoonArtists = p.afternoonArtistScores.toMutableMap()
        val eveningArtists = p.eveningArtistScores.toMutableMap()

        val legacyTarget = if (window == MoodWindow.NIGHT) nightArtists else dayArtists
        val windowTarget = when (window) {
            MoodWindow.MORNING -> morningArtists
            MoodWindow.AFTERNOON -> afternoonArtists
            MoodWindow.EVENING -> eveningArtists
            MoodWindow.NIGHT -> nightArtists
        }

        artists.forEach { key ->
            legacyTarget[key] = ((legacyTarget[key] ?: 0) + artistDelta).coerceIn(-30, 60)
            if (windowTarget !== legacyTarget) {
                windowTarget[key] = ((windowTarget[key] ?: 0) + artistDelta).coerceIn(-30, 60)
            }
        }

        val recent = if (addRecent) {
            (listOf(trackId) + p.recentPlayedIds.filter { it != trackId }).take(MAX_RECENT)
        } else {
            p.recentPlayedIds
        }

        val streaks = p.artistSkipStreak.toMutableMap()
        if (resetSkipStreak) {
            artists.forEach { streaks.remove(it) }
        }

        return p.copy(
            dayArtistScores = dayArtists,
            nightArtistScores = nightArtists,
            morningArtistScores = morningArtists,
            afternoonArtistScores = afternoonArtists,
            eveningArtistScores = eveningArtists,
            trackScores = trackScores,
            recentPlayedIds = recent,
            artistSkipStreak = streaks
        )
    }
}
