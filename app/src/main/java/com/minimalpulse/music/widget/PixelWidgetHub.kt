package com.minimalpulse.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.widget.RemoteViews
import com.minimalpulse.music.MainActivity
import com.minimalpulse.music.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Flagship single 2x2 iOS-Blur Banner Fade widget hub with
 * SharedPreferences persistence, Day/Night auto-adapt, and low-battery IPC.
 */
object PixelWidgetHub {
    const val ACTION_PLAY_PAUSE = "com.minimalpulse.music.widget.ACTION_PLAY_PAUSE"
    const val ACTION_NEXT = "com.minimalpulse.music.widget.ACTION_NEXT"
    const val ACTION_PREV = "com.minimalpulse.music.widget.ACTION_PREV"
    const val ACTION_SHUFFLE = "com.minimalpulse.music.widget.ACTION_SHUFFLE"
    const val ACTION_SAVE = "com.minimalpulse.music.widget.ACTION_SAVE"

    const val SERVICE_PLAY_PAUSE = "com.minimalpulse.music.service.WIDGET_PLAY_PAUSE"
    const val SERVICE_NEXT = "com.minimalpulse.music.service.WIDGET_NEXT"
    const val SERVICE_PREV = "com.minimalpulse.music.service.WIDGET_PREV"
    const val SERVICE_SHUFFLE = "com.minimalpulse.music.service.WIDGET_SHUFFLE"
    const val SERVICE_SAVE = "com.minimalpulse.music.service.WIDGET_SAVE"

    private const val PREFS_NAME = "pixel_widget_state"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_ART_URL = "artwork_url"
    private const val KEY_PLAYING = "is_playing"
    private const val KEY_PROGRESS = "progress"
    private const val KEY_ACCENT_DARK = "seed_accent_dark"
    private const val KEY_ACCENT_LIGHT = "seed_accent_light"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var hydrated: Boolean = false
    @Volatile private var lastTitle: String = "Pixel Player"
    @Volatile private var lastArtist: String = "Tap to play"
    @Volatile private var lastArtworkUrl: String? = null
    @Volatile private var lastIsPlaying: Boolean = false
    @Volatile private var lastProgress: Int = 0
    @Volatile private var lastAccentDark: Int = PixelWidgetArt.DEFAULT_ACCENT_DARK
    @Volatile private var lastAccentLight: Int = PixelWidgetArt.DEFAULT_ACCENT_LIGHT
    @Volatile private var cachedUrl: String? = null
    @Volatile private var cachedBundle: PixelWidgetArt.BannerBundle? = null
    @Volatile private var decodingUrl: String? = null
    @Volatile private var cachedDefaultDark: android.graphics.Bitmap? = null
    @Volatile private var cachedDefaultLight: android.graphics.Bitmap? = null

    private fun getDefaultCard(isNight: Boolean): android.graphics.Bitmap {
        return if (isNight) {
            cachedDefaultDark?.takeIf { !it.isRecycled }
                ?: PixelWidgetArt.defaultCard(isNight = true).also { cachedDefaultDark = it }
        } else {
            cachedDefaultLight?.takeIf { !it.isRecycled }
                ?: PixelWidgetArt.defaultCard(isNight = false).also { cachedDefaultLight = it }
        }
    }

    private fun isNightMode(context: Context): Boolean {
        val mode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mode == Configuration.UI_MODE_NIGHT_YES
    }

    private fun hydrateIfNeeded(context: Context) {
        if (hydrated) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        lastTitle = prefs.getString(KEY_TITLE, "Pixel Player") ?: "Pixel Player"
        lastArtist = prefs.getString(KEY_ARTIST, "Tap to play") ?: "Tap to play"
        lastArtworkUrl = prefs.getString(KEY_ART_URL, null)
        lastIsPlaying = prefs.getBoolean(KEY_PLAYING, false)
        lastProgress = prefs.getInt(KEY_PROGRESS, 0).coerceIn(0, 100)
        lastAccentDark = prefs.getInt(KEY_ACCENT_DARK, PixelWidgetArt.DEFAULT_ACCENT_DARK)
        lastAccentLight = prefs.getInt(KEY_ACCENT_LIGHT, PixelWidgetArt.DEFAULT_ACCENT_LIGHT)
        hydrated = true
    }

    private fun persistState(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_TITLE, lastTitle)
            .putString(KEY_ARTIST, lastArtist)
            .putString(KEY_ART_URL, lastArtworkUrl)
            .putBoolean(KEY_PLAYING, lastIsPlaying)
            .putInt(KEY_PROGRESS, lastProgress)
            .putInt(KEY_ACCENT_DARK, lastAccentDark)
            .putInt(KEY_ACCENT_LIGHT, lastAccentLight)
            .apply()
    }

    fun refreshFromCache(context: Context) {
        hydrateIfNeeded(context)
        pushAll(context)
        val url = lastArtworkUrl
        if (!url.isNullOrBlank() && url != cachedUrl && url != decodingUrl) {
            fetchArtworkAsync(context.applicationContext, url)
        }
    }

    fun setPlayingState(context: Context, isPlaying: Boolean) {
        hydrateIfNeeded(context)
        lastIsPlaying = isPlaying
        persistState(context)
        pushAll(context)
    }

    fun updateAll(
        context: Context,
        title: String,
        artist: String,
        artworkUrl: String?,
        isPlaying: Boolean,
        progressPercent: Int,
        positionMs: Long = 0L,
        durationMs: Long = 0L,
        isOffline: Boolean = false
    ) {
        hydrateIfNeeded(context)
        lastTitle = title.ifBlank { "Pixel Player" }
        lastArtist = artist.ifBlank { "Tap to play" }
        lastArtworkUrl = artworkUrl
        lastIsPlaying = isPlaying
        lastProgress = progressPercent.coerceIn(0, 100)
        persistState(context)

        pushAll(context)

        if (!artworkUrl.isNullOrBlank() && artworkUrl != cachedUrl && artworkUrl != decodingUrl) {
            fetchArtworkAsync(context.applicationContext, artworkUrl)
        }
    }

    private fun fetchArtworkAsync(appCtx: Context, artworkUrl: String) {
        decodingUrl = artworkUrl
        scope.launch {
            try {
                val raw = PixelWidgetArt.decodeRawBitmap(appCtx, artworkUrl) ?: return@launch
                val bundle = PixelWidgetArt.buildBannerBundle(raw)
                raw.recycle()
                if (lastArtworkUrl == artworkUrl) {
                    cachedUrl = artworkUrl
                    cachedBundle = bundle
                    lastAccentDark = bundle.accentDark
                    lastAccentLight = bundle.accentLight
                    persistState(appCtx)
                    pushAll(appCtx)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Never crash process on widget artwork decode failure
            } finally {
                if (decodingUrl == artworkUrl) {
                    decodingUrl = null
                }
            }
        }
    }

    private fun pushAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids2 = manager.getAppWidgetIds(ComponentName(context, PixelMiniWidgetProvider::class.java))
        if (ids2.isEmpty()) return

        val night = isNightMode(context)
        val bundle = if (lastArtworkUrl != null && lastArtworkUrl == cachedUrl) cachedBundle else null
        val cardBmp = if (night) {
            bundle?.cardDark ?: getDefaultCard(isNight = true)
        } else {
            bundle?.cardLight ?: getDefaultCard(isNight = false)
        }
        val accent = if (night) {
            bundle?.accentDark ?: lastAccentDark
        } else {
            bundle?.accentLight ?: lastAccentLight
        }
        val waveBmp = PixelWidgetArt.drawBannerWaveform(lastProgress, accent, night)

        val shortArtist = lastArtist.split("&", ",", "feat.").firstOrNull()?.trim().orEmpty()
        val displayTitle = if (shortArtist.isNotBlank() && lastTitle != "Pixel Player" && shortArtist != "Tap to play") {
            "$shortArtist - $lastTitle"
        } else {
            lastTitle
        }

        val openApp = PendingIntent.getActivity(
            context, 200,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val piPlay = bc(context, ACTION_PLAY_PAUSE, 201)
        val piNext = bc(context, ACTION_NEXT, 202)
        val piPrev = bc(context, ACTION_PREV, 203)

        for (id in ids2) {
            val v = RemoteViews(context.packageName, R.layout.widget_poster_2x2).apply {
                setImageViewBitmap(R.id.w2_ios_bg, cardBmp)
                setImageViewBitmap(R.id.w2_wave, waveBmp)
                setTextViewText(R.id.w2_title, displayTitle)
                setImageViewResource(
                    R.id.w2_play_pause,
                    if (lastIsPlaying) R.drawable.widget_ic_pause else R.drawable.widget_ic_play
                )
                setOnClickPendingIntent(R.id.w2_root, openApp)
                setOnClickPendingIntent(R.id.w2_prev, piPrev)
                setOnClickPendingIntent(R.id.w2_play_pause, piPlay)
                setOnClickPendingIntent(R.id.w2_next, piNext)
            }
            manager.updateAppWidget(id, v)
        }
    }

    private fun bc(context: Context, action: String, reqCode: Int): PendingIntent {
        return PendingIntent.getBroadcast(
            context, reqCode,
            Intent(context, PixelMiniWidgetProvider::class.java).apply { this.action = action },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}
