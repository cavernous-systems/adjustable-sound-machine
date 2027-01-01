package io.github.elvishcraftsman.adjustablesoundmachine

import android.content.SharedPreferences
import android.os.SystemClock
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Why playback paused when the user didn't press Pause in the app. */
enum class PauseReason { OTHER_APP, MEDIA_BUTTON }

data class AppState(
    val userSounds: List<Sound> = emptyList(),
    val favorites: Set<String> = emptySet(),
    val selectedId: String = Presets.all.first().id,
    /** The sound open in the editor. It plays instead of the selected one. */
    val draft: Sound? = null,
    val cycle: Cycle = Cycle(),
    val volume: Float = .7f,
    /** How long turning the sound on or off takes. */
    val fadeSeconds: Int = 2,
    val playOnOpen: Boolean = false,
    val playOverOthers: Boolean = false,
    // Not saved:
    val playing: Boolean = false,
    /** How long to blend into the current sound. */
    val blendSeconds: Float = QUICK_BLEND,
    /** Goes up with every deliberate change of sound, which restarts the cycle's rest. */
    val changeCount: Int = 0,
    val lastPause: Pair<PauseReason, Long>? = null,
    val cycleStep: CycleStep? = null,
) {
    val sounds: List<Sound> get() = userSounds + Presets.all
    val selected: Sound get() = sounds.find { it.id == selectedId } ?: Presets.all.first()
    val current: Sound get() = draft ?: selected
    val cycling: Boolean get() = cycle.on && cycle.canRun && draft == null

    /** The cycle's progress, unless it is out of date because the sound changed while paused. */
    val currentStep: CycleStep? get() = cycleStep?.takeIf { it.change == changeCount }

    companion object {
        const val QUICK_BLEND = 1.5f
        /** Hearing a change right away matters more in the editor than smoothness. */
        const val EDITOR_BLEND = .2f
        val FADE_SECONDS = listOf(1, 2, 3, 5, 10, 15, 20, 30, 45, 60)
    }
}

/**
 * Everything the app knows, shared by the screens, the service, the widget, and the tile.
 * Use it from the main thread only.
 */
class SoundStore(
    private val prefs: SharedPreferences,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppState> = _state.asStateFlow()

    private fun update(save: Boolean = true, change: (AppState) -> AppState) {
        _state.value = change(_state.value).withCycleStep()
        if (save) save()
    }

    /** Starts, pauses, resumes, or ends the cycle's current turn to match everything else. */
    private fun AppState.withCycleStep(): AppState {
        val old = cycleStep
        if (!cycling) return if (old == null) this else copy(cycleStep = null)
        if (!playing) {
            return if (old == null || old.pausedAt != null) this
            else copy(cycleStep = old.copy(pausedAt = clock()))
        }
        val restMs = cycle.restMinutes * 60_000L
        val inOrder = stepThrough(cycle.soundIds, selectedId, 1, cycle.shuffle)
        if (old == null || old.change != changeCount) {
            // There is nothing to blend from when the sound is only now turning on.
            val blending = old != null && old.pausedAt == null
            return copy(
                cycleStep = CycleStep(
                    soundId = selectedId,
                    fromId = if (blending) old?.soundId else null,
                    nextId = inOrder,
                    startedAt = clock(),
                    blendMs = if (blending) (blendSeconds * 1000).toLong() else 0,
                    restMs = restMs,
                    change = changeCount,
                )
            )
        }
        // Don't reshuffle the next sound every time something unrelated changes.
        val keepNext = cycle.shuffle && old.nextId in cycle.soundIds && old.nextId != selectedId
        // After a pause, carry on from the same place, but don't repeat an interrupted blend.
        val startedAt =
            if (old.pausedAt == null) old.startedAt
            else clock() - maxOf(old.pausedAt - old.startedAt, old.blendMs)
        return copy(
            cycleStep = old.copy(
                nextId = if (keepNext) old.nextId else inOrder,
                startedAt = startedAt,
                restMs = restMs,
                pausedAt = null,
            )
        )
    }

    // Playing

    /** Whether sound was playing when the app's process last ended. */
    val wasPlaying: Boolean =
        prefs.getString(KEY, null)?.contains("\"playing\":true") == true

    fun setPlaying(playing: Boolean, reason: PauseReason? = null) = update {
        it.copy(playing = playing, lastPause = reason?.let { r -> r to System.currentTimeMillis() })
    }

    /** The user picked a sound, so stay on it. */
    fun select(id: String) = update {
        it.moveTo(id, AppState.QUICK_BLEND).copy(cycle = it.cycle.copy(on = false))
    }

    /** Next and previous buttons. These stay within the cycle or the favorites when they apply. */
    fun skip(places: Int) = update {
        if (it.draft != null) return@update it
        val favorites = it.sounds.map(Sound::id).filter(it.favorites::contains)
        val ids = when {
            it.cycling -> it.cycle.soundIds
            favorites.size >= 2 && it.selectedId in favorites -> favorites
            else -> it.sounds.map(Sound::id)
        }
        // Next goes where the screen says it will, even in random order.
        val planned = it.currentStep?.nextId?.takeIf { places == 1 }
        val id = planned ?: stepThrough(ids, it.selectedId, places, it.cycling && it.cycle.shuffle)
        it.moveTo(id, AppState.QUICK_BLEND)
    }

    /** The cycle finished resting on a sound. */
    fun advanceCycle() = update {
        if (!it.cycling) return@update it
        val next = it.currentStep?.nextId
            ?: stepThrough(it.cycle.soundIds, it.selectedId, 1, it.cycle.shuffle)
        it.moveTo(next, it.cycle.blendSeconds.toFloat())
    }

    private fun AppState.moveTo(id: String, blend: Float) =
        copy(selectedId = id, blendSeconds = blend, changeCount = changeCount + 1)

    // Cycle

    fun setCycle(cycle: Cycle) = update {
        val on = cycle.on && cycle.canRun
        val next = it.copy(cycle = cycle.copy(on = on))
        if (on && it.selectedId !in cycle.soundIds) {
            next.moveTo(cycle.soundIds.first(), AppState.QUICK_BLEND)
        } else {
            next
        }
    }

    // Library

    fun toggleFavorite(id: String) = update {
        it.copy(favorites = if (id in it.favorites) it.favorites - id else it.favorites + id)
    }

    fun rename(id: String, name: String) = update {
        it.copy(userSounds = it.userSounds.map { s -> if (s.id == id) s.copy(name = name) else s })
    }

    fun move(id: String, step: Int) = update {
        val from = it.userSounds.indexOfFirst { s -> s.id == id }
        val to = from + step
        if (from < 0 || to !in it.userSounds.indices) return@update it
        it.copy(userSounds = it.userSounds.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun delete(id: String) = update {
        val ids = it.cycle.soundIds - id
        val cycle = it.cycle.copy(soundIds = ids, on = it.cycle.on && ids.size >= 2)
        val rest = it.copy(
            userSounds = it.userSounds.filter { s -> s.id != id },
            favorites = it.favorites - id,
            cycle = cycle,
        )
        when {
            it.selectedId != id -> rest
            cycle.on -> rest.moveTo(ids.first(), AppState.QUICK_BLEND)
            else -> rest.moveTo(rest.sounds.first().id, AppState.QUICK_BLEND)
        }
    }

    // Editor

    fun edit(id: String) = update {
        val sound = it.sounds.find { s -> s.id == id } ?: return@update it
        it.copy(selectedId = id, draft = sound, blendSeconds = AppState.EDITOR_BLEND)
    }

    fun editNew() = update {
        it.copy(draft = Sound(NEW_ID, "New sound", Presets.flat), blendSeconds = AppState.EDITOR_BLEND)
    }

    /** Called many times per second during a drag, so it leaves saving to [save]. */
    fun changeDraft(change: (Sound) -> Sound) = update(save = false) {
        it.copy(draft = it.draft?.let(change))
    }

    fun discardDraft() = update { it.copy(draft = null).moveTo(it.selectedId, AppState.QUICK_BLEND) }

    fun saveDraftOver() = update {
        val draft = it.draft ?: return@update it
        it.copy(
            userSounds = it.userSounds.map { s -> if (s.id == draft.id) draft else s },
            draft = null,
            changeCount = it.changeCount + 1,
        )
    }

    fun saveDraftAs(name: String) = update {
        val draft = it.draft ?: return@update it
        val sound = draft.copy(
            id = UUID.randomUUID().toString(), name = name, description = "", builtIn = false,
        )
        it.copy(
            userSounds = it.userSounds + sound,
            selectedId = sound.id,
            draft = null,
            cycle = it.cycle.copy(on = false),
        )
    }

    // Settings

    fun setVolume(volume: Float) = update(save = false) { it.copy(volume = volume) }
    fun setFadeSeconds(seconds: Int) = update { it.copy(fadeSeconds = seconds) }
    fun setPlayOnOpen(on: Boolean) = update { it.copy(playOnOpen = on) }
    fun setPlayOverOthers(on: Boolean) = update { it.copy(playOverOthers = on) }

    // Storage

    fun save() {
        prefs.edit().putString(KEY, _state.value.toJson().toString()).apply()
    }

    private fun load(): AppState {
        val text = prefs.getString(KEY, null) ?: return AppState()
        return try {
            stateFromJson(JSONObject(text))
        } catch (e: JSONException) {
            AppState()
        }
    }

    companion object {
        const val NEW_ID = "new"
        private const val KEY = "state"
    }
}

fun AppState.toJson(): JSONObject = JSONObject()
    .put("sounds", JSONArray(userSounds.map(Sound::toJson)))
    .put("favorites", JSONArray(favorites.toList()))
    .put("selected", selectedId)
    .put("draft", draft?.toJson())
    .put("volume", volume.toDouble())
    .put("playing", playing)
    .put("fadeSeconds", fadeSeconds)
    .put("playOnOpen", playOnOpen)
    .put("playOverOthers", playOverOthers)
    .put(
        "cycle", JSONObject()
            .put("on", cycle.on)
            .put("sounds", JSONArray(cycle.soundIds))
            .put("restMinutes", cycle.restMinutes)
            .put("blendSeconds", cycle.blendSeconds)
            .put("shuffle", cycle.shuffle)
    )

fun stateFromJson(json: JSONObject): AppState {
    val sounds = json.getJSONArray("sounds").let { a -> List(a.length()) { Sound.fromJson(a.getJSONObject(it)) } }
    val known = (sounds + Presets.all).map(Sound::id).toSet()
    val cycle = json.getJSONObject("cycle")
    val cycleIds = cycle.getJSONArray("sounds").strings().filter(known::contains)
    return AppState(
        userSounds = sounds,
        favorites = json.getJSONArray("favorites").strings().filter(known::contains).toSet(),
        selectedId = json.getString("selected").takeIf(known::contains) ?: Presets.all.first().id,
        draft = json.optJSONObject("draft")?.let(Sound::fromJson)?.let { draft ->
            draft.copy(builtIn = Presets.all.any { it.id == draft.id })
        },
        volume = json.getDouble("volume").toFloat().coerceIn(0f, 1f),
        fadeSeconds = json.optInt("fadeSeconds", 2).coerceIn(1, 60),
        playOnOpen = json.getBoolean("playOnOpen"),
        playOverOthers = json.getBoolean("playOverOthers"),
        cycle = Cycle(
            on = cycle.getBoolean("on") && cycleIds.size >= 2,
            soundIds = cycleIds,
            restMinutes = cycle.getInt("restMinutes").coerceAtLeast(1),
            blendSeconds = cycle.getInt("blendSeconds").coerceAtLeast(1),
            shuffle = cycle.getBoolean("shuffle"),
        ),
    )
}

private fun JSONArray.strings() = List(length()) { getString(it) }
