package dev.tapframe.render

import dev.tapframe.protocol.Frame
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class TextOverlayTest {
    private val pw = PhotoPipeline.PORTRAIT_W
    private val ph = PhotoPipeline.PORTRAIT_H

    @Test
    fun stampWritesPortraitPixelsIntoBufferOrder() {
        val codes = ByteArray(Frame.WIDTH * Frame.HEIGHT) { 1 }
        val layer = ByteArray(pw * ph) { TextOverlay.NONE }
        layer[20 * pw + 10] = 3 // portrait col 10, row 20
        val out = TextOverlay.stamp(codes, layer)
        // Matches PhotoPipeline.toBuffer, and the input is left alone.
        val expected = PhotoPipeline.toBuffer(IntArray(pw * ph) { if (it == 20 * pw + 10) 3 else 1 })
        assertArrayEquals(expected.map { it.toByte() }.toByteArray(), out)
        assertEquals(1, codes[10 * Frame.WIDTH + 20].toInt())
        assertSame(codes, TextOverlay.stamp(codes, null))
    }

    @Test
    fun anglesNormalizeAndSnap() {
        assertEquals(-90f, TextOverlay.normalize(270f), 0f)
        assertEquals(180f, TextOverlay.normalize(-180f), 0f)
        assertEquals(90f, TextOverlay.snapAngle(87f), 0f)
        assertEquals(45f, TextOverlay.snapAngle(48f), 0f)
        assertEquals(30f, TextOverlay.snapAngle(30f), 0f)
        assertEquals(180f, TextOverlay.snapAngle(-178f), 0f)
        assertEquals(0f, TextOverlay.snapAngle(358f), 0f)
    }
}
