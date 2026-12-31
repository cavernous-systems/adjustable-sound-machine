package io.github.elvishcraftsman.adjustablesoundmachine

import android.Manifest
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import io.github.elvishcraftsman.adjustablesoundmachine.ui.AppScreens
import io.github.elvishcraftsman.adjustablesoundmachine.ui.HostActions

class MainActivity : ComponentActivity(), HostActions {
    private val askForNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            // Repost the notification, which was hidden until now.
            if (granted && store.state.value.playing) {
                PlaybackService.send(this, PlaybackService.ACTION_PLAY)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContent { AppScreens(store, this) }

        val state = store.state.value
        if (savedInstanceState == null && state.playOnOpen && !state.playing) play()
    }

    override fun onStop() {
        super.onStop()
        store.save()
    }

    override fun play() {
        PlaybackService.send(this, PlaybackService.ACTION_PLAY)
        // The notification holds the media controls, so ask once there is something to control.
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askForNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun pause() {
        PlaybackService.send(this, PlaybackService.ACTION_PAUSE)
    }

    override fun addTile() {
        if (Build.VERSION.SDK_INT >= 33) {
            getSystemService(StatusBarManager::class.java).requestAddTileService(
                PlayTileService.component(this),
                getString(R.string.app_name),
                Icon.createWithResource(this, R.drawable.ic_wave),
                mainExecutor,
            ) { result ->
                if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                    toast("The tile is already in your quick settings")
                }
            }
        } else {
            toast("Open quick settings, tap edit, and drag Sound Machine into place")
        }
    }

    override fun addWidget() {
        val manager = AppWidgetManager.getInstance(this)
        if (manager != null && manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(PlayerWidget.component(this), null, null)
        } else {
            toast("Press and hold your home screen, then choose Widgets")
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
