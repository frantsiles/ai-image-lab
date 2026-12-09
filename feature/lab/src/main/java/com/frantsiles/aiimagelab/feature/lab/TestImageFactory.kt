package com.frantsiles.aiimagelab.feature.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import javax.inject.Inject

/**
 * Genera una imagen sintética reproducible para medir: así todas las corridas,
 * en cualquier teléfono, procesan exactamente la misma entrada.
 */
internal class TestImageFactory @Inject constructor() {

    fun create(size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val s = size.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        paint.shader = LinearGradient(0f, 0f, s, s, GRADIENT_COLORS, null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, s, s, paint)

        paint.shader = RadialGradient(s / 2, s / 2, s / 3, Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawCircle(s / 2, s / 2, s / 3, paint)
        return bitmap
    }

    /**
     * Máscara de prueba para herramientas que la requieren: un círculo centrado
     * cuyo diámetro es un tercio del lado (alfa 255 dentro, 0 fuera).
     */
    fun createMask(size: Int): Bitmap {
        val mask = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val s = size.toFloat()
        Canvas(mask).drawCircle(s / 2, s / 2, s / MASK_RADIUS_DIVISOR, Paint(Paint.ANTI_ALIAS_FLAG))
        return mask
    }

    private companion object {
        const val MASK_RADIUS_DIVISOR = 6f
        val GRADIENT_COLORS = intArrayOf(
            Color.rgb(0x1E, 0x3A, 0x8A),
            Color.rgb(0xDB, 0x27, 0x77),
            Color.rgb(0xF5, 0x9E, 0x0B),
        )
    }
}
