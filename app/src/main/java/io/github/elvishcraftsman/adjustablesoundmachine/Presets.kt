package io.github.elvishcraftsman.adjustablesoundmachine

/** The sounds that come with the app. Every one is generated; none are recordings. */
object Presets {
    /**
     * Builds a curve from (band, decibels) points, joined by straight lines.
     * The engine evens out overall loudness, so only the shape matters.
     */
    private fun curve(vararg points: Pair<Int, Int>): List<Float> = List(Sound.BANDS) { band ->
        val right = points.indexOfFirst { it.first >= band }.coerceAtLeast(1)
        val (x0, y0) = points[right - 1]
        val (x1, y1) = points[right]
        val db = y0 + (y1 - y0) * (band - x0).toFloat() / (x1 - x0)
        // 60 dB spans the full height of a bar.
        Sound.snap(TOP + db / 60f)
    }

    private const val TOP = .92f

    private fun preset(
        id: String,
        name: String,
        description: String,
        bars: List<Float>,
        swellFloor: Int = 100,
        swellPeriod: Int = SwellPeriods.DEFAULT,
    ) = Sound(id, name, bars, swellFloor, swellPeriod, description, builtIn = true)

    // The 32 bands span 7.6 octaves. Pink falls 3 dB per octave and brown falls 6.
    val all: List<Sound> = listOf(
        preset("brown", "Brown noise", "Low and warm", curve(0 to 0, 31 to -45)),
        preset("pink", "Pink noise", "Balanced and soft", curve(0 to 0, 31 to -23)),
        preset("white", "White noise", "Bright and even", curve(0 to -14, 31 to -14)),
        preset("green", "Green noise", "Centered on the middle tones",
            curve(0 to -16, 9 to 0, 12 to 0, 31 to -42)),
        preset("fan", "Box fan", "A steady hum with some air",
            curve(0 to -3, 4 to 0, 8 to -9, 14 to -13, 20 to -22, 31 to -46)),
        preset("cabin", "Airplane cabin", "Deep, wide, and constant",
            curve(0 to 0, 6 to -4, 12 to -16, 20 to -27, 31 to -50)),
        preset("rain", "Steady rain", "Crisp, with a soft low end",
            curve(0 to -24, 8 to -20, 17 to -5, 23 to 0, 27 to -4, 31 to -14)),
        preset("waterfall", "Waterfall", "Full and rushing",
            curve(0 to -6, 7 to 0, 18 to -7, 25 to -12, 31 to -24)),
        preset("ocean", "Ocean swell", "Rises and falls every 10 seconds",
            curve(0 to 0, 10 to -9, 20 to -20, 31 to -36), swellFloor = 22, swellPeriod = 36),
        preset("wind", "Night wind", "Slow, hollow gusts",
            curve(0 to -14, 7 to 0, 11 to -5, 18 to -28, 31 to -55), swellFloor = 40, swellPeriod = 41),
    )

    val flat: List<Float> = List(Sound.BANDS) { Sound.snap(.5f) }
}
