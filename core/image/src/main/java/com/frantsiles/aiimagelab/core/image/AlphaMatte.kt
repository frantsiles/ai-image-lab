package com.frantsiles.aiimagelab.core.image

import java.nio.FloatBuffer
import kotlin.math.roundToInt

/**
 * Convierte la confianza de un modelo de segmentación (0..1 por píxel) en transparencia.
 * Kotlin puro para poder probarlo en JVM.
 */
object AlphaMatte {

    private const val ALPHA_MAX = 255
    private const val ALPHA_SHIFT = 24

    /**
     * Niveles de la tabla de conversión. La curva se evalúa una vez por nivel y no por píxel;
     * 1024 niveles dan un error máximo menor a 1 de 255 en alfa.
     */
    private const val LUT_LEVELS = 1024

    /**
     * Mapea la confianza a alfa con una curva suave entre [low] y [high]:
     * por debajo de [low] es transparente, por encima de [high] es opaco.
     * Un rango estrecho da bordes duros; uno amplio, bordes suaves pero con halo.
     */
    fun confidenceToAlpha(confidence: Float, low: Float, high: Float): Int {
        require(high > low) { "high debe ser mayor que low" }
        val t = ((confidence - low) / (high - low)).coerceIn(0f, 1f)
        val smooth = t * t * (3f - 2f * t)
        return (smooth * ALPHA_MAX).roundToInt()
    }

    /**
     * Genera píxeles ARGB con solo el canal alfa a partir de las confianzas.
     *
     * @param invert true cuando la máscara es de fondo (hay que quedarse con lo contrario).
     */
    fun toAlphaPixels(confidences: FloatBuffer, invert: Boolean, low: Float, high: Float): IntArray {
        val lastLevel = LUT_LEVELS - 1
        val lut = IntArray(LUT_LEVELS) { level ->
            val c = level.toFloat() / lastLevel
            confidenceToAlpha(if (invert) 1f - c else c, low, high) shl ALPHA_SHIFT
        }
        // Lectura en bloque: mucho más rápida que get() por elemento sobre un buffer directo
        val values = FloatArray(confidences.limit())
        confidences.duplicate().apply { rewind() }.get(values)
        return IntArray(values.size) { i ->
            lut[(values[i] * lastLevel + 0.5f).toInt().coerceIn(0, lastLevel)]
        }
    }
}
