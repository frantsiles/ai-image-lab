package com.frantsiles.aiimagelab.core.image

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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

    /**
     * Dibuja los trazos en una máscara del tamaño de la imagen: alfa 255 donde hay pincel, 0 en el resto.
     * Los bordes quedan suavizados (antialias), lo que evita cortes duros al componer.
     */
    fun rasterizeMask(width: Int, height: Int, strokes: List<MaskStroke>): Bitmap {
        val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(mask)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        strokes.filter { it.points.isNotEmpty() }.forEach { stroke ->
            val brush = stroke.width * width
            val first = stroke.points.first()
            if (stroke.points.size == 1) {
                paint.style = Paint.Style.FILL
                canvas.drawCircle(first.x * width, first.y * height, brush / 2, paint)
            } else {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = brush
                val path = Path().apply {
                    moveTo(first.x * width, first.y * height)
                    stroke.points.drop(1).forEach { lineTo(it.x * width, it.y * height) }
                }
                canvas.drawPath(path, paint)
            }
        }
        return mask
    }

    /**
     * Devuelve una copia de [base] con [patch] pegado en [region], pero solo donde [regionMask]
     * es opaca. [patch] y [regionMask] deben tener el tamaño de [region].
     *
     * @param featherRadius si es mayor que 0, la máscara se extiende hacia afuera con un degradado de
     *   este radio (en píxeles). Dentro de la marca el parche se pega entero; en el borde se mezcla con
     *   la imagen original, así no se nota el corte.
     */
    fun pasteMasked(
        base: Bitmap,
        patch: Bitmap,
        regionMask: Bitmap,
        region: PixelRect,
        featherRadius: Float = 0f,
    ): Bitmap {
        val output = base.copy(Bitmap.Config.ARGB_8888, true)
        val masked = patch.copy(Bitmap.Config.ARGB_8888, true)
        val maskLayer = Bitmap.createBitmap(region.width, region.height, Bitmap.Config.ARGB_8888)
        Canvas(maskLayer).apply {
            if (featherRadius > 0f) {
                val offset = IntArray(2)
                val blur = Paint().apply { maskFilter = BlurMaskFilter(featherRadius, BlurMaskFilter.Blur.NORMAL) }
                val blurred = regionMask.extractAlpha(blur, offset)
                drawBitmap(blurred, offset[0].toFloat(), offset[1].toFloat(), Paint())
                blurred.recycle()
            }
            // La máscara dura encima: dentro de la marca el alfa queda en 1
            drawBitmap(regionMask, 0f, 0f, null)
        }
        val maskPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        Canvas(masked).drawBitmap(maskLayer, 0f, 0f, maskPaint)
        maskLayer.recycle()
        Canvas(output).drawBitmap(masked, region.left.toFloat(), region.top.toFloat(), null)
        masked.recycle()
        return output
    }

    /**
     * Agranda la zona opaca de una máscara unos [radius] píxeles hacia afuera. Sirve para que el
     * borrado incluya el borde y la sombra del objeto, que las máscaras exactas suelen dejar fuera.
     */
    fun dilateMask(mask: Bitmap, radius: Float): Bitmap {
        val output = Bitmap.createBitmap(mask.width, mask.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        if (radius > 0f) {
            val offset = IntArray(2)
            val blur = Paint().apply { maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL) }
            val blurred = mask.extractAlpha(blur, offset)
            // El alfa del desenfoque se multiplica: todo lo que supera ~1/DILATE_ALPHA_GAIN queda opaco
            val gain = Paint().apply {
                colorFilter = ColorMatrixColorFilter(
                    ColorMatrix(
                        floatArrayOf(
                            0f, 0f, 0f, 0f, 0f,
                            0f, 0f, 0f, 0f, 0f,
                            0f, 0f, 0f, 0f, 0f,
                            0f, 0f, 0f, DILATE_ALPHA_GAIN, 0f,
                        ),
                    ),
                )
            }
            canvas.drawBitmap(blurred, offset[0].toFloat(), offset[1].toFloat(), gain)
            blurred.recycle()
        }
        canvas.drawBitmap(mask, 0f, 0f, null)
        return output
    }

    /** Máscara con lo que es opaco en [a] o en [b] (mismo tamaño). */
    fun unionMasks(a: Bitmap, b: Bitmap): Bitmap {
        val output = a.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(output).drawBitmap(b, 0f, 0f, null)
        return output
    }

    /** Máscara con lo que es opaco en [a] y también en [b] (mismo tamaño). */
    fun intersectMasks(a: Bitmap, b: Bitmap): Bitmap {
        val output = a.copy(Bitmap.Config.ARGB_8888, true)
        val paint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        Canvas(output).drawBitmap(b, 0f, 0f, paint)
        return output
    }

    /** Copia de [base] con [patch] dibujado en ([left], [top]), sin máscara. */
    fun pastePatch(base: Bitmap, patch: Bitmap, left: Int, top: Int): Bitmap {
        val output = base.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(output).drawBitmap(patch, left.toFloat(), top.toFloat(), null)
        return output
    }

    private fun transform(source: Bitmap, matrix: Matrix): Bitmap =
        Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)

    companion object {
        const val QUARTER_TURN = 90f

        /** Ganancia de alfa al dilatar: 8 hace opaco todo lo que tenga más de ~3 % de alfa tras desenfocar. */
        private const val DILATE_ALPHA_GAIN = 8f
    }
}
