package com.frantsiles.aiimagelab.core.image

/**
 * Rectángulo en coordenadas normalizadas [0, 1] relativas a la imagen.
 * Independiente de la resolución: la UI lo edita sobre la vista y el recorte real
 * lo traduce a píxeles con [toPixelBounds].
 */
data class NormalizedRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val isFull: Boolean get() = left == 0f && top == 0f && right == 1f && bottom == 1f

    /** Mueve un borde respetando los límites [0, 1] y un tamaño mínimo. */
    fun withEdges(
        left: Float = this.left,
        top: Float = this.top,
        right: Float = this.right,
        bottom: Float = this.bottom,
        minSize: Float = DEFAULT_MIN_SIZE,
    ): NormalizedRect {
        val l = left.coerceIn(0f, this.right - minSize)
        val t = top.coerceIn(0f, this.bottom - minSize)
        val r = right.coerceIn(l + minSize, 1f)
        val b = bottom.coerceIn(t + minSize, 1f)
        return NormalizedRect(l, t, r, b)
    }

    /** Desplaza el rectángulo completo sin salirse de la imagen. */
    fun offsetBy(dx: Float, dy: Float): NormalizedRect {
        val nx = (left + dx).coerceIn(0f, 1f - width)
        val ny = (top + dy).coerceIn(0f, 1f - height)
        return NormalizedRect(nx, ny, nx + width, ny + height)
    }

    /** Convierte a píxeles (left, top, width, height), siempre de al menos 1x1 y dentro de la imagen. */
    fun toPixelBounds(imageWidth: Int, imageHeight: Int): PixelBounds {
        val x = (left * imageWidth).toInt().coerceIn(0, imageWidth - 1)
        val y = (top * imageHeight).toInt().coerceIn(0, imageHeight - 1)
        val w = (width * imageWidth).toInt().coerceIn(1, imageWidth - x)
        val h = (height * imageHeight).toInt().coerceIn(1, imageHeight - y)
        return PixelBounds(x, y, w, h)
    }

    companion object {
        /** Tamaño mínimo del recorte como fracción de la imagen. */
        const val DEFAULT_MIN_SIZE = 0.05f
        val FULL = NormalizedRect()
    }
}

data class PixelBounds(val x: Int, val y: Int, val width: Int, val height: Int)
