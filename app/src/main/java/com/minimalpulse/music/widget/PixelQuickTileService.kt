package com.minimalpulse.music.widget

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.minimalpulse.music.MainActivity
import com.minimalpulse.music.playback.PlaybackService

/**
 * Android Quick Settings tile for instant 1-tap play/pause resume from the notification shade.
 * Safe on Android 12-15 when the service is stopped.
 */
class PixelQuickTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.let { tile ->
            tile.label = "Pixel Player"
            tile.state = if (PlaybackService.isRunning) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (PlaybackService.isRunning) {
            runCatching {
                val toggleIntent = Intent(PixelMiniWidgetProvider.SERVICE_PLAY_PAUSE).apply {
                    setPackage(packageName)
                }
                sendBroadcast(toggleIntent)
            }
            return
        }
        val launch = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startActivityAndCollapse(pi)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(launch)
            }
        }
    }
}
