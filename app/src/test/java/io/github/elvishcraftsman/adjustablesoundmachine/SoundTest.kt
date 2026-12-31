package io.github.elvishcraftsman.adjustablesoundmachine

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundTest {
    @Test
    fun presetsAreUsable() {
        assertEquals(Presets.all.size, Presets.all.map { it.id }.toSet().size)
        for (preset in Presets.all) {
            assertTrue(preset.name, preset.bars.max() > .5f)
            assertTrue(preset.name, preset.bars.min() > 0f)
        }
        assertTrue(Presets.all.map { it.id }.containsAll(Cycle().soundIds))
    }

    @Test
    fun draggingOneNodeLeavesTheRest() {
        val bars = Presets.flat
        val after = dragNode(bars, 10, .9f, 0f)
        assertEquals(.9f, after[10], .001f)
        assertEquals(bars.filterIndexed { i, _ -> i != 10 }, after.filterIndexed { i, _ -> i != 10 })
    }

    @Test
    fun draggingNearbyPullsNeighborsLess() {
        val after = dragNode(Presets.flat, 10, .9f, 1.5f)
        assertTrue(after[10] > after[11] && after[11] > after[12] && after[12] > .5f)
        assertEquals(after[9], after[11], .0001f)
        assertEquals(Presets.flat[20], after[20], 0f)
    }

    @Test
    fun draggingStaysInRange() {
        assertEquals(1f, dragNode(Presets.flat, 0, 5f, 4f)[0], 0f)
        assertEquals(0f, dragNode(Presets.flat, 31, -5f, 4f)[31], 0f)
    }

    @Test
    fun swellLengthsMatchChromaDoze() {
        assertEquals(.01f, SwellPeriods.seconds(0), .0001f)
        assertEquals(1f, SwellPeriods.seconds(18), .0001f)
        assertEquals(10f, SwellPeriods.seconds(36), .0001f)
        assertEquals(60f, SwellPeriods.seconds(SwellPeriods.LAST), .0001f)
        val all = (0..SwellPeriods.LAST).map(SwellPeriods::seconds)
        assertEquals(all.sorted(), all)
    }

    @Test
    fun steppingWrapsAround() {
        val ids = listOf("a", "b", "c")
        assertEquals("a", stepThrough(ids, "c", 1))
        assertEquals("c", stepThrough(ids, "a", -1))
        assertEquals("a", stepThrough(ids, "elsewhere", 1))
        repeat(50) { assertNotEquals("b", stepThrough(ids, "b", 1, shuffle = true, random = Random(it))) }
    }

    @Test
    fun blendKeepsLoudnessSteady() {
        for (i in 0..20) {
            val out = fadeLevel(1 - i / 20f)
            val into = fadeLevel(i / 20f)
            assertTrue(abs(out * out + into * into - 1f) < .001f)
        }
    }

    @Test
    fun brightSoundsAreTurnedDownButNotTooFar() {
        val trims = Presets.all.associate { it.id to loudnessTrim(it.bars) }
        assertEquals(1f, trims.getValue("brown"), .02f)
        for (bright in listOf("pink", "white", "rain", "waterfall")) {
            assertTrue(bright, trims.getValue(bright) < .7f)
        }
        assertTrue(trims.toString(), trims.values.all { it in .3f..1f })
        assertEquals(1f, loudnessTrim(List(Sound.BANDS) { 0f }), 0f)
    }
}
