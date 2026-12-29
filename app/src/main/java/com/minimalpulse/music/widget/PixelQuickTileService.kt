package com.minimalpulse.music.widget

import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.minimalpulse.music.MainActivity

/**
 * Android Quick Settings tile for instant 1-tap play/pause resume from the notification shade.
 */
class PixelQuickTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.let { tile ->
            tile.label = "Pixel Player"
            tile.state = Tile.STATE_ACTIVE
            tile.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        runCatching {
            val toggleIntent = Intent(PixelMiniWidgetProvider.SERVICE_PLAY_PAUSE).apply {
                setPackage(packageName)
            }
            sendBroadcast(toggleIntent)
        }.onFailure {
            val launch = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(launch)
        }
    }
}
