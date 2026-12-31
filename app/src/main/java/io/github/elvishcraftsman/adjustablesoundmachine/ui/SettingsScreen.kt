package io.github.elvishcraftsman.adjustablesoundmachine.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import io.github.elvishcraftsman.adjustablesoundmachine.AppState
import io.github.elvishcraftsman.adjustablesoundmachine.SoundStore

@Composable
fun SettingsScreen(state: AppState, store: SoundStore, host: HostActions, onBack: () -> Unit) {
    val links = LocalUriHandler.current
    Column(Modifier.fillMaxSize()) {
        ScreenBar("Settings", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            ChoiceSlider(
                "Fade in and out", AppState.FADE_SECONDS, state.fadeSeconds, ::secondsText, store::setFadeSeconds,
            )
            SwitchRow("Play when the app opens", state.playOnOpen, store::setPlayOnOpen)
            SwitchRow(
                "Keep playing over other apps",
                state.playOverOthers,
                store::setPlayOverOthers,
                detail = "Sound continues during videos, music, and calls",
            )
            SectionLabel("Shortcuts")
            LinkRow("Add home screen widget", "Play, pause, and skip", host::addWidget)
            LinkRow("Add quick settings tile", "Play and pause from any screen", host::addTile)
            SectionLabel("About")
            LinkRow(
                "Built on ChromaDoze",
                "Its sound engine is by Paul Marks, © 2010-2025. Open the original project.",
            ) { links.openUri("https://github.com/pmarks-net/chromadoze") }
            LinkRow(
                "Free software",
                "Licensed under the GNU GPL version 3, with no warranty. Read the license.",
            ) { links.openUri("https://www.gnu.org/licenses/gpl-3.0.html") }
        }
    }
}

@Composable
private fun LinkRow(title: String, detail: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(detail, color = Dusk, style = MaterialTheme.typography.bodyMedium)
    }
}
