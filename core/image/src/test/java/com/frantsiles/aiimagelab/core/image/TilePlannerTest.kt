package com.frantsiles.aiimagelab.core.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TilePlannerTest {

    /** Las zonas conservadas deben cubrir todo el eje, en orden y sin huecos ni solapes. */
    private fun assertCovers(spans: List<AxisSpan>, length: Int) {
        assertEquals(0, spans.first().keepFrom)
        assertEquals(length, spans.last().keepTo)
        spans.zipWithNext().forEach { (a, b) -> assertEquals(a.keepTo, b.keepFrom) }
    }

    /** Cada zona conservada debe estar dentro de su propia tesela. */
    private fun assertInsideTile(spans: List<AxisSpan>, tile: Int) {
        spans.forEach { assertTrue("$it fuera de la tesela", it.keepFrom >= it.start && it.keepTo <= it.start + tile) }
    }

    @Test
    fun `un eje mas corto que la tesela usa una sola tesela`() {
        assertEquals(listOf(AxisSpan(0, 0, 90)), TilePlanner.axis(90, tile = 128, overlap = 16))
    }

    @Test
    fun `un eje exacto usa una sola tesela`() {
        assertEquals(listOf(AxisSpan(0, 0, 128)), TilePlanner.axis(128, tile = 128, overlap = 16))
    }

    @Test
    fun `cubre ejes largos sin huecos y con la ultima tesela alineada al final`() {
        for (length in listOf(129, 200, 241, 256, 1000, 1024, 3001)) {
            val spans = TilePlanner.axis(length, tile = 128, overlap = 16)
            assertCovers(spans, length)
            assertInsideTile(spans, tile = 128)
            assertEquals(length - 128, spans.last().start)
        }
    }

    @Test
    fun `el corte entre teselas cae en la mitad del solapamiento`() {
        val spans = TilePlanner.axis(240, tile = 128, overlap = 16)
        // Teselas en 0 y 112; se solapan en [112, 128) y el corte queda en 120
        assertEquals(listOf(AxisSpan(0, 0, 120), AxisSpan(112, 120, 240)), spans)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rechaza un solapamiento igual a la tesela`() {
        TilePlanner.axis(500, tile = 128, overlap = 128)
    }
}
