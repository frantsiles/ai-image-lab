package com.frantsiles.aiimagelab.core.image

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Rectángulo en píxeles; [right] y [bottom] son exclusivos. */
data class PixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/**
 * Calcula qué parte de la imagen se le pasa al modelo de inpainting. El modelo trabaja a una
 * resolución fija (512 px), así que no se reduce la foto entera: se recorta una zona cuadrada
 * alrededor de lo marcado, con margen de contexto, y solo esa zona se escala.
 * Así una foto de 4000 px conserva su resolución fuera de lo borrado.
 * Kotlin puro para poder probarlo en JVM.
 */
object InpaintRegion {

    /**
     * Caja que encierra los píxeles marcados de una máscara (alfa > 0), o null si no hay ninguno.
     *
     * @param pixels ARGB, fila por fila.
     */
    fun maskBounds(pixels: IntArray, width: Int, height: Int): PixelRect? {
        require(pixels.size == width * height) { "La máscara no coincide con sus dimensiones" }
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                if (pixels[row + x] ushr ALPHA_SHIFT != 0) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        return if (right < 0) null else PixelRect(left, top, right + 1, bottom + 1)
    }

    /**
     * Zona de contexto alrededor de [bounds]: un cuadrado de lado `max(ancho, alto) × contextScale`,
     * como mínimo [minSide], centrado en lo marcado y desplazado para quedar dentro de la imagen.
     * Si la imagen es más pequeña que el cuadrado en algún eje, se usa el eje completo.
     */
    fun contextRect(
        bounds: PixelRect,
        imageWidth: Int,
        imageHeight: Int,
        contextScale: Float,
        minSide: Int,
    ): PixelRect {
        require(contextScale >= 1f) { "contextScale debe ser al menos 1" }
        val side = max((max(bounds.width, bounds.height) * contextScale).roundToInt(), minSide)
        val centerX = (bounds.left + bounds.right) / 2
        val centerY = (bounds.top + bounds.bottom) / 2
        val (left, right) = axis(centerX, side, imageWidth)
        val (top, bottom) = axis(centerY, side, imageHeight)
        return PixelRect(left, top, right, bottom)
    }

    /** Agranda [bounds] [margin] píxeles por lado sin salirse de la imagen. */
    fun expand(bounds: PixelRect, margin: Int, imageWidth: Int, imageHeight: Int): PixelRect = PixelRect(
        (bounds.left - margin).coerceAtLeast(0),
        (bounds.top - margin).coerceAtLeast(0),
        (bounds.right + margin).coerceAtMost(imageWidth),
        (bounds.bottom + margin).coerceAtMost(imageHeight),
    )

    private fun axis(center: Int, side: Int, length: Int): Pair<Int, Int> {
        val size = min(side, length)
        val start = (center - size / 2).coerceIn(0, length - size)
        return start to start + size
    }

    private const val ALPHA_SHIFT = 24
}
