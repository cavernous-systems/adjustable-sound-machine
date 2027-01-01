package io.github.elvishcraftsman.adjustablesoundmachine

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Quick settings tile: tap to play or pause, press and hold to open the app. */
class PlayTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watching: Job? = null

    /** Android calls this whenever the tile comes into view. */
    override fun onStartListening() {
        watching?.cancel()
        watching = scope.launch {
            store.state.map { it.playing to it.current.name }.distinctUntilChanged()
                .collect { (playing, name) -> show(playing, name) }
        }
    }

    override fun onStopListening() {
        watching?.cancel()
        watching = null
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun show(playing: Boolean, name: String) {
        val tile = qsTile ?: return
        tile.state = if (playing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            tile.label = getString(R.string.app_name)
            tile.subtitle = name
        } else {
            tile.label = name
        }
        tile.updateTile()
    }

    override fun onClick() {
        val state = store.state.value
        val action = if (state.playing) PlaybackService.ACTION_PAUSE else PlaybackService.ACTION_PLAY
        if (PlaybackService.send(this, action)) {
            // Respond to the tap right away, in case the shade closes before the service answers.
            show(!state.playing, state.current.name)
        } else {
            openAppInstead()
        }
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
    }
}
