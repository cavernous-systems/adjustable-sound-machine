package io.github.elvishcraftsman.adjustablesoundmachine.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

val Night = Color(0xFF10141F)
val Panel = Color(0xFF1B2233)
val Raised = Color(0xFF28314A)
val Moonlight = Color(0xFFE6E9F2)
val Dusk = Color(0xFF9AA5BF)
val Lamp = Color(0xFFF2B27A)

// This is used in dark bedrooms, so there is only a dark theme.
private val colors = darkColorScheme(
    primary = Lamp,
    onPrimary = Color(0xFF33200F),
    primaryContainer = Color(0xFF4A3524),
    onPrimaryContainer = Color(0xFFFFDDBE),
    secondaryContainer = Raised,
    onSecondaryContainer = Moonlight,
    background = Night,
    onBackground = Moonlight,
    surface = Night,
    onSurface = Moonlight,
    surfaceVariant = Raised,
    onSurfaceVariant = Dusk,
    surfaceContainer = Panel,
    surfaceContainerHigh = Panel,
    surfaceContainerHighest = Raised,
    outline = Color(0xFF5C6784),
    outlineVariant = Color(0xFF323C56),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}

// ChromaDoze colored low tones red and high tones violet. This keeps the idea, softened.
private val tones = listOf(
    Color(0xFFE8845C), Color(0xFFF2B27A), Color(0xFF9CC79B), Color(0xFF7FB8DA), Color(0xFFA59BE0),
)

/** [pitch] runs from 0, the deepest band, to 1, the brightest. */
fun toneColor(pitch: Float): Color {
    val at = pitch.coerceIn(0f, 1f) * (tones.size - 1)
    val index = at.toInt().coerceAtMost(tones.size - 2)
    return lerp(tones[index], tones[index + 1], at - index)
}

/** One color for a whole sound, from where most of its level sits. */
fun toneColor(bars: List<Float>): Color {
    val weights = bars.map { it * it * it }
    val total = weights.sum()
    if (total <= 0f) return Dusk
    val center = weights.withIndex().sumOf { (i, w) -> (i * w).toDouble() }.toFloat() / total
    // Real sounds cluster in the middle, so stretch that part over the whole scale.
    return toneColor((center / (bars.size - 1) - .2f) / .5f)
}
