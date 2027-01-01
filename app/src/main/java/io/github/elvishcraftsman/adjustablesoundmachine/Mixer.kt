package io.github.elvishcraftsman.adjustablesoundmachine

import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.pmarks.chromadoze.NoiseEngine

/**
 * Plays one sound and blends between sounds by running a second engine alongside the first.
 * Use it from the main thread only.
 */
class Mixer(private val scope: CoroutineScope) {
    private class Deck(val engine: NoiseEngine, var sound: Sound) {
        var trim = loudnessTrim(sound.bars)
        var progress = 0f
        var target = 1f
        var perSecond = 1f
    }

    // The last deck is the one fading in or playing. The others are fading out.
    private val decks = ArrayList<Deck>()
    private var fading: Job? = null
    private var master = 1f

    // Fades everything when playback turns on or off, separately from blends between sounds.
    private var power = 0f
    private var powerTarget = 0f
    private var powerPerSecond = 1f

    val isEmpty get() = decks.isEmpty()

    /** Covers the volume setting as well as ducking for other apps. */
    fun setMaster(level: Float) {
        master = level
        applyLevels()
    }

    /** Turns on gradually. During a fade-out, this rises again from the current level. */
    fun turnOn(sound: Sound, seconds: Float) {
        powerTarget = 1f
        powerPerSecond = 1f / seconds
        val last = decks.lastOrNull()
        if (last == null) {
            power = 0f
            addDeck(sound).progress = 1f
            startFading()
        } else if (last.sound.sameAudio(sound)) {
            startFading()
        } else {
            blendTo(sound, minOf(seconds, AppState.QUICK_BLEND))
        }
    }

    /** Cuts a slow start short. */
    fun finishTurningOn() {
        if (powerTarget == 1f) powerPerSecond = 1f / AppState.EDITOR_BLEND
    }

    /** Turns off gradually, returning once it is silent. */
    suspend fun turnOff(seconds: Float) {
        powerTarget = 0f
        powerPerSecond = 1f / seconds
        startFading()
        fading?.join()
    }

    fun blendTo(sound: Sound, seconds: Float) {
        // Someone tapping quickly through sounds shouldn't pile up engines.
        while (decks.size >= MAX_DECKS) {
            // Dropping the quietest one is the least noticeable.
            val quietest = decks.minBy { it.progress }
            decks -= quietest
            release(quietest)
        }
        val perSecond = 1f / seconds.coerceAtLeast(.05f)
        for (deck in decks) {
            deck.target = 0f
            deck.perSecond = perSecond
        }
        addDeck(sound).perSecond = perSecond
        startFading()
    }

    private fun addDeck(sound: Sound): Deck {
        val deck = Deck(NoiseEngine(), sound)
        deck.engine.setVolume(0f)
        send(deck)
        decks += deck
        return deck
    }

    /** Changes the playing sound in place, for live editing. */
    fun adjust(sound: Sound) {
        val deck = decks.lastOrNull() ?: return
        deck.sound = sound
        deck.trim = loudnessTrim(sound.bars)
        send(deck)
        applyLevels()
    }

    fun releaseAll() {
        fading?.cancel()
        decks.forEach(::release)
        decks.clear()
    }

    private fun startFading() {
        fading?.cancel()
        fading = scope.launch {
            while (power != powerTarget || decks.any { it.progress != it.target }) {
                delay(STEP_MS)
                power = approach(power, powerTarget, powerPerSecond)
                if (power == 0f && powerTarget == 0f) {
                    decks.forEach(::release)
                    decks.clear()
                    break
                }
                val iterator = decks.iterator()
                while (iterator.hasNext()) {
                    val deck = iterator.next()
                    deck.progress = approach(deck.progress, deck.target, deck.perSecond)
                    if (deck.target == 0f && deck.progress == 0f) {
                        iterator.remove()
                        release(deck)
                    }
                }
                applyLevels()
            }
        }
    }

    private fun approach(value: Float, target: Float, perSecond: Float): Float {
        val step = perSecond * STEP_MS / 1000f
        return if (target > value) minOf(target, value + step) else maxOf(target, value - step)
    }

    private fun applyLevels() {
        // Hearing is far from linear. Squaring makes the rise from silence sound even.
        val overall = power * power * master
        for (deck in decks) {
            deck.engine.setVolume((fadeLevel(deck.progress) * deck.trim * overall).coerceIn(0f, 1f))
        }
    }

    private fun send(deck: Deck) {
        val sound = deck.sound
        deck.engine.setSound(
            sound.bars.toFloatArray(), sound.swellFloor / 100f, SwellPeriods.seconds(sound.swellPeriod),
        )
    }

    // Stopping waits for the audio thread, so keep that off the main thread.
    private fun release(deck: Deck) {
        thread(name = "release-engine") { deck.engine.release() }
    }

    private companion object {
        const val MAX_DECKS = 3
        const val STEP_MS = 40L
    }
}
