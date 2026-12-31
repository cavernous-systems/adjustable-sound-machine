package io.github.elvishcraftsman.adjustablesoundmachine.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.elvishcraftsman.adjustablesoundmachine.AppState
import io.github.elvishcraftsman.adjustablesoundmachine.Presets
import io.github.elvishcraftsman.adjustablesoundmachine.R
import io.github.elvishcraftsman.adjustablesoundmachine.Sound
import io.github.elvishcraftsman.adjustablesoundmachine.SoundStore
import io.github.elvishcraftsman.adjustablesoundmachine.SwellPeriods
import io.github.elvishcraftsman.adjustablesoundmachine.dragNode
import kotlin.math.roundToInt

private enum class Grip(val label: String, val reach: Float) {
    ONE("One node", 0f), NEARBY("Nearby", 1.5f), WIDE("Wide", 4f)
}

@Composable
fun EditorScreen(state: AppState, draft: Sound, store: SoundStore, host: HostActions) {
    val original = state.sounds.find { it.id == draft.id }
    val changed = !draft.sameAudio(original ?: Sound(SoundStore.NEW_ID, "", Presets.flat))

    var grip by rememberSaveable { mutableStateOf(Grip.NEARBY) }
    var locked by rememberSaveable { mutableStateOf(false) }
    var swellOpen by rememberSaveable { mutableStateOf(false) }
    var saveMenu by remember { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var held by remember { mutableStateOf<Int?>(null) }

    val leave = { if (changed) leaving = true else store.discardDraft() }
    val save = { if (original != null && !original.builtIn) store.saveDraftOver() else naming = true }
    BackHandler(onBack = leave)

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        ScreenBar(draft.name, leave) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconAction(
                    if (locked) R.drawable.ic_lock else R.drawable.ic_lock_open,
                    if (locked) "Unlock editing" else "Lock editing",
                    { locked = !locked },
                    tint = if (locked) Lamp else Dusk,
                )
                PlayButton(state.playing, host, Modifier.size(44.dp))
                Box {
                    TextButton(
                        onClick = { if (original != null && !original.builtIn) saveMenu = true else naming = true },
                        enabled = changed,
                    ) { Text("Save") }
                    DropdownMenu(expanded = saveMenu, onDismissRequest = { saveMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Save changes") },
                            onClick = { saveMenu = false; store.saveDraftOver() },
                        )
                        DropdownMenuItem(
                            text = { Text("Save as a new sound") },
                            onClick = { saveMenu = false; naming = true },
                        )
                    }
                }
            }
        }
        Text(
            readout(draft, held, locked),
            Modifier.padding(horizontal = 20.dp),
            color = Dusk,
            style = MaterialTheme.typography.bodyMedium,
        )
        NodeEditor(
            bars = draft.bars,
            held = held,
            reach = grip.reach,
            enabled = !locked,
            onHold = { held = it },
            onChange = { bars -> store.changeDraft { it.copy(bars = bars) } },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Drag", color = Dusk, style = MaterialTheme.typography.bodyMedium)
            Grip.entries.forEach { choice ->
                FilterChip(selected = grip == choice, onClick = { grip = choice }, label = { Text(choice.label) })
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (swellOpen) "Hide" else "Change") { swellOpen = !swellOpen }
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Volume swell", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(swellText(draft), color = Dusk, style = MaterialTheme.typography.bodyMedium)
        }
        if (swellOpen) {
            LabeledSlider(
                label = "Depth",
                valueText = "${100 - draft.swellFloor}%",
                value = (100 - draft.swellFloor).toFloat(),
                onChange = { depth -> store.changeDraft { it.copy(swellFloor = 100 - depth.roundToInt()) } },
                range = 0f..100f,
                enabled = !locked,
            )
            LabeledSlider(
                label = "Length",
                valueText = SwellPeriods.label(draft.swellPeriod),
                value = draft.swellPeriod.toFloat(),
                onChange = { index -> store.changeDraft { it.copy(swellPeriod = index.roundToInt()) } },
                range = 0f..SwellPeriods.LAST.toFloat(),
                enabled = !locked && draft.swellFloor < 100,
            )
        }
    }

    if (naming) {
        val suggestion = when {
            original == null -> ""
            else -> "My ${original.name.replaceFirstChar(Char::lowercase)}"
        }
        NameDialog("Name this sound", suggestion, onDismiss = { naming = false }) {
            naming = false
            store.saveDraftAs(it)
        }
    }
    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text("Save your changes?") },
            confirmButton = { TextButton(onClick = { leaving = false; save() }) { Text("Save") } },
            dismissButton = {
                TextButton(onClick = { leaving = false; store.discardDraft() }) { Text("Discard") }
            },
        )
    }
}

private fun readout(sound: Sound, held: Int?, locked: Boolean): String = when {
    held != null -> "${Sound.bandLabel(held)}, ${(sound.bars[held] * 100).roundToInt()}%"
    locked -> "Editing is locked"
    sound.isSilent -> "Every node is at zero, so there is nothing to hear"
    else -> "Drag a node right for more of that tone, left for less"
}

private fun swellText(sound: Sound) =
    if (sound.swellFloor >= 100) "Off"
    else "${100 - sound.swellFloor}% every ${SwellPeriods.label(sound.swellPeriod)}"

/**
 * The sound's curve turned on its side, with one node per band: bright tones at the top, deep
 * tones at the bottom, and louder to the right. This way 32 nodes share the screen's long edge.
 *
 * A touch grabs the node in that row and moves it by as much as the finger moves, so a node
 * never jumps to the finger.
 */
@Composable
private fun NodeEditor(
    bars: List<Float>,
    held: Int?,
    reach: Float,
    enabled: Boolean,
    onHold: (Int?) -> Unit,
    onChange: (List<Float>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentBars by rememberUpdatedState(bars)
    val currentReach by rememberUpdatedState(reach)
    val hold by rememberUpdatedState(onHold)
    val change by rememberUpdatedState(onChange)
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = Dusk)
    // One label for every fifth node is as many as fit comfortably.
    val labels = remember(measurer, labelStyle) {
        (1 until Sound.BANDS step 5).associateWith { measurer.measure(Sound.bandLabel(it), labelStyle) }
    }

    // The side margins (72 and 36 dp) hold the labels and keep drags clear of Android's edge swipes.
    Box(modifier.systemGestureExclusion()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .semantics { contentDescription = "Sound curve with ${Sound.BANDS} draggable nodes" }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val before = currentBars
                        val row = size.height.toFloat() / Sound.BANDS
                        val node = (Sound.BANDS - 1 - (down.position.y / row).toInt()).coerceIn(0, Sound.BANDS - 1)
                        val width = size.width - (72.dp + 36.dp).toPx()
                        hold(node)
                        try {
                            drag(down.id) { move ->
                                move.consume()
                                val moved = (move.position.x - down.position.x) / width
                                change(dragNode(before, node, before[node] + moved, currentReach))
                            }
                        } finally {
                            hold(null)
                        }
                    }
                }
        ) {
            val left = 72.dp.toPx()
            val width = size.width - left - 36.dp.toPx()
            val row = size.height / Sound.BANDS
            fun place(band: Int) =
                Offset(left + width * bars[band], row * (Sound.BANDS - 1 - band) + row / 2)

            // Faint tracks show how far each node can go.
            for (band in bars.indices) {
                val y = place(band).y
                drawLine(
                    if (band == held) Dusk else Raised,
                    Offset(left, y), Offset(left + width, y), 1.dp.toPx(),
                )
            }
            for ((band, text) in labels) {
                drawText(
                    text,
                    topLeft = Offset(left - 14.dp.toPx() - text.size.width, place(band).y - text.size.height / 2f),
                )
            }

            val line = Path()
            for (band in bars.indices) {
                val point = place(band)
                if (band == 0) line.moveTo(point.x, point.y) else line.lineTo(point.x, point.y)
            }
            val fill = Path().apply {
                addPath(line)
                lineTo(left, place(bars.lastIndex).y)
                lineTo(left, place(0).y)
                close()
            }
            val color = toneColor(bars)
            drawPath(fill, color.copy(alpha = .16f))
            drawPath(line, color.copy(alpha = .7f), style = Stroke(2.dp.toPx()))

            val radius = (row * .38f).coerceIn(3.dp.toPx(), 9.dp.toPx())
            for (band in bars.indices) {
                val tone = if (enabled) toneColor(band / (bars.size - 1f)) else Dusk
                if (band == held) drawCircle(tone.copy(alpha = .3f), radius * 2.4f, place(band))
                drawCircle(tone, if (band == held) radius * 1.4f else radius, place(band))
            }
        }
    }
}
