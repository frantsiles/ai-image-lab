package com.frantsiles.aiimagelab.ai.litert.face

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.ln

class YuNetDecoderTest {

    /** Entrada pequeña: 64 px con strides 8, 16 y 32 → rejillas de 8×8, 4×4 y 2×2. */
    private val config = YuNetDecoder.Config(inputSize = 64, scoreThreshold = 0.5f)

    private fun emptyLevels() = config.strides.map { stride ->
        val cells = (config.inputSize / stride).let { it * it }
        YuNetDecoder.Level(FloatArray(cells), FloatArray(cells), FloatArray(cells * 4), FloatArray(cells * 10))
    }

    @Test
    fun `decodifica caja y puntos en píxeles`() {
        val levels = emptyLevels()
        // Celda fila 2, columna 3 de la escala 8 (rejilla de 8 columnas)
        val idx = 2 * 8 + 3
        levels[0].cls[idx] = 0.9f
        levels[0].obj[idx] = 0.9f
        levels[0].bbox[idx * 4] = 0.5f       // cx = (3 + 0,5)·8 = 28
        levels[0].bbox[idx * 4 + 1] = 0.25f  // cy = (2 + 0,25)·8 = 18
        levels[0].bbox[idx * 4 + 2] = ln(2f) // w = 2·8 = 16
        levels[0].bbox[idx * 4 + 3] = ln(3f) // h = 3·8 = 24
        levels[0].kps[idx * 10] = 1f         // x = (3 + 1)·8 = 32
        levels[0].kps[idx * 10 + 1] = -1f    // y = (2 − 1)·8 = 8

        val faces = YuNetDecoder(config).decode(levels)

        assertEquals(1, faces.size)
        val face = faces.single()
        assertEquals(0.9f, face.score, 1e-5f)
        assertEquals(20f, face.left, 1e-4f)
        assertEquals(6f, face.top, 1e-4f)
        assertEquals(36f, face.right, 1e-4f)
        assertEquals(30f, face.bottom, 1e-4f)
        assertEquals(32f, face.landmarks[0], 1e-4f)
        assertEquals(8f, face.landmarks[1], 1e-4f)
    }

    @Test
    fun `descarta puntajes bajos y cajas repetidas`() {
        val levels = emptyLevels()
        // Dos celdas vecinas que describen casi la misma cara, y una tercera con puntaje bajo
        for ((idx, score) in listOf(10 to 0.95f, 11 to 0.8f, 40 to 0.3f)) {
            levels[0].cls[idx] = score
            levels[0].obj[idx] = score
            levels[0].bbox[idx * 4 + 2] = ln(4f)
            levels[0].bbox[idx * 4 + 3] = ln(4f)
        }

        val faces = YuNetDecoder(config).decode(levels)

        assertEquals(listOf(0.95f), faces.map { it.score })
    }

    @Test
    fun `escalar lleva la cara a la imagen original`() {
        val face = DetectedFace(10f, 20f, 30f, 40f, 0.9f, FloatArray(10) { it.toFloat() })
        val scaled = face.scaled(2f)
        assertEquals(60f, scaled.right, 0f)
        assertEquals(18f, scaled.landmarks[9], 0f)
        assertEquals(0.9f, scaled.score, 0f)
    }
}
