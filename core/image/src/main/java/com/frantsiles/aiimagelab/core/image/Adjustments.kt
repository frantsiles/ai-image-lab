package com.frantsiles.aiimagelab.core.image

/**
 * Ajustes de color no destructivos. Cada valor es neutro en su default.
 *
 * @property brightness desplazamiento de brillo en [-1, 1]; 0 no cambia nada.
 * @property contrast factor de contraste en [0, 2]; 1 no cambia nada.
 * @property saturation factor de saturación en [0, 2]; 0 = escala de grises, 1 no cambia nada.
 */
data class Adjustments(
    val brightness: Float = NEUTRAL_BRIGHTNESS,
    val contrast: Float = NEUTRAL_CONTRAST,
    val saturation: Float = NEUTRAL_SATURATION,
) {
    val isNeutral: Boolean
        get() = brightness == NEUTRAL_BRIGHTNESS && contrast == NEUTRAL_CONTRAST && saturation == NEUTRAL_SATURATION

    companion object {
        const val NEUTRAL_BRIGHTNESS = 0f
        const val NEUTRAL_CONTRAST = 1f
        const val NEUTRAL_SATURATION = 1f

        val BRIGHTNESS_RANGE = -1f..1f
        val CONTRAST_RANGE = 0f..2f
        val SATURATION_RANGE = 0f..2f
    }
}
