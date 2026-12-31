package io.github.elvishcraftsman.adjustablesoundmachine

import android.content.SharedPreferences
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundStoreTest {
    private val saved = HashMap<String, String>()

    /** Just the few SharedPreferences methods that the store calls. */
    private val prefs: SharedPreferences = fake { name, args ->
        when (name) {
            "getString" -> saved[args[0]] ?: args[1]
            "edit" -> fake<SharedPreferences.Editor> { call, values ->
                if (call == "putString") saved[values[0] as String] = values[1] as String
                null
            }
            else -> error(name)
        }
    }

    private inline fun <reified T> fake(crossinline handle: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(T::class.java)) { self, method, args ->
            // Editor methods return the editor itself.
            handle(method.name, args ?: emptyArray()) ?: if (method.returnType.isInstance(self)) self else null
        } as T

    private val store = SoundStore(prefs)
    private val state get() = store.state.value

    @Test
    fun savingAnEditedPresetMakesANewSound() {
        store.edit("rain")
        store.changeDraft { it.copy(bars = dragNode(it.bars, 3, 1f, 0f)) }
        store.saveDraftAs("My rain")
        assertNull(state.draft)
        assertEquals("My rain", state.selected.name)
        assertFalse(state.selected.builtIn)
        assertEquals("My rain", SoundStore(prefs).state.value.selected.name)
    }

    @Test
    fun savingOverKeepsTheSameSound() {
        store.editNew()
        store.saveDraftAs("Mine")
        val id = state.selectedId
        store.edit(id)
        store.changeDraft { it.copy(swellFloor = 30) }
        store.saveDraftOver()
        assertEquals(1, state.userSounds.size)
        assertEquals(30, state.userSounds.single().swellFloor)
        assertEquals(id, state.selectedId)
    }

    @Test
    fun cycleAdvancesWithASlowBlend() {
        store.setCycle(Cycle(on = true, soundIds = listOf("rain", "wind", "pink"), blendSeconds = 120))
        assertEquals("rain", state.selectedId)
        store.advanceCycle()
        assertEquals("wind", state.selectedId)
        assertEquals(120f, state.blendSeconds, 0f)
        store.skip(1)
        assertEquals("pink", state.selectedId)
        assertEquals(AppState.QUICK_BLEND, state.blendSeconds, 0f)
        assertTrue(state.cycling)
    }

    @Test
    fun pickingASoundStopsTheCycle() {
        store.setCycle(Cycle(on = true))
        store.select("fan")
        assertFalse(state.cycling)
    }

    @Test
    fun editingPausesTheCycle() {
        store.setCycle(Cycle(on = true))
        store.edit("rain")
        store.advanceCycle()
        assertEquals("rain", state.selectedId)
        store.discardDraft()
        assertTrue(state.cycling)
        assertEquals(AppState.QUICK_BLEND, state.blendSeconds, 0f)
    }

    @Test
    fun deletingCleansUpEverywhere() {
        store.editNew()
        store.saveDraftAs("Mine")
        val id = state.selectedId
        store.toggleFavorite(id)
        store.setCycle(Cycle(on = true, soundIds = listOf(id, "rain")))
        store.delete(id)
        assertTrue(state.userSounds.isEmpty() && state.favorites.isEmpty())
        assertFalse(state.cycling)
        assertTrue(state.sounds.any { it.id == state.selectedId })
    }

    @Test
    fun skippingStaysWithinFavorites() {
        store.toggleFavorite("rain")
        store.toggleFavorite("white")
        store.select("rain")
        store.skip(1)
        assertEquals("white", state.selectedId)
        store.skip(1)
        assertEquals("rain", state.selectedId)
    }

    @Test
    fun restartKnowsWhetherSoundWasPlaying() {
        assertFalse(store.wasPlaying)
        store.setPlaying(true)
        assertTrue(SoundStore(prefs).wasPlaying)
        assertFalse(SoundStore(prefs).state.value.playing)
        store.setPlaying(false, PauseReason.OTHER_APP)
        assertFalse(SoundStore(prefs).wasPlaying)
    }
}
