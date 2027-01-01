package io.github.elvishcraftsman.adjustablesoundmachine

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Slowly moves through [soundIds], resting on each one before blending into the next. */
data class Cycle(
    val on: Boolean = false,
    val soundIds: List<String> = listOf("brown", "ocean", "pink", "wind"),
    val restMinutes: Int = 30,
    val blendSeconds: Int = 60,
    val shuffle: Boolean = false,
) {
    val canRun get() = soundIds.size >= 2

    companion object {
        val REST_MINUTES = listOf(1, 5, 10, 15, 20, 30, 45, 60, 90, 120)
        val BLEND_SECONDS = listOf(5, 15, 30, 60, 120, 300)
    }
}

/**
 * One sound's turn in the cycle: blending in for [blendMs], then resting for [restMs].
 * Times are in milliseconds on the store's clock.
 */
data class CycleStep(
    val soundId: String,
    /** The sound being blended out of, if this turn began with a blend. */
    val fromId: String?,
    val nextId: String,
    val startedAt: Long,
    val blendMs: Long,
    val restMs: Long,
    /** The [AppState.changeCount] this turn belongs to. */
    val change: Int,
    val pausedAt: Long? = null,
) {
    /** When the blend into the next sound starts. */
    val endsAt: Long get() = startedAt + blendMs + restMs

    fun elapsed(now: Long): Long = ((pausedAt ?: now) - startedAt).coerceIn(0, blendMs + restMs)
}

/** The id that is [step] places after [current], wrapping around at the ends. */
fun stepThrough(
    ids: List<String>,
    current: String,
    step: Int,
    shuffle: Boolean = false,
    random: Random = Random,
): String {
    if (ids.isEmpty()) return current
    if (shuffle) return ids.filter { it != current }.randomOrNull(random) ?: current
    val at = ids.indexOf(current)
    if (at < 0) return if (step > 0) ids.first() else ids.last()
    return ids[(at + step).mod(ids.size)]
}

/**
 * Turns linear fade progress into a volume level. Two unrelated noises add up to a constant
 * loudness when their squared levels sum to 1, and sin² + cos² does exactly that.
 */
fun fadeLevel(progress: Float): Float = sin(progress.coerceIn(0f, 1f) * PI / 2).toFloat()
