package com.frantsiles.aiimagelab.core.image

import org.junit.Assert.assertEquals
import org.junit.Test

class NormalizedRectTest {

    @Test
    fun `withEdges no deja salir los bordes de la imagen`() {
        val rect = NormalizedRect.FULL.withEdges(left = -0.5f, bottom = 1.7f)
        assertEquals(NormalizedRect.FULL, rect)
    }

    @Test
    fun `withEdges respeta el tamano minimo`() {
        val rect = NormalizedRect(0.2f, 0.2f, 0.8f, 0.8f).withEdges(left = 0.9f, minSize = 0.1f)
        assertEquals(0.7f, rect.left, 1e-6f)
        assertEquals(0.1f, rect.width, 1e-6f)
    }

    @Test
    fun `offsetBy mantiene el tamano y queda dentro de la imagen`() {
        val rect = NormalizedRect(0.5f, 0.5f, 0.9f, 0.9f).offsetBy(0.5f, -1f)
        assertEquals(0.6f, rect.left, 1e-5f)
        assertEquals(0f, rect.top, 1e-5f)
        assertEquals(1f, rect.right, 1e-5f)
        assertEquals(0.4f, rect.bottom, 1e-5f)
    }

    @Test
    fun `toPixelBounds convierte a pixeles dentro de la imagen`() {
        val bounds = NormalizedRect(0.25f, 0.5f, 0.75f, 1f).toPixelBounds(400, 200)
        assertEquals(PixelBounds(100, 100, 200, 100), bounds)
    }

    @Test
    fun `toPixelBounds nunca devuelve tamano cero`() {
        val bounds = NormalizedRect(0.999f, 0.999f, 1f, 1f).toPixelBounds(10, 10)
        assertEquals(PixelBounds(9, 9, 1, 1), bounds)
    }
}
