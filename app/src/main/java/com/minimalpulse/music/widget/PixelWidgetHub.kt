package com.minimalpulse.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.minimalpulse.music.MainActivity
import com.minimalpulse.music.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Shared hub updating all 3 Pixel Player M3 Expressive widgets simultaneously:
 * - 2x2: Frosted Split Poster (PixelMiniWidgetProvider)
 * - 4x1: Progress-Ring Art Orb Capsule (PixelCapsuleWidgetProvider)
 * - 4x2: Full-Bleed Glass Hero + Waveform (PixelHeroWidgetProvider)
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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var lastTitle: String = "Pixel Player"
    @Volatile private var lastArtist: String = "Tap to play"
    @Volatile private var lastArtworkUrl: String? = null
    @Volatile private var lastIsPlaying: Boolean = false
    @Volatile private var lastProgress: Int = 0
    @Volatile private var lastPositionMs: Long = 0L
    @Volatile private var lastDurationMs: Long = 0L
    @Volatile private var lastIsOffline: Boolean = false
    @Volatile private var cachedUrl: String? = null
    @Volatile private var cachedBundle: PixelWidgetArt.RenderedBundle? = null

    fun refreshFromCache(context: Context) {
        pushAll(context)
    }

    fun setPlayingState(context: Context, isPlaying: Boolean) {
        lastIsPlaying = isPlaying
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
        lastTitle = title
        lastArtist = artist
        lastArtworkUrl = artworkUrl
        lastIsPlaying = isPlaying
        lastProgress = progressPercent.coerceIn(0, 100)
        lastPositionMs = positionMs.coerceAtLeast(0L)
        lastDurationMs = durationMs.coerceAtLeast(0L)
        lastIsOffline = isOffline

        pushAll(context)

        if (!artworkUrl.isNullOrBlank() && artworkUrl != cachedUrl) {
            val appCtx = context.applicationContext
            scope.launch {
                val raw = PixelWidgetArt.decodeRawBitmap(appCtx, artworkUrl) ?: return@launch
                val bundle = PixelWidgetArt.buildBundle(raw)
                raw.recycle()
                cachedUrl = artworkUrl
                cachedBundle = bundle
                pushAll(appCtx)
            }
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
    }

    private fun formatTime(ms: Long): String {
        val total = (ms / 1000L).coerceAtLeast(0L)
        return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
    }

    private fun pushAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val bundle = if (lastArtworkUrl != null && lastArtworkUrl == cachedUrl) cachedBundle else null
        val accent = bundle?.seedAccent ?: Color.parseColor("#FFFFB59A")
        val dark = bundle?.seedDark ?: Color.parseColor("#FF1A1211")
        val badgeText = if (lastIsOffline) "OFFLINE" else "STREAM"
        val curStr = formatTime(lastPositionMs)
        val durStr = formatTime(lastDurationMs)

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
        val piShuffle = bc(context, ACTION_SHUFFLE, 204)
        val piSave = bc(context, ACTION_SAVE, 205)

        // 1. 2x2 Frosted Split Poster
        val ids2 = manager.getAppWidgetIds(ComponentName(context, PixelMiniWidgetProvider::class.java))
        if (ids2.isNotEmpty()) {
            val bg = bundle?.blurred2x2 ?: PixelWidgetArt.defaultBackdrop(360, 360, 62f, dark)
            for (id in ids2) {
                val v = RemoteViews(context.packageName, R.layout.widget_poster_2x2).apply {
                    setImageViewBitmap(R.id.w2_backdrop, bg)
                    if (bundle != null) {
                        setImageViewBitmap(R.id.w2_mini_orb, bundle.miniOrb)
                    } else {
                        setImageViewResource(R.id.w2_mini_orb, R.drawable.widget_ic_music)
                    }
                    setTextViewText(R.id.w2_badge, badgeText)
                    setTextViewText(R.id.w2_title, lastTitle)
                    setTextViewText(R.id.w2_artist, lastArtist)
                    setTextViewText(R.id.w2_time, "$curStr/$durStr")
                    setProgressBar(R.id.w2_progress, 100, lastProgress, false)
                    setImageViewResource(
                        R.id.w2_play_pause,
                        if (lastIsPlaying) R.drawable.widget_ic_pause else R.drawable.widget_ic_play
                    )
                    setImageViewResource(
                        R.id.w2_save,
                        if (lastIsOffline) R.drawable.widget_ic_check else R.drawable.widget_ic_download
                    )
                    setOnClickPendingIntent(R.id.w2_root, openApp)
                    setOnClickPendingIntent(R.id.w2_prev, piPrev)
                    setViewVisibility(R.id.w2_eq, if (lastIsPlaying) View.VISIBLE else View.GONE)
                    applyPlayButtonStyle(this, R.id.w2_play_pause, lastIsPlaying, accent)
                    setOnClickPendingIntent(R.id.w2_play_pause, piPlay)
                    setOnClickPendingIntent(R.id.w2_next, piNext)
                    setOnClickPendingIntent(R.id.w2_save, piSave)
                }
                manager.updateAppWidget(id, v)
            }
        }

        // 2. 4x1 Progress-Ring Art Orb Capsule
        val ids41 = manager.getAppWidgetIds(ComponentName(context, PixelCapsuleWidgetProvider::class.java))
        if (ids41.isNotEmpty()) {
            val bg = bundle?.capsule4x1Bg ?: PixelWidgetArt.defaultBackdrop(640, 150, 75f, dark)
            val orb = PixelWidgetArt.drawProgressOrb(bundle?.rawCircleArt, lastProgress, accent)
            for (id in ids41) {
                val v = RemoteViews(context.packageName, R.layout.widget_capsule_4x1).apply {
                    setImageViewBitmap(R.id.w41_backdrop, bg)
                    setImageViewBitmap(R.id.w41_orb, orb)
                    setTextViewText(R.id.w41_title, lastTitle)
                    setTextViewText(R.id.w41_artist, lastArtist)
                    setTextViewText(R.id.w41_time, "$curStr / $durStr")
                    setTextColor(R.id.w41_time, accent)
                    setImageViewResource(
                        R.id.w41_play_pause,
                        if (lastIsPlaying) R.drawable.widget_ic_pause else R.drawable.widget_ic_play
                    )
                    setOnClickPendingIntent(R.id.w41_root, openApp)
                    setOnClickPendingIntent(R.id.w41_prev, piPrev)
                    applyPlayButtonStyle(this, R.id.w41_play_pause, lastIsPlaying, accent)
                    setOnClickPendingIntent(R.id.w41_play_pause, piPlay)
                    setOnClickPendingIntent(R.id.w41_next, piNext)
                }
                manager.updateAppWidget(id, v)
            }
        }

        // 3. 4x2 Full-Bleed Glass Hero + Waveform
        val ids42 = manager.getAppWidgetIds(ComponentName(context, PixelHeroWidgetProvider::class.java))
        if (ids42.isNotEmpty()) {
            val bg = bundle?.blurred4x2 ?: PixelWidgetArt.defaultBackdrop(640, 320, 56f, dark)
            val wave = PixelWidgetArt.drawWaveform(lastProgress, accent)
            for (id in ids42) {
                val v = RemoteViews(context.packageName, R.layout.widget_hero_4x2).apply {
                    setImageViewBitmap(R.id.w42_backdrop, bg)
                    if (bundle != null) {
                        setImageViewBitmap(R.id.w42_art, bundle.roundedTile)
                    } else {
                        setImageViewResource(R.id.w42_art, R.drawable.widget_ic_music)
                    }
                    setImageViewBitmap(R.id.w42_waveform, wave)
                    setTextViewText(R.id.w42_badge, if (lastIsOffline) "OFFLINE · READY" else "YT MUSIC · STREAM")
                    setTextViewText(R.id.w42_title, lastTitle)
                    setTextViewText(R.id.w42_artist, lastArtist)
                    setTextViewText(R.id.w42_cur_time, curStr)
                    setTextViewText(R.id.w42_dur_time, durStr)
                    setImageViewResource(
                        R.id.w42_play_pause,
                        if (lastIsPlaying) R.drawable.widget_ic_pause else R.drawable.widget_ic_play
                    )
                    setOnClickPendingIntent(R.id.w42_root, openApp)
                    setOnClickPendingIntent(R.id.w42_prev, piPrev)
                    setOnClickPendingIntent(R.id.w42_shuffle, piShuffle)
                    setViewVisibility(R.id.w42_eq, if (lastIsPlaying) View.VISIBLE else View.GONE)
                    applyPlayButtonStyle(this, R.id.w42_play_pause, lastIsPlaying, accent)
                    setOnClickPendingIntent(R.id.w42_play_pause, piPlay)
                    setOnClickPendingIntent(R.id.w42_queue, openApp)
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
