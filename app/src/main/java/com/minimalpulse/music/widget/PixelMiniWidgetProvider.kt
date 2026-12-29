package com.minimalpulse.music.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import com.minimalpulse.music.MainActivity
import com.minimalpulse.music.playback.PlaybackService

/**
 * 2x2 Full-Art Square widget + central broadcast dispatcher
 * for all Pixel Player minimal M3 Expressive widgets.
 */
class PixelMiniWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        PixelWidgetHub.refreshFromCache(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        PixelWidgetHub.refreshFromCache(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_CONFIGURATION_CHANGED) {
            PixelWidgetHub.refreshFromCache(context)
            return
        }
        val serviceAction = when (intent.action) {
            ACTION_PLAY_PAUSE -> SERVICE_PLAY_PAUSE
            ACTION_NEXT -> SERVICE_NEXT
            ACTION_PREV -> SERVICE_PREV
            PixelWidgetHub.ACTION_SHUFFLE -> PixelWidgetHub.SERVICE_SHUFFLE
            PixelWidgetHub.ACTION_SAVE -> PixelWidgetHub.SERVICE_SAVE
            else -> return
        }
        if (PlaybackService.isRunning) {
            context.sendBroadcast(Intent(serviceAction).setPackage(context.packageName))
        } else {
            // Cold-start safe: bring up MainActivity instead of silently dropping broadcast
            val launch = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            runCatching { context.startActivity(launch) }
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = PixelWidgetHub.ACTION_PLAY_PAUSE
        const val ACTION_NEXT = PixelWidgetHub.ACTION_NEXT
        const val ACTION_PREV = PixelWidgetHub.ACTION_PREV

        const val SERVICE_PLAY_PAUSE = PixelWidgetHub.SERVICE_PLAY_PAUSE
        const val SERVICE_NEXT = PixelWidgetHub.SERVICE_NEXT
        const val SERVICE_PREV = PixelWidgetHub.SERVICE_PREV

        fun updateAllWidgets(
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
            PixelWidgetHub.updateAll(
                context = context,
                title = title,
                artist = artist,
                artworkUrl = artworkUrl,
                isPlaying = isPlaying,
                progressPercent = progressPercent,
                positionMs = positionMs,
                durationMs = durationMs,
                isOffline = isOffline
            )
        }
    }
}
