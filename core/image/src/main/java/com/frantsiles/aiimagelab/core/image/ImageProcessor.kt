package com.frantsiles.aiimagelab.core.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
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

    /**
     * Recorta [source] con una máscara de transparencia. [alphaPixels] son píxeles ARGB donde solo
     * importa el alfa (ver [AlphaMatte]); la máscara se escala con filtrado bilineal al tamaño de la imagen.
     */
    fun applyAlphaMask(source: Bitmap, alphaPixels: IntArray, maskWidth: Int, maskHeight: Int): Bitmap {
        require(alphaPixels.size == maskWidth * maskHeight) { "La máscara no coincide con sus dimensiones" }
        val mask = Bitmap.createBitmap(alphaPixels, maskWidth, maskHeight, Bitmap.Config.ARGB_8888)
        val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawBitmap(source, 0f, 0f, null)
        // DST_IN conserva la imagen solo donde la máscara es opaca
        val maskPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        canvas.drawBitmap(mask, null, Rect(0, 0, source.width, source.height), maskPaint)
        mask.recycle()
        return output
    }

    private fun transform(source: Bitmap, matrix: Matrix): Bitmap =
        Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)

    companion object {
        const val QUARTER_TURN = 90f
    }
}
