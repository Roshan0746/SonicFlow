package com.minimalpulse.music.core.prefs

import android.content.Context

/**
 * Persists per-track synced lyrics timing offsets (-5000ms to +5000ms) in SharedPreferences.
 * Zero Room migrations, uses apply() only.
 */
object LyricsOffsetStore {
    private const val PREFS_NAME = "pixel_lyrics_offsets"
    private const val MIN_MS = -5000L
    private const val MAX_MS = 5000L

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getOffsetMs(context: Context, trackId: String): Long {
        if (trackId.isBlank()) return 0L
        return prefs(context).getLong(trackId, 0L).coerceIn(MIN_MS, MAX_MS)
    }

    fun setOffsetMs(context: Context, trackId: String, offsetMs: Long): Long {
        val clamped = offsetMs.coerceIn(MIN_MS, MAX_MS)
        if (trackId.isNotBlank()) {
            val edit = prefs(context).edit()
            if (clamped == 0L) edit.remove(trackId) else edit.putLong(trackId, clamped)
            edit.apply()
        }
        return clamped
    }

    fun nudgeOffsetMs(context: Context, trackId: String, deltaMs: Long): Long {
        return setOffsetMs(context, trackId, getOffsetMs(context, trackId) + deltaMs)
    }
}
