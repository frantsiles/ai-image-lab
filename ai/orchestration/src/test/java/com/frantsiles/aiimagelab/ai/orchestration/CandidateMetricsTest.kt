package com.frantsiles.aiimagelab.ai.orchestration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CandidateMetricsTest {

    private val w = 8
    private val h = 8
    private val marked = 0xFF000000.toInt()

    private fun gray(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    /** Marca un cuadrado central de 4x4. */
    private val mask = IntArray(w * h) { i -> if (i % w in 2 until 6 && i / w in 2 until 6) marked else 0 }

    /** Damero con dos grises: una "textura" con mucho detalle. */
    private val textured = IntArray(w * h) { i -> gray(if ((i % w + i / w) % 2 == 0) 90 else 150) }

    @Test
    fun `color vale 1 si el relleno tiene las mismas estadisticas que el entorno`() {
        assertEquals(1f, CandidateMetrics.color(textured, textured, mask), 1e-4f)
    }

    @Test
    fun `color baja si el relleno es de otro tono`() {
        val candidate = IntArray(w * h) { i -> if (mask[i] != 0) gray(250) else textured[i] }
        assertTrue(CandidateMetrics.color(candidate, textured, mask) < 0.5f)
    }

    @Test
    fun `costura vale 1 cuando el relleno continua la imagen`() {
        val flat = IntArray(w * h) { gray(120) }
        assertEquals(1f, CandidateMetrics.seam(flat, flat, mask, w, h), 1e-4f)
    }

    @Test
    fun `costura baja si el borde de la marca salta`() {
        val flat = IntArray(w * h) { gray(120) }
        val candidate = IntArray(w * h) { i -> if (mask[i] != 0) gray(200) else flat[i] }
        assertTrue(CandidateMetrics.seam(candidate, flat, mask, w, h) < 0.1f)
    }

    @Test
    fun `textura baja si el relleno es liso sobre un entorno con detalle`() {
        val candidate = IntArray(w * h) { i -> if (mask[i] != 0) gray(120) else textured[i] }
        assertTrue(CandidateMetrics.texture(candidate, textured, mask, w, h) < 0.1f)
        assertEquals(1f, CandidateMetrics.texture(textured, textured, mask, w, h), 1e-4f)
    }

    @Test
    fun `diferencia media absoluta`() {
        assertEquals(0f, CandidateMetrics.meanAbsDiff(textured, textured), 1e-6f)
        val brighter = IntArray(textured.size) { gray(((textured[it] and 0xFF) + 3).coerceAtMost(255)) }
        assertEquals(3f, CandidateMetrics.meanAbsDiff(textured, brighter), 1e-6f)
    }

    @Test
    fun `coseno y promedio de vectores`() {
        assertEquals(1f, CandidateMetrics.cosine(floatArrayOf(1f, 0f), floatArrayOf(2f, 0f)), 1e-6f)
        assertEquals(0f, CandidateMetrics.cosine(floatArrayOf(1f, 0f), floatArrayOf(0f, 3f)), 1e-6f)
        val mean = CandidateMetrics.mean(listOf(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)))
        assertEquals(0.7071f, mean[0], 1e-3f)
    }

    /** Imagen grande: mitad superior oscura (chaleco), inferior clara (encimera), con textura leve. */
    private val bw = 32
    private val bh = 32
    private val bigMask = IntArray(bw * bh) { i -> if (i % bw in 8 until 24 && i / bw in 8 until 24) marked else 0 }
    private fun scene(i: Int): Int {
        val y = i / bw
        val noise = (i * 37 % 7) - 3
        return gray((if (y < 16) 50 else 210) + noise)
    }

    @Test
    fun `coherencia local vale 1 si el relleno continua cada zona con su vecina`() {
        val candidate = IntArray(bw * bh) { scene(it) }
        assertEquals(1f, CandidateMetrics.localConsistency(candidate, bigMask, bw, bh, block = 4, band = 3), 1e-6f)
    }

    @Test
    fun `coherencia local detecta una mancha oscura en la zona clara`() {
        val clean = IntArray(bw * bh) { scene(it) }
        val stained = IntArray(bw * bh) { i ->
            val x = i % bw
            val y = i / bw
            if (x in 12 until 20 && y in 16 until 24) gray(20) else scene(i)
        }
        val cleanScore = CandidateMetrics.localConsistency(clean, bigMask, bw, bh, block = 4, band = 3)
        val stainedScore = CandidateMetrics.localConsistency(stained, bigMask, bw, bh, block = 4, band = 3)
        // La mancha cubre 4 de 16 bloques; los 2 lejos de la frontera oscuro/claro se marcan seguro
        assertTrue("manchado $stainedScore debe quedar bajo limpio $cleanScore", stainedScore <= cleanScore - 0.12f)
    }

    @Test
    fun `reaparicion no premia lo raro y castiga parecerse al objeto`() {
        // El objeto se parecía 0,4 a su entorno: un relleno que se parece 0,3 al objeto no se castiga
        assertEquals(1f, CandidateMetrics.reappearance(fillToObject = 0.3f, objectToContext = 0.4f), 1e-6f)
        assertEquals(1f, CandidateMetrics.reappearance(fillToObject = 0.1f, objectToContext = 0.4f), 1e-6f)
        // Casi igual al objeto: castigo fuerte
        assertTrue(CandidateMetrics.reappearance(fillToObject = 0.95f, objectToContext = 0.4f) < 0.1f)
    }

    @Test
    fun `combine ignora metricas ausentes y reparte los pesos`() {
        val weights = mapOf(ScoreMetric.SEAM to 1f, ScoreMetric.LOCAL to 3f, ScoreMetric.CONTEXT to 2f)
        val total = CandidateMetrics.combine(mapOf(ScoreMetric.SEAM to 1f, ScoreMetric.LOCAL to 0f), weights)
        assertEquals(0.25f, total, 1e-6f)
    }
}
