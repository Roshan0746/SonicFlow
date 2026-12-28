package com.minimalpulse.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.widget.RemoteViews
import com.minimalpulse.music.MainActivity
import com.minimalpulse.music.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.net.URL

/**
 * Translucent frosted-glass 2x2 Expressive Vinyl Pill home screen widget.
 * V12 FIX: Dispatches DISTINCT SERVICE_* actions directly to PlaybackService
 * so onReceive() NEVER triggers an infinite broadcast loop / hang.
 * Also supports content:// and file:// local album-art URIs.
 */
class PixelMiniWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateAllWidgets(
            context = context,
            title = lastTitle,
            artist = lastArtist,
            artworkUrl = lastArtworkUrl,
            isPlaying = lastIsPlaying,
            progressPercent = lastProgress
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val serviceAction = when (intent.action) {
            ACTION_PLAY_PAUSE -> SERVICE_PLAY_PAUSE
            ACTION_NEXT -> SERVICE_NEXT
            ACTION_PREV -> SERVICE_PREV
            else -> return
        }
        // Distinct action string guarantees zero re-entry into PixelMiniWidgetProvider!
        context.sendBroadcast(Intent(serviceAction).setPackage(context.packageName))
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.minimalpulse.music.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.minimalpulse.music.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.minimalpulse.music.widget.ACTION_PREV"

        // Internal actions listened to ONLY by PlaybackService (never registered in manifest receiver)
        const val SERVICE_PLAY_PAUSE = "com.minimalpulse.music.service.WIDGET_PLAY_PAUSE"
        const val SERVICE_NEXT = "com.minimalpulse.music.service.WIDGET_NEXT"
        const val SERVICE_PREV = "com.minimalpulse.music.service.WIDGET_PREV"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile private var lastTitle: String = "Pixel Player"
        @Volatile private var lastArtist: String = "Tap to play"
        @Volatile private var lastArtworkUrl: String? = null
        @Volatile private var lastIsPlaying: Boolean = false
        @Volatile private var lastProgress: Int = 0
        @Volatile private var cachedArtUrl: String? = null
        @Volatile private var cachedArtBitmap: Bitmap? = null

        fun updateAllWidgets(
            context: Context,
            title: String,
            artist: String,
            artworkUrl: String?,
            isPlaying: Boolean,
            progressPercent: Int
        ) {
            lastTitle = title
            lastArtist = artist
            lastArtworkUrl = artworkUrl
            lastIsPlaying = isPlaying
            lastProgress = progressPercent.coerceIn(0, 100)

            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, PixelMiniWidgetProvider::class.java)
            val widgetIds = manager.getAppWidgetIds(component)
            if (widgetIds.isEmpty()) return

            val currentBitmap = if (artworkUrl != null && artworkUrl == cachedArtUrl) cachedArtBitmap else null
            pushRemoteViews(context, manager, widgetIds, title, artist, isPlaying, lastProgress, currentBitmap)

            if (!artworkUrl.isNullOrBlank() && artworkUrl != cachedArtUrl) {
                val appCtx = context.applicationContext
                scope.launch {
                    val fetched = fetchRoundedBitmap(appCtx, artworkUrl, 160, 28f)
                    if (fetched != null) {
                        cachedArtUrl = artworkUrl
                        cachedArtBitmap = fetched
                        val idsNow = manager.getAppWidgetIds(component)
                        if (idsNow.isNotEmpty()) {
                            pushRemoteViews(appCtx, manager, idsNow, lastTitle, lastArtist, lastIsPlaying, lastProgress, fetched)
                        }
                    }
                }
            }
        }

        private fun pushRemoteViews(
            context: Context,
            manager: AppWidgetManager,
            widgetIds: IntArray,
            title: String,
            artist: String,
            isPlaying: Boolean,
            progressPercent: Int,
            artBitmap: Bitmap?
        ) {
            val openAppIntent = PendingIntent.getActivity(
                context,
                100,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val playPauseIntent = widgetBroadcast(context, ACTION_PLAY_PAUSE, 101)
            val nextIntent = widgetBroadcast(context, ACTION_NEXT, 102)
            val prevIntent = widgetBroadcast(context, ACTION_PREV, 103)

            for (id in widgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_expressive_vinyl).apply {
                    setTextViewText(R.id.widget_title, title)
                    setTextViewText(R.id.widget_badge, if (isPlaying) "PLAYING" else "PAUSED")
                    setTextViewText(R.id.widget_artist, artist)
                    setProgressBar(R.id.widget_progress, 100, progressPercent, false)
                    setImageViewResource(
                        R.id.widget_play_pause,
                        if (isPlaying) R.drawable.widget_ic_pause else R.drawable.widget_ic_play
                    )
                    if (artBitmap != null) {
                        setImageViewBitmap(R.id.widget_art, artBitmap)
                    } else {
                        setImageViewResource(R.id.widget_art, R.drawable.widget_ic_music)
                    }
                    setOnClickPendingIntent(R.id.widget_root, openAppIntent)
                    setOnClickPendingIntent(R.id.widget_art, openAppIntent)
                    setOnClickPendingIntent(R.id.widget_play_pause, playPauseIntent)
                    setOnClickPendingIntent(R.id.widget_next, nextIntent)
                    setOnClickPendingIntent(R.id.widget_prev, prevIntent)
                }
                manager.updateAppWidget(id, views)
            }
        }

        private fun widgetBroadcast(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, PixelMiniWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        private fun fetchRoundedBitmap(
            context: Context,
            urlStr: String,
            sizePx: Int,
            radiusPx: Float
        ): Bitmap? {
            return runCatching {
                val stream = if (urlStr.startsWith("content://") || urlStr.startsWith("file://")) {
                    context.contentResolver.openInputStream(Uri.parse(urlStr))
                } else {
                    URL(urlStr).openStream()
                } ?: return null

                val raw = stream.use { BitmapFactory.decodeStream(it) } ?: return null
                val scaled = Bitmap.createScaledBitmap(raw, sizePx, sizePx, true)
                val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                val rect = Rect(0, 0, sizePx, sizePx)
                val rectF = RectF(rect)
                canvas.drawRoundRect(rectF, radiusPx, radiusPx, paint)
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
                canvas.drawBitmap(scaled, rect, rect, paint)
                if (scaled != raw) scaled.recycle()
                raw.recycle()
                out
            }.getOrNull()
        }
    }
}
