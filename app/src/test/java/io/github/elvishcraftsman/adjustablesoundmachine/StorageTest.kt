package io.github.elvishcraftsman.adjustablesoundmachine

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class StorageTest {
    private val mine = Presets.all[3].copy(id = "mine", name = "Mine", description = "", builtIn = false)

    private fun reload(state: AppState) = stateFromJson(JSONObject(state.toJson().toString()))

    @Test
    fun everythingSavedComesBack() {
        val state = AppState(
            userSounds = listOf(mine),
            favorites = setOf("mine", "rain"),
            selectedId = "mine",
            draft = mine.copy(bars = dragNode(mine.bars, 5, .2f, 1.5f)),
            cycle = Cycle(on = true, soundIds = listOf("mine", "rain"), restMinutes = 5, blendSeconds = 120, shuffle = true),
            volume = .25f,
            fadeSeconds = 10,
            playOnOpen = true,
            playOverOthers = true,
        )
        assertEquals(state, reload(state))
    }

    @Test
    fun missingSoundsAreDropped() {
        val state = AppState(
            favorites = setOf("gone"),
            selectedId = "gone",
            cycle = Cycle(on = true, soundIds = listOf("gone", "rain")),
        )
        val loaded = reload(state)
        assertEquals("brown", loaded.selectedId)
        assertEquals(emptySet<String>(), loaded.favorites)
        assertEquals(false, loaded.cycle.on)
        assertEquals(listOf("rain"), loaded.cycle.soundIds)
    }
}
