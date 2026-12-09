package com.frantsiles.aiimagelab.ai.litert.face

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EyeRefinementTest {

    private val size = 32

    @Test
    fun `la máscara cubre los dos ojos y nada lejos de ellos`() {
        val mask = EyeRefinement.eyeMask(size, floatArrayOf(8f, 10f, 24f, 10f), radiusX = 4f, radiusY = 2f, feather = 2f)
        assertEquals(1f, mask[10 * size + 8], 0f)
        assertEquals(1f, mask[10 * size + 24], 0f)
        assertEquals(0f, mask[10 * size + 16], 0f)  // entre los ojos
        assertEquals(0f, mask[25 * size + 8], 0f)   // muy abajo
        // En el anillo difuminado queda entre 0 y 1
        val ring = mask[10 * size + 8 + 5]
        assertTrue(ring > 0f && ring < 1f)
    }

    @Test
    fun `desenfocar una imagen pareja no la cambia`() {
        val flat = FloatArray(3 * size * size) { 0.25f }
        val blurred = EyeRefinement.blur(flat, size, radius = 3)
        blurred.forEach { assertEquals(0.25f, it, 1e-5f) }
    }

    @Test
    fun `desenfocar reparte un punto sin perder brillo`() {
        val image = FloatArray(size * size)
        image[16 * size + 16] = 1f
        val blurred = EyeRefinement.blur(image, size, radius = 2)
        assertEquals(1f, blurred.sum(), 1e-4f)
        assertTrue(blurred[16 * size + 16] < 0.2f)
        assertTrue(blurred[16 * size + 18] > 0f)
    }

    @Test
    fun `mezclar respeta la máscara en cada canal`() {
        val plane = 4
        val from = FloatArray(2 * plane) { 0f }
        val to = FloatArray(2 * plane) { 1f }
        val mask = floatArrayOf(0f, 0.5f, 1f, 0.25f)
        val mixed = EyeRefinement.blend(from, to, mask)
        assertEquals(listOf(0f, 0.5f, 1f, 0.25f, 0f, 0.5f, 1f, 0.25f), mixed.toList())
    }
}
