package io.github.elvishcraftsman.adjustablesoundmachine.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.elvishcraftsman.adjustablesoundmachine.SoundStore

/** Things only the activity can do. */
interface HostActions {
    fun play()
    fun pause()
    fun addTile()
    fun addWidget()
}

private enum class Screen { HOME, CYCLE, SETTINGS }

@Composable
fun AppScreens(store: SoundStore, host: HostActions) {
    val state by store.state.collectAsState()
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    val home = { screen = Screen.HOME }

    AppTheme {
        CompositionLocalProvider(LocalContentColor provides Moonlight) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Night)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            ) {
                val draft = state.draft
                BackHandler(enabled = draft == null && screen != Screen.HOME, onBack = home)
                when {
                    // An unsaved edit is always on screen, even after Android restarts the app.
                    draft != null -> EditorScreen(state, draft, store, host)
                    screen == Screen.CYCLE -> CycleScreen(state, store, host, home)
                    screen == Screen.SETTINGS -> SettingsScreen(state, store, host, home)
                    else -> HomeScreen(
                        state, store, host,
                        openCycle = { screen = Screen.CYCLE },
                        openSettings = { screen = Screen.SETTINGS },
                    )
                }
            }
        }
    }
}
