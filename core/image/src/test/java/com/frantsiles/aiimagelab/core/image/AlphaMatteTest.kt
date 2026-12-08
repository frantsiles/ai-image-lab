package com.frantsiles.aiimagelab.core.image

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.FloatBuffer

class AlphaMatteTest {

    @Test
    fun `por debajo del umbral bajo es transparente y por encima del alto es opaco`() {
        assertEquals(0, AlphaMatte.confidenceToAlpha(0.1f, low = 0.3f, high = 0.7f))
        assertEquals(255, AlphaMatte.confidenceToAlpha(0.9f, low = 0.3f, high = 0.7f))
    }

    @Test
    fun `el punto medio del rango queda semitransparente`() {
        assertEquals(128, AlphaMatte.confidenceToAlpha(0.5f, low = 0.3f, high = 0.7f))
    }

    @Test
    fun `invert usa la confianza contraria y solo escribe el canal alfa`() {
        val pixels = AlphaMatte.toAlphaPixels(FloatBuffer.wrap(floatArrayOf(0f, 1f)), invert = true, 0.3f, 0.7f)
        assertArrayEquals(intArrayOf(0xFF shl 24, 0), pixels)
    }

    @Test
    fun `no consume el buffer original`() {
        val buffer = FloatBuffer.wrap(floatArrayOf(1f, 1f, 1f))
        AlphaMatte.toAlphaPixels(buffer, invert = false, 0.3f, 0.7f)
        assertEquals(3, buffer.remaining())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rechaza un rango vacio`() {
        AlphaMatte.confidenceToAlpha(0.5f, low = 0.5f, high = 0.5f)
    }
}
