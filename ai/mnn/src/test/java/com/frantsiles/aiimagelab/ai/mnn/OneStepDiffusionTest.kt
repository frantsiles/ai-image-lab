package com.frantsiles.aiimagelab.ai.mnn

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class OneStepDiffusionTest {

    @Test
    fun `alphaBar en t 999 coincide con el scheduler de SD`() {
        // Valor de diffusers para scaled_linear(0.00085, 0.012, 1000)
        assertEquals(0.004660, OneStepDiffusion.alphaBar(999), 1e-6)
    }

    @Test
    fun `alphaBar decrece con el paso`() {
        assert(OneStepDiffusion.alphaBar(0) > OneStepDiffusion.alphaBar(500))
    }

    @Test
    fun `si la prediccion es exacta recupera el latente limpio`() {
        val alphaBar = OneStepDiffusion.alphaBar(999)
        val clean = floatArrayOf(0.5f, -1f, 2f)
        val eps = floatArrayOf(0.3f, -0.7f, 1.1f)
        val noisy = FloatArray(3) { i ->
            (kotlin.math.sqrt(alphaBar) * clean[i] + kotlin.math.sqrt(1 - alphaBar) * eps[i]).toFloat()
        }
        assertArrayEquals(clean, OneStepDiffusion.predictOriginal(noisy, eps, alphaBar), 1e-3f)
    }

    @Test
    fun `la misma semilla da el mismo ruido`() {
        assertArrayEquals(OneStepDiffusion.noise(16, 42), OneStepDiffusion.noise(16, 42), 0f)
        assertNotEquals(OneStepDiffusion.noise(16, 42).toList(), OneStepDiffusion.noise(16, 43).toList())
    }

    @Test
    fun `planarToArgb arma pixeles opacos y recorta fuera de rango`() {
        // 2 píxeles: canal R, luego G, luego B
        val planar = floatArrayOf(1f, 0f, 0f, 2f, 0f, -1f)
        val pixels = OneStepDiffusion.planarToArgb(planar, width = 2, height = 1)
        assertEquals(0xFFFF0000.toInt(), pixels[0])
        assertEquals(0xFF00FF00.toInt(), pixels[1])
    }
}
