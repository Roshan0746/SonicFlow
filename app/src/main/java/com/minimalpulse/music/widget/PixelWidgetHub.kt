package com.minimalpulse.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.widget.RemoteViews
import com.minimalpulse.music.MainActivity
import com.minimalpulse.music.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Shared hub updating all 3 minimal Material 3 Expressive widgets simultaneously
 * with SharedPreferences persistence and low-battery Binder IPC:
 * - 2x2: Full-Art Rounded Square (PixelMiniWidgetProvider)
 * - 4x1: Minimal Dynamic-Tinted Pill (PixelCapsuleWidgetProvider)
 * - 4x2: Minimal Dynamic-Tinted Card (PixelHeroWidgetProvider)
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
    private const val KEY_ACCENT = "seed_accent"
    private const val KEY_DARK = "seed_dark"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var hydrated: Boolean = false
    @Volatile private var lastTitle: String = "Pixel Player"
    @Volatile private var lastArtist: String = "Tap to play"
    @Volatile private var lastArtworkUrl: String? = null
    @Volatile private var lastIsPlaying: Boolean = false
    @Volatile private var lastProgress: Int = 0
    @Volatile private var lastAccent: Int = PixelWidgetArt.DEFAULT_ACCENT
    @Volatile private var lastDark: Int = PixelWidgetArt.DEFAULT_DARK
    @Volatile private var cachedUrl: String? = null
    @Volatile private var cachedBundle: PixelWidgetArt.MinimalBundle? = null
    @Volatile private var decodingUrl: String? = null

    private fun hydrateIfNeeded(context: Context) {
        if (hydrated) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        lastTitle = prefs.getString(KEY_TITLE, "Pixel Player") ?: "Pixel Player"
        lastArtist = prefs.getString(KEY_ARTIST, "Tap to play") ?: "Tap to play"
        lastArtworkUrl = prefs.getString(KEY_ART_URL, null)
        lastIsPlaying = prefs.getBoolean(KEY_PLAYING, false)
        lastProgress = prefs.getInt(KEY_PROGRESS, 0).coerceIn(0, 100)
        lastAccent = prefs.getInt(KEY_ACCENT, PixelWidgetArt.DEFAULT_ACCENT)
        lastDark = prefs.getInt(KEY_DARK, PixelWidgetArt.DEFAULT_DARK)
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
            .putInt(KEY_ACCENT, lastAccent)
            .putInt(KEY_DARK, lastDark)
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
        val newTitle = title.ifBlank { "Pixel Player" }
        val newArtist = artist.ifBlank { "Tap to play" }
        lastTitle = newTitle
        lastArtist = newArtist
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
                val bundle = PixelWidgetArt.buildMinimalBundle(raw)
                raw.recycle()
                if (lastArtworkUrl == artworkUrl) {
                    cachedUrl = artworkUrl
                    cachedBundle = bundle
                    lastAccent = bundle.seedAccent
                    lastDark = bundle.seedDark
                    persistState(appCtx)
                    pushAll(appCtx)
                }
            } finally {
                if (decodingUrl == artworkUrl) {
                    decodingUrl = null
                }
            }
        }
    }

    private fun applySurfaceTint(views: RemoteViews, viewId: Int, color: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setColorStateList(viewId, "setBackgroundTintList", ColorStateList.valueOf(color))
        }
    }

    private fun applyProgressTint(views: RemoteViews, viewId: Int, color: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setColorStateList(viewId, "setProgressTintList", ColorStateList.valueOf(color))
        }
    }

    private fun applyPlayButtonStyle(views: RemoteViews, viewId: Int, isPlaying: Boolean, accentColor: Int) {
        views.setInt(
            viewId,
            "setBackgroundResource",
            if (isPlaying) R.drawable.widget_play_squircle else R.drawable.widget_play_circle
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setColorStateList(viewId, "setBackgroundTintList", ColorStateList.valueOf(accentColor))
        }
        views.setImageViewResource(
            viewId,
            if (isPlaying) R.drawable.widget_ic_pause else R.drawable.widget_ic_play
        )
    }

    private fun pushAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val bundle = if (lastArtworkUrl != null && lastArtworkUrl == cachedUrl) cachedBundle else null
        val accent = bundle?.seedAccent ?: lastAccent
        val dark = bundle?.seedDark ?: lastDark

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

        // 1. 2x2 Full-Art Rounded Square
        val ids2 = manager.getAppWidgetIds(ComponentName(context, PixelMiniWidgetProvider::class.java))
        if (ids2.isNotEmpty()) {
            for (id in ids2) {
                val v = RemoteViews(context.packageName, R.layout.widget_poster_2x2).apply {
                    applySurfaceTint(this, R.id.w2_root, dark)
                    if (bundle != null) {
                        setImageViewBitmap(R.id.w2_full_art, bundle.fullArt2x2)
                    } else {
                        setImageViewResource(R.id.w2_full_art, R.drawable.widget_ic_music)
                    }
                    setTextViewText(R.id.w2_title, lastTitle)
                    setTextViewText(R.id.w2_artist, lastArtist)
                    setProgressBar(R.id.w2_progress, 100, lastProgress, false)
                    applyProgressTint(this, R.id.w2_progress, accent)
                    applyPlayButtonStyle(this, R.id.w2_play_pause, lastIsPlaying, accent)
                    setOnClickPendingIntent(R.id.w2_root, openApp)
                    setOnClickPendingIntent(R.id.w2_play_pause, piPlay)
                }
                manager.updateAppWidget(id, v)
            }
        }

        // 2. 4x1 Minimal Dynamic-Tinted Pill
        val ids41 = manager.getAppWidgetIds(ComponentName(context, PixelCapsuleWidgetProvider::class.java))
        if (ids41.isNotEmpty()) {
            for (id in ids41) {
                val v = RemoteViews(context.packageName, R.layout.widget_capsule_4x1).apply {
                    applySurfaceTint(this, R.id.w41_root, dark)
                    if (bundle != null) {
                        setImageViewBitmap(R.id.w41_art, bundle.circleArt)
                    } else {
                        setImageViewResource(R.id.w41_art, R.drawable.widget_ic_music)
                    }
                    setTextViewText(R.id.w41_title, lastTitle)
                    setTextViewText(R.id.w41_artist, lastArtist)
                    applyPlayButtonStyle(this, R.id.w41_play_pause, lastIsPlaying, accent)
                    setOnClickPendingIntent(R.id.w41_root, openApp)
                    setOnClickPendingIntent(R.id.w41_play_pause, piPlay)
                    setOnClickPendingIntent(R.id.w41_next, piNext)
                }
                manager.updateAppWidget(id, v)
            }
        }

        // 3. 4x2 Minimal Dynamic-Tinted Card
        val ids42 = manager.getAppWidgetIds(ComponentName(context, PixelHeroWidgetProvider::class.java))
        if (ids42.isNotEmpty()) {
            for (id in ids42) {
                val v = RemoteViews(context.packageName, R.layout.widget_hero_4x2).apply {
                    applySurfaceTint(this, R.id.w42_root, dark)
                    if (bundle != null) {
                        setImageViewBitmap(R.id.w42_art, bundle.tileArt)
                    } else {
                        setImageViewResource(R.id.w42_art, R.drawable.widget_ic_music)
                    }
                    setTextViewText(R.id.w42_title, lastTitle)
                    setTextViewText(R.id.w42_artist, lastArtist)
                    setProgressBar(R.id.w42_progress, 100, lastProgress, false)
                    applyProgressTint(this, R.id.w42_progress, accent)
                    applyPlayButtonStyle(this, R.id.w42_play_pause, lastIsPlaying, accent)
                    setOnClickPendingIntent(R.id.w42_root, openApp)
                    setOnClickPendingIntent(R.id.w42_prev, piPrev)
                    setOnClickPendingIntent(R.id.w42_play_pause, piPlay)
                    setOnClickPendingIntent(R.id.w42_next, piNext)
                }
                manager.updateAppWidget(id, v)
            }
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
