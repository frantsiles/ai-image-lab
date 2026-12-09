package com.frantsiles.aiimagelab.core.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MaskGeometryTest {

    private val on = 0xFF000000.toInt()

    /** Máscara de [w]x[h] con un rectángulo marcado [x0, x1) × [y0, y1). */
    private fun rect(w: Int, h: Int, x0: Int, y0: Int, x1: Int, y1: Int) =
        IntArray(w * h) { i -> if (i % w in x0 until x1 && i / w in y0 until y1) on else 0 }

    @Test
    fun `iou de mascaras identicas es 1 y sin solape es 0`() {
        val a = rect(10, 10, 0, 0, 5, 5)
        assertEquals(1f, MaskGeometry.iou(a, a), 1e-6f)
        assertEquals(0f, MaskGeometry.iou(a, rect(10, 10, 5, 5, 10, 10)), 1e-6f)
    }

    @Test
    fun `iou con solape parcial`() {
        // 4x4 y 4x4 desplazados 2 en x: intersección 8, unión 24
        val iou = MaskGeometry.iou(rect(10, 10, 0, 0, 4, 4), rect(10, 10, 2, 0, 6, 4))
        assertEquals(8f / 24f, iou, 1e-6f)
    }

    @Test
    fun `centroide del rectangulo marcado`() {
        val c = MaskGeometry.centroid(rect(10, 10, 2, 4, 4, 6), 10, 10)!!
        assertEquals(0.3f, c.x, 1e-6f)
        assertEquals(0.5f, c.y, 1e-6f)
    }

    @Test
    fun `centroide de mascara vacia es null`() {
        assertNull(MaskGeometry.centroid(IntArray(4), 2, 2))
    }

    @Test
    fun `el anillo rodea la caja y queda dentro de la imagen`() {
        val points = MaskGeometry.ring(PixelRect(40, 40, 60, 60), 100, 100, margin = 0.05f, perSide = 5)
        assertEquals(16, points.size)
        points.forEach {
            val outside = it.x <= 0.35f + 1e-6f || it.x >= 0.65f - 1e-6f || it.y <= 0.35f + 1e-6f || it.y >= 0.65f - 1e-6f
            assertTrue("$it está dentro de la caja", outside)
        }
    }

    @Test
    fun `el anillo descarta puntos fuera de la imagen`() {
        val points = MaskGeometry.ring(PixelRect(0, 0, 20, 20), 100, 100, margin = 0.05f, perSide = 5)
        assertTrue(points.all { it.x in 0f..1f && it.y in 0f..1f })
        assertTrue(points.isNotEmpty())
    }

    /** Dibuja una máscara desde texto: '#' = marcado. */
    private fun grid(vararg rows: String): BooleanArray =
        rows.joinToString("").map { it == '#' }.toBooleanArray()

    private fun BooleanArray.render(width: Int) =
        toList().chunked(width).joinToString("\n") { row -> row.joinToString("") { if (it) "#" else "." } }

    @Test
    fun `dilate y erode con radio 1`() {
        val dot = grid(".....", ".....", "..#..", ".....", ".....")
        val grown = MaskGeometry.dilate(dot, 5, 5, 1)
        assertEquals(".....\n.###.\n.###.\n.###.\n.....", grown.render(5))
        assertEquals(dot.render(5), MaskGeometry.erode(grown, 5, 5, 1).render(5))
    }

    @Test
    fun `close une franjas separadas por un hueco angosto`() {
        val bars = grid(".......", ".##.##.", ".##.##.", ".##.##.", ".......")
        assertEquals(".......\n.#####.\n.#####.\n.#####.\n.......", MaskGeometry.close(bars, 7, 5, 1).render(7))
    }

    @Test
    fun `erode achica tambien por el lado que toca el borde`() {
        val full = grid("###", "###", "###")
        assertEquals("...\n.#.\n...", MaskGeometry.erode(full, 3, 3, 1).render(3))
    }

    @Test
    fun `close no agranda una mascara sin huecos`() {
        val block = grid(".....", ".###.", ".###.", ".###.", ".....")
        assertEquals(block.render(5), MaskGeometry.close(block, 5, 5, 1).render(5))
    }

    @Test
    fun `fillHoles llena lo encerrado y respeta lo que toca el borde`() {
        val ring = grid(
            "#####.",
            "#...#.",
            "#...#.",
            "#####.",
        )
        val filled = MaskGeometry.fillHoles(ring, 6, 4)
        assertEquals("#####.\n#####.\n#####.\n#####.", filled.render(6))
    }

    @Test
    fun `conversion entre pixeles y booleanos`() {
        val pixels = intArrayOf(0, 0xFF000000.toInt(), 0x40000000)
        assertEquals(listOf(false, true, false), MaskGeometry.toBooleans(pixels).toList())
        assertEquals(0xFF000000.toInt(), MaskGeometry.toPixels(booleanArrayOf(true))[0])
    }
}
