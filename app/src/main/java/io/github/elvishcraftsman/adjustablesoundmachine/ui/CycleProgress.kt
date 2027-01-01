package io.github.elvishcraftsman.adjustablesoundmachine.ui

import android.os.SystemClock
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.elvishcraftsman.adjustablesoundmachine.AppState
import io.github.elvishcraftsman.adjustablesoundmachine.CycleStep
import kotlinx.coroutines.delay

/**
 * Shows where the cycle is. While a sound rests, the bar fills until the next one starts.
 * While two sounds blend, the bar fills with the change from one color to the other, and the
 * curve morphs along with what is heard.
 */
@Composable
fun CycleProgress(state: AppState, step: CycleStep, modifier: Modifier = Modifier) {
    val sound = state.sounds.find { it.id == step.soundId } ?: return
    val next = state.sounds.find { it.id == step.nextId } ?: return
    val from = state.sounds.find { it.id == step.fromId }

    val now by produceState(SystemClock.elapsedRealtime(), step) {
        while (true) {
            value = SystemClock.elapsedRealtime()
            if (step.pausedAt != null) break
            // Redraw just often enough to look smooth. A half-hour bar moves very slowly.
            val phaseMs = if (step.elapsed(value) < step.blendMs) step.blendMs else step.restMs
            delay((phaseMs / 1000).coerceIn(33, 500))
        }
    }
    val elapsed = step.elapsed(now)
    val blending = from != null && elapsed < step.blendMs
    val fraction =
        if (blending) elapsed.toFloat() / step.blendMs
        else ((elapsed - step.blendMs).toFloat() / step.restMs).coerceIn(0f, 1f)
    val remaining = (if (blending) step.blendMs else step.blendMs + step.restMs) - elapsed

    val color = toneColor(sound.bars)
    val startColor = if (blending) toneColor(from.bars) else color
    val bars =
        if (blending) from.bars.zip(sound.bars) { a, b -> a + (b - a) * fraction }
        else sound.bars

    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SoundShape(bars, Modifier.size(width = 64.dp, height = 44.dp))
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(
                    sound.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    when {
                        step.pausedAt != null -> "Cycle paused"
                        blending -> "Blending in from ${from?.name}"
                        else -> "Now in the cycle"
                    },
                    color = Dusk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        ProgressTrack(
            fraction, startColor, color,
            moving = step.pausedAt == null,
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).height(16.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (blending) "Fully blended in ${countdown(remaining)}"
                else "${next.name} starts in ${countdown(remaining)}",
                Modifier.weight(1f).padding(end = 12.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!blending) SoundShape(next.bars, Modifier.size(width = 32.dp, height = 22.dp))
        }
    }
}

@Composable
private fun ProgressTrack(
    fraction: Float,
    start: Color,
    end: Color,
    moving: Boolean,
    modifier: Modifier = Modifier,
) {
    // A slow pulse, about the pace of calm breathing, shows that time is passing.
    val pulse = if (!moving) 0f else {
        val value by rememberInfiniteTransition(label = "pulse").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
            label = "pulse",
        )
        value
    }
    Canvas(modifier) {
        val thick = 6.dp.toPx()
        val left = size.height / 2
        val right = size.width - size.height / 2
        val middle = size.height / 2
        val head = left + (right - left) * fraction
        drawLine(Raised, Offset(left, middle), Offset(right, middle), thick, StrokeCap.Round)
        drawLine(
            Brush.horizontalGradient(listOf(start, end), startX = left, endX = right),
            Offset(left, middle), Offset(head, middle), thick, StrokeCap.Round,
        )
        val color = lerp(start, end, fraction)
        drawCircle(color.copy(alpha = .35f * pulse), 5.dp.toPx() + 3.dp.toPx() * pulse, Offset(head, middle))
        drawCircle(color, 5.dp.toPx(), Offset(head, middle))
    }
}

/** Minutes and seconds, such as 4:05, or 1:04:05 past an hour. */
private fun countdown(ms: Long): String {
    val seconds = (ms + 999) / 1000
    val minutes = seconds / 60
    fun pad(value: Long) = value.toString().padStart(2, '0')
    return if (minutes < 60) "$minutes:${pad(seconds % 60)}"
    else "${minutes / 60}:${pad(minutes % 60)}:${pad(seconds % 60)}"
}
