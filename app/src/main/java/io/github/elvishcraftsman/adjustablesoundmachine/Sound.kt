package io.github.elvishcraftsman.adjustablesoundmachine

import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import net.pmarks.chromadoze.NoiseEngine
import org.json.JSONArray
import org.json.JSONObject

/**
 * One sound the user can play.
 *
 * [bars] holds the level of each frequency band, deepest first, from 0 (silent) to 1.
 * Each step of 1/20 is 3 dB. The volume swells between [swellFloor] percent and 100 percent
 * once every [swellPeriod], which is an index into [SwellPeriods].
 */
data class Sound(
    val id: String,
    val name: String,
    val bars: List<Float>,
    val swellFloor: Int = 100,
    val swellPeriod: Int = SwellPeriods.DEFAULT,
    val description: String = "",
    val builtIn: Boolean = false,
) {
    init {
        require(bars.size == BANDS)
    }

    val isSilent get() = bars.all { it <= 0f }

    fun sameAudio(other: Sound) =
        bars == other.bars && swellFloor == other.swellFloor && swellPeriod == other.swellPeriod

    // Uses the same keys and 0..1023 scale as ChromaDoze's saved sounds.
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("bars", JSONArray(bars.map { (it * BAR_MAX).roundToInt() }))
        .put("minvol", swellFloor)
        .put("period", swellPeriod)

    companion object {
        const val BANDS = NoiseEngine.BAND_COUNT
        private const val BAR_MAX = 1023
        private const val LOWEST_HZ = 100.0
        private const val HIGHEST_HZ = 20000.0

        fun fromJson(json: JSONObject): Sound {
            val bars = json.getJSONArray("bars")
            return Sound(
                id = json.getString("id"),
                name = json.getString("name"),
                bars = List(BANDS) { (bars.getInt(it) / BAR_MAX.toFloat()).coerceIn(0f, 1f) },
                swellFloor = json.getInt("minvol").coerceIn(0, 100),
                swellPeriod = json.getInt("period").coerceIn(0, SwellPeriods.LAST),
            )
        }

        /** Snaps a level to what storage can hold, so it survives saving unchanged. */
        fun snap(level: Float): Float =
            (level.coerceIn(0f, 1f) * BAR_MAX).roundToInt() / BAR_MAX.toFloat()

        /** The middle frequency of a band. */
        fun bandHz(band: Int): Double =
            LOWEST_HZ * exp(ln(HIGHEST_HZ / LOWEST_HZ) * (band + 0.5) / BANDS)

        fun bandLabel(band: Int): String {
            val hz = bandHz(band)
            return if (hz < 1000) "${(hz / 10).roundToInt() * 10} Hz"
            else String.format(Locale.getDefault(), "%.1f kHz", hz / 1000)
        }
    }
}

/** ChromaDoze's scale for the length of a volume swell: 10 ms to 60 s in uneven steps. */
object SwellPeriods {
    const val LAST = 53
    const val DEFAULT = 36

    fun seconds(index: Int): Float = when {
        index < 9 -> (index + 1) * .010f
        index < 18 -> (index - 8) * .100f
        index < 36 -> (index - 16) * .5f
        index < 45 -> (index - 26) * 1f
        else -> (index - 41) * 5f
    }

    fun label(index: Int): String {
        val s = seconds(index)
        return when {
            s < 1f -> "${(s * 1000).roundToInt()} ms"
            s % 1f == 0f -> "${s.toInt()} s"
            else -> String.format(Locale.getDefault(), "%.1f s", s)
        }
    }
}

/**
 * Drags one node of the curve to [value]. With a [reach] above zero, nearby nodes are pulled
 * along by the same amount, fading out with distance, so the curve stays smooth.
 *
 * [bars] must be the levels from when the drag began. Otherwise neighbors would drift.
 */
fun dragNode(bars: List<Float>, node: Int, value: Float, reach: Float): List<Float> {
    val delta = value.coerceIn(0f, 1f) - bars[node]
    return bars.mapIndexed { i, old ->
        val distance = (i - node).toFloat()
        val pull = when {
            i == node -> 1f
            reach <= 0f -> 0f
            else -> exp(-(distance * distance) / (2 * reach * reach)).let { if (it < .02f) 0f else it }
        }
        Sound.snap(old + delta * pull)
    }
}

/**
 * The engine gives every sound the same peak level, but ears are far less sensitive to deep
 * tones, so bright sounds would seem much louder. This returns how much to turn a sound down
 * (from 0 to 1) to match the deepest ones. It keeps a night of cycling at an even loudness.
 */
fun loudnessTrim(bars: List<Float>): Float {
    var power = 0.0
    var heard = 0.0
    for (band in bars.indices) {
        if (bars[band] <= 0f) continue
        val hz = Sound.bandHz(band)
        // 60 dB per full bar. Bands get wider in proportion to their frequency.
        val bandPower = 10.0.pow(6.0 * bars[band]) * hz
        power += bandPower
        heard += bandPower * aWeight(hz).pow(2)
    }
    if (heard <= 0.0) return 1f
    return (DEEP_SOUND_HEARD / sqrt(heard / power)).coerceAtMost(1.0).toFloat()
}

/** The share of a sound's level that is heard, for a deep sound like brown noise. */
private const val DEEP_SOUND_HEARD = .505

/** The standard A-weighting curve: relative sensitivity of hearing, about 1 at 1 kHz. */
private fun aWeight(hz: Double): Double {
    val f2 = hz * hz
    return 1.2589 * 12194.0.pow(2) * f2 * f2 /
        ((f2 + 20.6.pow(2)) * sqrt((f2 + 107.7.pow(2)) * (f2 + 737.9.pow(2))) * (f2 + 12194.0.pow(2)))
}
