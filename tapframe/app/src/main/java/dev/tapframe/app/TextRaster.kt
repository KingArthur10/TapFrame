package dev.tapframe.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import dev.tapframe.render.PhotoPipeline
import dev.tapframe.render.TextAlignment
import dev.tapframe.render.TextFont
import dev.tapframe.render.TextItem
import dev.tapframe.render.TextOverlay
import kotlin.math.ceil

/** Lays out and rasterizes [TextItem]s at panel resolution with the system fonts. */
object TextRaster {
    private const val W = PhotoPipeline.PORTRAIT_W
    private const val H = PhotoPipeline.PORTRAIT_H

    fun typeface(font: TextFont, bold: Boolean): Typeface = Typeface.create(
        when (font) {
            TextFont.SANS -> "sans-serif"
            TextFont.SERIF -> "serif"
            TextFont.SCRIPT -> "cursive"
        },
        if (bold) Typeface.BOLD else Typeface.NORMAL,
    )

    private fun paint(item: TextItem) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = typeface(item.font, item.bold)
        textSize = item.size
        color = Color.BLACK
    }

    private fun layout(item: TextItem, paint: TextPaint): StaticLayout {
        val text = item.text.ifEmpty { " " }
        val width = text.split('\n').maxOf { ceil(Layout.getDesiredWidth(it, paint)).toInt() }.coerceAtLeast(1)
        val alignment = when (item.align) {
            TextAlignment.LEFT -> Layout.Alignment.ALIGN_NORMAL
            TextAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextAlignment.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setAlignment(alignment).setIncludePad(false).build()
    }

    /** Unrotated width and height of [item] in panel pixels (outline included). */
    fun size(item: TextItem): Pair<Float, Float> {
        val l = layout(item, paint(item))
        val pad = if (item.outline != null) strokeWidth(item) else 0f
        return l.width + pad to l.height + pad
    }

    private fun strokeWidth(item: TextItem) = maxOf(3f, item.size * 0.16f)

    /**
     * All [items] (later ones on top) as a portrait 304 x 400 layer of ink codes, [TextOverlay.NONE]
     * where there is no text; null when there is nothing to draw.
     */
    fun render(items: List<TextItem>): ByteArray? {
        val visible = items.filter { it.text.isNotBlank() }
        if (visible.isEmpty()) return null
        val layer = ByteArray(W * H) { TextOverlay.NONE }
        val mask = Bitmap.createBitmap(W, H, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(mask)
        val alpha = ByteArray(W * H)
        for (item in visible) {
            val paint = paint(item)
            val layout = layout(item, paint)
            val passes = listOfNotNull(item.outline?.let { it to true }, item.ink to false)
            for ((ink, stroke) in passes) {
                mask.eraseColor(Color.TRANSPARENT)
                paint.style = if (stroke) Paint.Style.STROKE else Paint.Style.FILL
                paint.strokeWidth = if (stroke) strokeWidth(item) else 0f
                paint.strokeJoin = Paint.Join.ROUND
                canvas.save()
                canvas.translate(item.x, item.y)
                canvas.rotate(item.angle)
                canvas.translate(-layout.width / 2f, -layout.height / 2f)
                layout.draw(canvas)
                canvas.restore()
                mask.copyPixelsToBuffer(java.nio.ByteBuffer.wrap(alpha))
                val code = ink.code.toByte()
                for (i in alpha.indices) if ((alpha[i].toInt() and 0xFF) >= 128) layer[i] = code
            }
        }
        mask.recycle()
        return layer
    }
}
