package com.frantsiles.aiimagelab.ai.litert.face

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class FaceAlignmentTest {

    @Test
    fun `recupera una similitud exacta`() {
        val angle = 0.3f
        val scale = 2.5f
        val truth = Similarity(scale * cos(angle), scale * sin(angle), 40f, -12f)
        val src = floatArrayOf(10f, 20f, 50f, 22f, 30f, 45f, 15f, 60f, 48f, 61f)
        val dst = FloatArray(src.size) { i ->
            val x = src[i - i % 2]
            val y = src[i - i % 2 + 1]
            if (i % 2 == 0) truth.mapX(x, y) else truth.mapY(x, y)
        }
        val estimated = Similarity.estimate(src, dst)
        assertEquals(truth.a, estimated.a, 1e-4f)
        assertEquals(truth.b, estimated.b, 1e-4f)
        assertEquals(truth.tx, estimated.tx, 1e-3f)
        assertEquals(truth.ty, estimated.ty, 1e-3f)
        assertEquals(scale, estimated.scale, 1e-4f)
    }

    @Test
    fun `la inversa deshace la transformación`() {
        val t = Similarity(1.7f, -0.4f, 120f, 33f)
        val back = t.inverse()
        val x = 87f
        val y = -15f
        val mx = t.mapX(x, y)
        val my = t.mapY(x, y)
        assertEquals(x, back.mapX(mx, my), 1e-3f)
        assertEquals(y, back.mapY(mx, my), 1e-3f)
    }

    @Test
    fun `una cara en la plantilla queda donde está`() {
        val template = FaceTemplate.ffhq(512)
        val identity = Similarity.estimate(template, template)
        assertEquals(1f, identity.a, 1e-5f)
        assertEquals(0f, identity.b, 1e-5f)
        assertEquals(0f, identity.tx, 1e-3f)
    }

    @Test
    fun `la plantilla escala con el tamaño`() {
        val half = FaceTemplate.ffhq(256)
        assertEquals(FaceTemplate.FFHQ_512[0] / 2, half[0], 1e-5f)
        assertEquals(FaceTemplate.FFHQ_512[9] / 2, half[9], 1e-5f)
    }

    @Test
    fun `la máscara es 1 al centro y 0 en el borde`() {
        val size = 64
        val mask = featherMask(size, feather = 8)
        assertEquals(0f, mask[0], 0f)
        assertEquals(0f, mask[size - 1], 0f)
        assertEquals(1f, mask[(size / 2) * size + size / 2], 0f)
        // Sube sin saltos a lo largo de una fila
        val row = (size / 2) * size
        for (x in 1..8) assert(mask[row + x] >= mask[row + x - 1])
    }
}
