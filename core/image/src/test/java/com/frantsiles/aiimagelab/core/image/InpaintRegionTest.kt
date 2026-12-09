package com.frantsiles.aiimagelab.core.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InpaintRegionTest {

    private val marked = 0xFF000000.toInt()

    @Test
    fun `maskBounds devuelve null si no hay nada marcado`() {
        assertNull(InpaintRegion.maskBounds(IntArray(16), 4, 4))
    }

    @Test
    fun `maskBounds encierra los pixeles marcados con bordes exclusivos`() {
        val pixels = IntArray(5 * 4)
        pixels[1 * 5 + 1] = marked
        pixels[2 * 5 + 3] = marked
        assertEquals(PixelRect(1, 1, 4, 3), InpaintRegion.maskBounds(pixels, 5, 4))
    }

    @Test
    fun `contextRect es un cuadrado centrado con margen`() {
        val rect = InpaintRegion.contextRect(PixelRect(900, 900, 1100, 1000), 4000, 3000, contextScale = 2f, minSide = 256)
        assertEquals(PixelRect(800, 750, 1200, 1150), rect)
    }

    @Test
    fun `contextRect respeta el lado minimo`() {
        val rect = InpaintRegion.contextRect(PixelRect(1000, 1000, 1010, 1010), 4000, 3000, contextScale = 2f, minSide = 512)
        assertEquals(512, rect.width)
        assertEquals(512, rect.height)
    }

    @Test
    fun `contextRect se desplaza para quedar dentro de la imagen`() {
        val rect = InpaintRegion.contextRect(PixelRect(0, 0, 100, 100), 4000, 3000, contextScale = 2f, minSide = 512)
        assertEquals(PixelRect(0, 0, 512, 512), rect)
    }

    @Test
    fun `contextRect usa el eje completo si la imagen es mas pequena que el cuadrado`() {
        val rect = InpaintRegion.contextRect(PixelRect(100, 50, 200, 150), 600, 300, contextScale = 2f, minSide = 512)
        assertEquals(PixelRect(0, 0, 512, 300), rect)
    }

    @Test
    fun `expand agranda la caja sin salirse de la imagen`() {
        assertEquals(PixelRect(0, 40, 130, 100), InpaintRegion.expand(PixelRect(10, 60, 110, 90), 20, 130, 100))
    }
}
