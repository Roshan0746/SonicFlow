package com.minimalpulse.music.core.prefs

import android.content.Context
import com.minimalpulse.music.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Calendar

@Serializable
data class TasteProfile(
    val dayArtistScores: Map<String, Int> = emptyMap(),
    val nightArtistScores: Map<String, Int> = emptyMap(),
    val trackScores: Map<String, Int> = emptyMap(),
    val recentPlayedIds: List<String> = emptyList(),
    val artistSkipCooldownMs: Map<String, Long> = emptyMap(),
    val artistSkipStreak: Map<String, Int> = emptyMap(),
    val updatedAtMs: Long = 0L
)

/**
 * Lightweight on-device & cloud-synced Taste Profile ("Spotify-style mini brain").
 * - Separate Day (05:00-21:59) vs Night (22:00-04:59) artist mood profiles
 * - Positive signals: Completion >=80% (+3), Repeat (+4), Playlist/Offline save (+5)
 * - Negative signals: Early skip <25s (-3 track, -1 artist + 30-min cooldown after 2 skips)
 * - Anti-repeat window of last 40 played tracks
 */
object TasteProfileStore {
    private const val PREFS_NAME = "pixel_player_taste"
    private const val KEY_PROFILE_JSON = "taste_profile_json"
    private const val MAX_RECENT = 40
    private const val COOLDOWN_MS = 30 * 60 * 1000L

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isNightWindow(): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return hour >= 22 || hour < 5
    }

    private fun normalizeArtist(raw: String): String {
        return raw.lowercase()
            .substringBefore(",")
            .substringBefore("&")
            .substringBefore("feat.")
            .substringBefore("ft.")
            .trim()
            .take(40)
    }

    fun load(context: Context): TasteProfile {
        val raw = prefs(context).getString(KEY_PROFILE_JSON, null) ?: return TasteProfile()
        return runCatching { json.decodeFromString<TasteProfile>(raw) }.getOrDefault(TasteProfile())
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
        val artistKey = normalizeArtist(track.artist)
        val wasRecent = p.recentPlayedIds.take(10).contains(track.id)
        val delta = if (wasRecent) 4 else 3
        save(
            context,
            updateScores(
                p = p,
                trackId = track.id,
                artistKey = artistKey,
                trackDelta = delta,
                artistDelta = delta,
                addRecent = true,
                resetSkipStreak = true
            )
        )
    }

    fun recordPlaylistOrOfflineSave(context: Context, track: Track) {
        val p = load(context)
        val artistKey = normalizeArtist(track.artist)
        save(
            context,
            updateScores(
                p = p,
                trackId = track.id,
                artistKey = artistKey,
                trackDelta = 5,
                artistDelta = 4,
                addRecent = false,
                resetSkipStreak = true
            )
        )
    }

    fun recordEarlySkip(context: Context, track: Track) {
        val p = load(context)
        val artistKey = normalizeArtist(track.artist)
        val streaks = p.artistSkipStreak.toMutableMap()
        val cooldowns = p.artistSkipCooldownMs.toMutableMap()
        if (artistKey.isNotEmpty()) {
            val newStreak = (streaks[artistKey] ?: 0) + 1
            streaks[artistKey] = newStreak
            if (newStreak >= 2) {
                cooldowns[artistKey] = System.currentTimeMillis() + COOLDOWN_MS
                streaks[artistKey] = 0
            }
        }
        val base = updateScores(
            p = p,
            trackId = track.id,
            artistKey = artistKey,
            trackDelta = -3,
            artistDelta = -1,
            addRecent = true,
            resetSkipStreak = false
        )
        save(context, base.copy(artistSkipStreak = streaks, artistSkipCooldownMs = cooldowns))
    }

    fun scoreCandidate(context: Context, track: Track, radioOrderBonus: Int): Int {
        val p = load(context)
        val artistKey = normalizeArtist(track.artist)
        val artistMap = if (isNightWindow()) p.nightArtistScores else p.dayArtistScores
        val artistScore = (artistMap[artistKey] ?: 0).coerceIn(-15, 30)
        val trackScore = (p.trackScores[track.id] ?: 0).coerceIn(-15, 25)
        val cooldownUntil = p.artistSkipCooldownMs[artistKey] ?: 0L
        val cooldownPenalty = if (cooldownUntil > System.currentTimeMillis()) 25 else 0
        val recentIdx = p.recentPlayedIds.indexOf(track.id)
        val repeatPenalty = if (recentIdx in 0..19) 40 else if (recentIdx >= 20) 15 else 0
        return radioOrderBonus + artistScore + trackScore - cooldownPenalty - repeatPenalty
    }

    /**
     * Merges a synced remote TasteProfile with local taste without wiping recent local plays.
     */
    fun mergeRemote(context: Context, remote: TasteProfile) {
        val local = load(context)
        val mergedDay = mergeScoreMaps(local.dayArtistScores, remote.dayArtistScores)
        val mergedNight = mergeScoreMaps(local.nightArtistScores, remote.nightArtistScores)
        val mergedTracks = mergeScoreMaps(local.trackScores, remote.trackScores)
        val mergedRecent = (local.recentPlayedIds + remote.recentPlayedIds).distinct().take(MAX_RECENT)
        val mergedCooldown = (local.artistSkipCooldownMs.keys + remote.artistSkipCooldownMs.keys).associateWith { k ->
            maxOf(local.artistSkipCooldownMs[k] ?: 0L, remote.artistSkipCooldownMs[k] ?: 0L)
        }.filterValues { it > System.currentTimeMillis() }
        save(
            context,
            TasteProfile(
                dayArtistScores = mergedDay,
                nightArtistScores = mergedNight,
                trackScores = mergedTracks,
                recentPlayedIds = mergedRecent,
                artistSkipCooldownMs = mergedCooldown,
                artistSkipStreak = local.artistSkipStreak,
                updatedAtMs = maxOf(local.updatedAtMs, remote.updatedAtMs)
            )
        )
    }

    private fun mergeScoreMaps(a: Map<String, Int>, b: Map<String, Int>): Map<String, Int> {
        val keys = a.keys + b.keys
        return keys.associateWith { k ->
            val av = a[k] ?: 0
            val bv = b[k] ?: 0
            if (kotlin.math.abs(av) >= kotlin.math.abs(bv)) av else bv
        }
    }

    private fun updateScores(
        p: TasteProfile,
        trackId: String,
        artistKey: String,
        trackDelta: Int,
        artistDelta: Int,
        addRecent: Boolean,
        resetSkipStreak: Boolean
    ): TasteProfile {
        val trackScores = p.trackScores.toMutableMap()
        trackScores[trackId] = ((trackScores[trackId] ?: 0) + trackDelta).coerceIn(-30, 60)

        val night = isNightWindow()
        val dayArtists = p.dayArtistScores.toMutableMap()
        val nightArtists = p.nightArtistScores.toMutableMap()
        if (artistKey.isNotEmpty()) {
            val target = if (night) nightArtists else dayArtists
            target[artistKey] = ((target[artistKey] ?: 0) + artistDelta).coerceIn(-30, 60)
        }

        val recent = if (addRecent) {
            (listOf(trackId) + p.recentPlayedIds.filter { it != trackId }).take(MAX_RECENT)
        } else {
            p.recentPlayedIds
        }

        val streaks = p.artistSkipStreak.toMutableMap()
        if (resetSkipStreak && artistKey.isNotEmpty()) {
            streaks.remove(artistKey)
        }

        return p.copy(
            dayArtistScores = dayArtists,
            nightArtistScores = nightArtists,
            trackScores = trackScores,
            recentPlayedIds = recent,
            artistSkipStreak = streaks
        )
    }
}
