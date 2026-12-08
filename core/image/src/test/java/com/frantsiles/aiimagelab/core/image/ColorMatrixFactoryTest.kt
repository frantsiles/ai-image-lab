package com.frantsiles.aiimagelab.core.image

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ColorMatrixFactoryTest {

    private val identity = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    /** Aplica la matriz a un píxel RGB como lo haría ColorMatrixColorFilter (sin el recorte a [0,255]). */
    private fun FloatArray.apply(r: Float, g: Float, b: Float): Triple<Float, Float, Float> = Triple(
        this[0] * r + this[1] * g + this[2] * b + this[4],
        this[5] * r + this[6] * g + this[7] * b + this[9],
        this[10] * r + this[11] * g + this[12] * b + this[14],
    )

    @Test
    fun `ajustes neutros producen la identidad`() {
        assertArrayEquals(identity, ColorMatrixFactory.create(Adjustments()), 1e-6f)
    }

    @Test
    fun `saturacion cero deja los tres canales iguales`() {
        val (r, g, b) = ColorMatrixFactory.create(Adjustments(saturation = 0f)).apply(200f, 50f, 10f)
        assertEquals(r, g, 1e-3f)
        assertEquals(g, b, 1e-3f)
    }

    @Test
    fun `brillo maximo suma el rango completo del canal`() {
        val (r, _, _) = ColorMatrixFactory.create(Adjustments(brightness = 1f)).apply(0f, 0f, 0f)
        assertEquals(255f, r, 1e-3f)
    }

    @Test
    fun `el contraste mantiene fijo el gris medio`() {
        val (r, _, _) = ColorMatrixFactory.create(Adjustments(contrast = 1.8f)).apply(127.5f, 127.5f, 127.5f)
        assertEquals(127.5f, r, 1e-3f)
    }

    @Test
    fun `el contraste aleja del gris medio`() {
        val (r, _, _) = ColorMatrixFactory.create(Adjustments(contrast = 2f)).apply(200f, 200f, 200f)
        assertEquals(272.5f, r, 1e-3f)
    }
}
