package io.github.elvishcraftsman.adjustablesoundmachine.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.elvishcraftsman.adjustablesoundmachine.AppState
import io.github.elvishcraftsman.adjustablesoundmachine.Cycle
import io.github.elvishcraftsman.adjustablesoundmachine.R
import io.github.elvishcraftsman.adjustablesoundmachine.Sound
import io.github.elvishcraftsman.adjustablesoundmachine.SoundStore

@Composable
fun CycleScreen(state: AppState, store: SoundStore, host: HostActions, onBack: () -> Unit) {
    val cycle = state.cycle
    val chosen = cycle.soundIds.mapNotNull { id -> state.sounds.find { it.id == id } }
    val others = state.sounds.filter { it.id !in cycle.soundIds }
    val favorites = state.sounds.map(Sound::id).filter(state.favorites::contains)

    Column(Modifier.fillMaxSize()) {
        ScreenBar("Cycle", onBack)
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(
                bottom = 16.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            ),
        ) {
            item(key = "options") {
                Column {
                    SwitchRow(
                        "Cycle through these sounds",
                        cycle.on,
                        { on ->
                            store.setCycle(cycle.copy(on = on))
                            if (on && !state.playing) host.play()
                        },
                        detail = if (cycle.canRun) null else "Add at least two sounds first",
                        enabled = cycle.canRun,
                    )
                    state.currentStep?.let {
                        CycleProgress(state, it, Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp))
                    }
                    ChoiceSlider("Stay on each sound", Cycle.REST_MINUTES, cycle.restMinutes, ::minutesText) {
                        store.setCycle(cycle.copy(restMinutes = it))
                    }
                    ChoiceSlider("Blend into the next over", Cycle.BLEND_SECONDS, cycle.blendSeconds, ::secondsText) {
                        store.setCycle(cycle.copy(blendSeconds = it))
                    }
                    SwitchRow("Random order", cycle.shuffle, { store.setCycle(cycle.copy(shuffle = it)) })
                }
            }
            item(key = "chosen-title") {
                Row(verticalAlignment = Alignment.Bottom) {
                    SectionLabel("In the cycle", Modifier.weight(1f))
                    if (favorites.size >= 2 && favorites != cycle.soundIds) {
                        TextButton(onClick = { store.setCycle(cycle.copy(soundIds = favorites)) }) {
                            Text("Use favorites")
                        }
                    }
                }
            }
            itemsIndexed(chosen, key = { _, sound -> sound.id }) { index, sound ->
                CycleRow(sound) {
                    IconAction(
                        R.drawable.ic_back,
                        "Move ${sound.name} up",
                        { store.setCycle(cycle.copy(soundIds = cycle.soundIds.swapUp(index))) },
                        Modifier.rotate(90f),
                        tint = Dusk,
                        enabled = index > 0,
                    )
                    TextButton(onClick = { store.setCycle(cycle.copy(soundIds = cycle.soundIds - sound.id)) }) {
                        Text("Remove")
                    }
                }
            }
            if (others.isNotEmpty()) {
                item(key = "others-title") { SectionLabel("Not in the cycle") }
                items(others, key = { it.id }) { sound ->
                    CycleRow(sound) {
                        TextButton(onClick = { store.setCycle(cycle.copy(soundIds = cycle.soundIds + sound.id)) }) {
                            Text("Add")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CycleRow(sound: Sound, actions: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SoundShape(sound.bars, Modifier.size(width = 44.dp, height = 30.dp))
        Text(
            sound.name,
            Modifier.weight(1f).padding(horizontal = 16.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge,
        )
        actions()
    }
}

private fun List<String>.swapUp(index: Int) =
    toMutableList().apply { add(index - 1, removeAt(index)) }

fun secondsText(seconds: Int): String = when {
    seconds == 1 -> "1 second"
    seconds < 60 -> "$seconds seconds"
    else -> minutesText(seconds / 60)
}
