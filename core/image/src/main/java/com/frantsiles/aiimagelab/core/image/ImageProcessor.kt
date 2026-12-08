package com.frantsiles.aiimagelab.core.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import javax.inject.Inject

/**
 * Operaciones de edición sobre Bitmap. Todas devuelven un Bitmap nuevo y no modifican la entrada,
 * lo que permite guardar el anterior en el historial de deshacer.
 * Son operaciones bloqueantes: llamarlas fuera del hilo principal.
 */
class ImageProcessor @Inject constructor() {

    fun applyAdjustments(source: Bitmap, adjustments: Adjustments): Bitmap {
        if (adjustments.isNeutral) return source.copy(Bitmap.Config.ARGB_8888, true)
        val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(ColorMatrixFactory.create(adjustments)))
        }
        Canvas(output).drawBitmap(source, 0f, 0f, paint)
        return output
    }

    fun crop(source: Bitmap, rect: NormalizedRect): Bitmap {
        val b = rect.toPixelBounds(source.width, source.height)
        return Bitmap.createBitmap(source, b.x, b.y, b.width, b.height)
    }

    fun rotate(source: Bitmap, degrees: Float = QUARTER_TURN): Bitmap =
        transform(source, Matrix().apply { postRotate(degrees) })

    fun flipHorizontal(source: Bitmap): Bitmap =
        transform(source, Matrix().apply { postScale(-1f, 1f) })

    private fun transform(source: Bitmap, matrix: Matrix): Bitmap =
        Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)

    companion object {
        const val QUARTER_TURN = 90f
    }
}
