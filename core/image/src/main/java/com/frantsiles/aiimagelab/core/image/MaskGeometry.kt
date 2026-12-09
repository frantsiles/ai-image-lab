package com.frantsiles.aiimagelab.core.image

/**
 * Medidas sobre máscaras en píxeles ARGB (solo importa el alfa). Kotlin puro para poder probarlo.
 * Se usan con máscaras reducidas (p. ej. 256 px), así que recorrer todos los píxeles es barato.
 */
object MaskGeometry {

    private const val ALPHA_SHIFT = 24
    private const val HALF_ALPHA = 128

    private fun IntArray.isOn(i: Int) = (this[i] ushr ALPHA_SHIFT) >= HALF_ALPHA

    /**
     * Intersección sobre unión (IoU) de dos máscaras del mismo tamaño: 1 = idénticas, 0 = sin solape.
     * Se usa para elegir el ajuste que más coincide con lo que pintó el usuario.
     */
    fun iou(a: IntArray, b: IntArray): Float {
        require(a.size == b.size) { "Las máscaras deben tener el mismo tamaño" }
        var intersection = 0
        var union = 0
        for (i in a.indices) {
            val inA = a.isOn(i)
            val inB = b.isOn(i)
            if (inA && inB) intersection++
            if (inA || inB) union++
        }
        return if (union == 0) 0f else intersection.toFloat() / union
    }

    /** Centro de masa de lo marcado, normalizado a [0, 1], o null si la máscara está vacía. */
    fun centroid(pixels: IntArray, width: Int, height: Int): NormalizedPoint? {
        require(pixels.size == width * height) { "La máscara no coincide con sus dimensiones" }
        var sumX = 0L
        var sumY = 0L
        var count = 0L
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (pixels.isOn(y * width + x)) {
                    sumX += x
                    sumY += y
                    count++
                }
            }
        }
        if (count == 0L) return null
        return NormalizedPoint((sumX.toFloat() / count + 0.5f) / width, (sumY.toFloat() / count + 0.5f) / height)
    }

    /**
     * Puntos sobre el contorno de un rectángulo que rodea [bounds] con [margin] de holgura, en
     * coordenadas normalizadas. Sirven como indicación "esto no es el objeto": lo que queda fuera
     * de la marca. Los puntos que caerían fuera de la imagen se descartan.
     *
     * @param margin holgura como fracción del tamaño de la imagen.
     * @param perSide puntos por lado.
     */
    fun ring(bounds: PixelRect, width: Int, height: Int, margin: Float, perSide: Int): List<NormalizedPoint> {
        require(perSide >= 2) { "Se necesitan al menos 2 puntos por lado" }
        val left = bounds.left.toFloat() / width - margin
        val top = bounds.top.toFloat() / height - margin
        val right = bounds.right.toFloat() / width + margin
        val bottom = bounds.bottom.toFloat() / height + margin
        val last = perSide - 1
        fun lerp(a: Float, b: Float, i: Int) = a + (b - a) * i / last
        val points = buildList {
            for (i in 0 until last) add(NormalizedPoint(lerp(left, right, i), top))
            for (i in 0 until last) add(NormalizedPoint(right, lerp(top, bottom, i)))
            for (i in 0 until last) add(NormalizedPoint(lerp(right, left, i), bottom))
            for (i in 0 until last) add(NormalizedPoint(left, lerp(bottom, top, i)))
        }
        return points.filter { it.x in 0f..1f && it.y in 0f..1f }
    }
}
