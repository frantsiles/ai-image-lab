package com.frantsiles.aiimagelab.core.image

/**
 * Construye la matriz de color 4x5 (formato de android.graphics.ColorMatrix y de Compose)
 * a partir de [Adjustments]. Es Kotlin puro: la misma matriz sirve para la vista previa
 * en Compose y para el render final sobre el Bitmap, así ambos coinciden.
 */
object ColorMatrixFactory {

    /** Coeficientes de luminancia Rec. 709, los mismos que usa ColorMatrix.setSaturation. */
    private const val LUMA_R = 0.2126f
    private const val LUMA_G = 0.7152f
    private const val LUMA_B = 0.0722f

    /** Rango de un canal de 8 bits: el brillo se expresa como fracción de este valor. */
    private const val CHANNEL_MAX = 255f
    private const val MATRIX_SIZE = 20

    fun create(adjustments: Adjustments): FloatArray {
        val s = adjustments.saturation
        val c = adjustments.contrast
        // El contraste pivota sobre el gris medio; el brillo se suma después
        val offset = (CHANNEL_MAX / 2f) * (1f - c) + adjustments.brightness * CHANNEL_MAX

        val invS = 1f - s
        val r = invS * LUMA_R
        val g = invS * LUMA_G
        val b = invS * LUMA_B

        // saturación primero y luego contraste: M = C · S
        return floatArrayOf(
            c * (r + s), c * g, c * b, 0f, offset,
            c * r, c * (g + s), c * b, 0f, offset,
            c * r, c * g, c * (b + s), 0f, offset,
            0f, 0f, 0f, 1f, 0f,
        ).also { check(it.size == MATRIX_SIZE) }
    }
}
