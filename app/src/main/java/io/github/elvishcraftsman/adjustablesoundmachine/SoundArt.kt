package io.github.elvishcraftsman.adjustablesoundmachine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import io.github.elvishcraftsman.adjustablesoundmachine.ui.Night
import io.github.elvishcraftsman.adjustablesoundmachine.ui.toneColor

private const val SIZE = 320

/** Cover art for the media controls: the sound's own curve, in its own color. */
fun soundArt(sound: Sound): Bitmap {
    val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val side = SIZE.toFloat()
    val color = toneColor(sound.bars)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(
        0f, 0f, 0f, side,
        lerp(Night, color, .45f).toArgb(), lerp(Night, color, .15f).toArgb(),
        Shader.TileMode.CLAMP,
    )
    canvas.drawPaint(paint)

    val curve = Path().apply {
        moveTo(0f, side)
        sound.bars.forEachIndexed { i, level ->
            lineTo(side * i / (sound.bars.size - 1), side * (.95f - .7f * level))
        }
        lineTo(side, side)
        close()
    }
    paint.shader = null
    paint.color = color.toArgb()
    canvas.drawPath(curve, paint)
    return bitmap
}
