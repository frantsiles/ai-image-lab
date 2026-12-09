package com.frantsiles.aiimagelab.ai.litert.face

import kotlin.math.min
import kotlin.math.sqrt

/**
 * Transformación de similitud (rotación, escala uniforme y traslación, sin reflejo):
 * x' = a·x − b·y + tx, y' = b·x + a·y + ty.
 */
internal data class Similarity(val a: Float, val b: Float, val tx: Float, val ty: Float) {

    val scale: Float get() = sqrt(a * a + b * b)

    fun mapX(x: Float, y: Float) = a * x - b * y + tx
    fun mapY(x: Float, y: Float) = b * x + a * y + ty

    fun inverse(): Similarity {
        val det = a * a + b * b
        val ia = a / det
        val ib = -b / det
        return Similarity(ia, ib, -(ia * tx - ib * ty), -(ib * tx + ia * ty))
    }

    /** Valores para `android.graphics.Matrix.setValues` (3×3 por filas). */
    fun toMatrixValues() = floatArrayOf(a, -b, tx, b, a, ty, 0f, 0f, 1f)

    companion object {
        /**
         * Similitud de mínimos cuadrados que lleva los puntos [src] a [dst] (pares x, y intercalados).
         * Es la solución cerrada de Umeyama sin reflejo.
         */
        fun estimate(src: FloatArray, dst: FloatArray): Similarity {
            require(src.size == dst.size && src.size >= 4 && src.size % 2 == 0) { "Se necesitan al menos 2 pares de puntos" }
            val n = src.size / 2
            var sx = 0f; var sy = 0f; var dx = 0f; var dy = 0f
            for (i in 0 until n) {
                sx += src[2 * i]; sy += src[2 * i + 1]; dx += dst[2 * i]; dy += dst[2 * i + 1]
            }
            sx /= n; sy /= n; dx /= n; dy /= n
            var dot = 0f; var cross = 0f; var norm = 0f
            for (i in 0 until n) {
                val x = src[2 * i] - sx; val y = src[2 * i + 1] - sy
                val u = dst[2 * i] - dx; val v = dst[2 * i + 1] - dy
                dot += x * u + y * v
                cross += x * v - y * u
                norm += x * x + y * y
            }
            require(norm > 0f) { "Los puntos de origen coinciden" }
            val a = dot / norm
            val b = cross / norm
            return Similarity(a, b, dx - (a * sx - b * sy), dy - (b * sx + a * sy))
        }
    }
}

internal object FaceTemplate {
    /**
     * Posición de los 5 puntos de una cara alineada como en FFHQ, en un recorte de 512 px.
     * Es la plantilla de facexlib, la que usa GFPGAN para alinear y volver a pegar.
     */
    val FFHQ_512 = floatArrayOf(
        192.98138f, 239.94708f,
        318.90277f, 240.1936f,
        256.63416f, 314.01935f,
        201.26117f, 371.41043f,
        313.08905f, 371.15118f,
    )
    const val FFHQ_SIZE = 512

    /** La plantilla para un recorte de [size] px. */
    fun ffhq(size: Int): FloatArray = FloatArray(FFHQ_512.size) { FFHQ_512[it] * size / FFHQ_SIZE }
}

/**
 * Máscara para pegar el rostro restaurado: 1 en el centro y bajando suave (smoothstep) hasta 0 en el
 * borde, a lo largo de [feather] píxeles. Así no se nota el corte del recorte cuadrado.
 *
 * @return [size]×[size] valores en 0..1, fila por fila.
 */
internal fun featherMask(size: Int, feather: Int): FloatArray {
    require(feather in 1..size / 2) { "El difuminado debe estar entre 1 y ${size / 2}" }
    fun ramp(i: Int): Float {
        val distance = min(i, size - 1 - i).toFloat()
        val t = (distance / feather).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }
    val edge = FloatArray(size) { ramp(it) }
    return FloatArray(size * size) { edge[it / size] * edge[it % size] }
}
