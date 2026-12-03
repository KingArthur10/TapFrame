package dev.tapframe.render

import dev.tapframe.protocol.Frame
import dev.tapframe.protocol.Ink
import kotlin.math.abs
import kotlin.math.roundToInt

enum class TextFont(val label: String) { SANS("Sans"), SERIF("Serif"), SCRIPT("Script") }

enum class TextAlignment(val label: String) { LEFT("Left"), CENTER("Center"), RIGHT("Right") }

/**
 * A caption on the photo, in portrait coordinates (304 x 400): centered on ([x], [y]), turned
 * [angle] degrees clockwise, [size] the font size in panel pixels. Drawn in solid [ink], optionally
 * ringed by [outline] ink so it reads on any background.
 */
data class TextItem(
    val id: Long,
    val text: String = "Your text",
    val font: TextFont = TextFont.SANS,
    val bold: Boolean = true,
    val size: Float = 36f,
    val ink: Ink = Ink.BLACK,
    val outline: Ink? = Ink.WHITE,
    val x: Float = PhotoPipeline.PORTRAIT_W / 2f,
    val y: Float = PhotoPipeline.PORTRAIT_H * 0.82f,
    val angle: Float = 0f,
    val align: TextAlignment = TextAlignment.CENTER,
) {
    companion object {
        val SIZE = 12f..120f
    }
}

/** Text drawn on top of the dithered image: solid inks keep letters crisp instead of speckled. */
object TextOverlay {
    /** Layer value for "no text here". */
    const val NONE: Byte = -1

    /**
     * A copy of [codes] (buffer order, 400 x 304) with [layer] (portrait order, 304 x 400; ink codes or
     * [NONE]) stamped on top.
     */
    fun stamp(codes: ByteArray, layer: ByteArray?): ByteArray {
        if (layer == null) return codes
        require(layer.size == PhotoPipeline.PORTRAIT_W * PhotoPipeline.PORTRAIT_H && codes.size == Frame.WIDTH * Frame.HEIGHT)
        val out = codes.copyOf()
        for (p in layer.indices) {
            val code = layer[p]
            if (code == NONE) continue
            // Portrait (col, row) is buffer (x = row, y = col); see PhotoPipeline.toBuffer.
            val col = p % PhotoPipeline.PORTRAIT_W; val row = p / PhotoPipeline.PORTRAIT_W
            out[col * Frame.WIDTH + row] = code
        }
        return out
    }

    /** [degrees] in -180 (exclusive) .. 180. */
    fun normalize(degrees: Float): Float {
        var a = degrees % 360f
        if (a <= -180f) a += 360f
        if (a > 180f) a -= 360f
        return a
    }

    /** [degrees] pulled onto the nearest multiple of [step] when within [tolerance]; normalized. */
    fun snapAngle(degrees: Float, step: Float = 45f, tolerance: Float = 4f): Float {
        val a = normalize(degrees)
        val nearest = (a / step).roundToInt() * step
        return normalize(if (abs(a - nearest) <= tolerance) nearest else a)
    }

    /** [value] pulled onto [target] when within [tolerance]. */
    fun snap(value: Float, target: Float, tolerance: Float): Float = if (abs(value - target) <= tolerance) target else value
}
