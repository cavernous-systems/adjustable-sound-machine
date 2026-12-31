package io.github.elvishcraftsman.adjustablesoundmachine

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick settings tile: tap to play or pause, press and hold to open the app. */
class PlayTileService : TileService() {
    override fun onStartListening() {
        val state = store.state.value
        val tile = qsTile ?: return
        tile.state = if (state.playing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            tile.label = getString(R.string.app_name)
            tile.subtitle = state.current.name
        } else {
            tile.label = state.current.name
        }
        tile.updateTile()
    }

    override fun onClick() {
        val action =
            if (store.state.value.playing) PlaybackService.ACTION_PAUSE else PlaybackService.ACTION_PLAY
        if (!PlaybackService.send(this, action)) openAppInstead()
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openAppInstead() {
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PlaybackService.openApp(this))
        } else {
            startActivityAndCollapse(
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    companion object {
        fun component(context: Context) = ComponentName(context, PlayTileService::class.java)

        fun refresh(context: Context) = requestListeningState(context, component(context))
    }
}
