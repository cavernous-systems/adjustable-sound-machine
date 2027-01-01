package io.github.elvishcraftsman.adjustablesoundmachine.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.elvishcraftsman.adjustablesoundmachine.AppState
import io.github.elvishcraftsman.adjustablesoundmachine.PauseReason
import io.github.elvishcraftsman.adjustablesoundmachine.R
import io.github.elvishcraftsman.adjustablesoundmachine.Sound
import io.github.elvishcraftsman.adjustablesoundmachine.SoundStore
import java.util.Date

@Composable
fun HomeScreen(
    state: AppState,
    store: SoundStore,
    host: HostActions,
    openCycle: () -> Unit,
    openSettings: () -> Unit,
) {
    var renaming by remember { mutableStateOf<Sound?>(null) }
    var deleting by remember { mutableStateOf<Sound?>(null) }

    val row: @Composable (Sound) -> Unit = { sound ->
        SoundRow(
            sound = sound,
            selected = sound.id == state.selectedId,
            favorite = sound.id in state.favorites,
            userIndex = state.userSounds.indexOfFirst { it.id == sound.id },
            userCount = state.userSounds.size,
            store = store,
            onPlay = {
                store.select(sound.id)
                if (!state.playing) host.play()
            },
            onRename = { renaming = sound },
            onDelete = { deleting = sound },
        )
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 64.dp).padding(start = 20.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Sound Machine",
                Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.headlineSmall,
            )
            IconAction(R.drawable.ic_add, "New sound", store::editNew)
            IconAction(R.drawable.ic_tune, "Settings", openSettings)
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            item(key = "cycle") { CycleCard(state, openCycle) }
            section("Favorites", state.sounds.filter { it.id in state.favorites }, row)
            section("Your sounds", state.userSounds.filter { it.id !in state.favorites }, row)
            section("Presets", state.sounds.filter { it.builtIn && it.id !in state.favorites }, row)
        }
        PlayerPanel(state, store, host)
    }

    renaming?.let { sound ->
        NameDialog("Rename sound", sound.name, onDismiss = { renaming = null }) {
            store.rename(sound.id, it)
            renaming = null
        }
    }
    deleting?.let { sound ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${sound.name}?") },
            text = { Text("This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { store.delete(sound.id); deleting = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

private fun LazyListScope.section(title: String, sounds: List<Sound>, row: @Composable (Sound) -> Unit) {
    if (sounds.isEmpty()) return
    item(key = "title-$title") { SectionLabel(title) }
    items(sounds, key = { it.id }) { row(it) }
}

@Composable
private fun CycleCard(state: AppState, open: () -> Unit) {
    val cycle = state.cycle
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Panel)
            .clickable(onClick = open)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        val step = state.currentStep
        if (step != null) {
            CycleProgress(state, step)
            return@Column
        }
        Text(
            if (state.cycling) "Cycle is on" else "Cycle through sounds",
            color = if (state.cycling) Lamp else Moonlight,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            if (state.cycling) "${cycle.soundIds.size} sounds, ${minutesText(cycle.restMinutes)} each"
            else "Blend slowly from one sound to the next",
            color = Dusk,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun SoundRow(
    sound: Sound,
    selected: Boolean,
    favorite: Boolean,
    userIndex: Int,
    userCount: Int,
    store: SoundStore,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Raised else Night)
            .selectable(selected = selected, onClick = onPlay)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SoundShape(sound.bars, Modifier.size(width = 52.dp, height = 36.dp))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(
                sound.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (sound.description.isNotEmpty()) {
                Text(sound.description, color = Dusk, style = MaterialTheme.typography.bodyMedium)
            }
        }
        IconAction(
            if (favorite) R.drawable.ic_star else R.drawable.ic_star_outline,
            if (favorite) "Remove ${sound.name} from favorites" else "Add ${sound.name} to favorites",
            { store.toggleFavorite(sound.id) },
            tint = if (favorite) Lamp else Dusk,
        )
        Box {
            IconAction(R.drawable.ic_more, "More for ${sound.name}", { menuOpen = true }, tint = Dusk)
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                @Composable
                fun choice(label: String, action: () -> Unit) = DropdownMenuItem(
                    text = { Text(label) },
                    onClick = { menuOpen = false; action() },
                )
                choice("Edit sound") { store.edit(sound.id) }
                if (!sound.builtIn) {
                    choice("Rename", onRename)
                    if (userIndex > 0) choice("Move up") { store.move(sound.id, -1) }
                    if (userIndex < userCount - 1) choice("Move down") { store.move(sound.id, 1) }
                    choice("Delete", onDelete)
                }
            }
        }
    }
}

/** Sits at the bottom, where a thumb reaches it in the dark. */
@Composable
private fun PlayerPanel(state: AppState, store: SoundStore, host: HostActions) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(Panel)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    state.current.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(statusText(state), color = Dusk, style = MaterialTheme.typography.bodyMedium)
            }
            IconAction(R.drawable.ic_previous, "Previous sound", { store.skip(-1) })
            PlayButton(state.playing, host, Modifier.padding(horizontal = 4.dp).size(68.dp))
            IconAction(R.drawable.ic_next, "Next sound", { store.skip(1) })
        }
        Row(
            Modifier.padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Volume", color = Dusk, style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = state.volume,
                onValueChange = store::setVolume,
                modifier = Modifier.weight(1f).semantics { contentDescription = "Volume" },
                onValueChangeFinished = store::save,
            )
        }
    }
}

@Composable
fun PlayButton(playing: Boolean, host: HostActions, modifier: Modifier = Modifier) {
    FilledIconButton(onClick = { if (playing) host.pause() else host.play() }, modifier = modifier) {
        Icon(
            painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
            if (playing) "Pause" else "Play",
            Modifier.fillMaxSize(.5f),
        )
    }
}

@Composable
private fun statusText(state: AppState): String {
    val context = LocalContext.current
    val pause = state.lastPause
    return when {
        state.playing && state.cycling -> "Playing, cycling"
        state.playing -> "Playing"
        pause != null -> {
            val time = DateFormat.getTimeFormat(context).format(Date(pause.second))
            when (pause.first) {
                PauseReason.OTHER_APP -> "Paused by another app at $time"
                PauseReason.MEDIA_BUTTON -> "Paused by a media control at $time"
            }
        }
        else -> "Paused"
    }
}

fun minutesText(minutes: Int): String = when {
    minutes == 1 -> "1 minute"
    minutes < 60 -> "$minutes minutes"
    minutes == 60 -> "1 hour"
    minutes % 60 == 0 -> "${minutes / 60} hours"
    else -> "${minutes / 60} h ${minutes % 60} min"
}
