package com.frantsiles.aiimagelab.ai.mediapipe

import android.content.Context
import android.graphics.Bitmap
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.MaskRefiner
import com.frantsiles.aiimagelab.core.ai.ToolError
import com.frantsiles.aiimagelab.core.ai.ToolResult
import com.frantsiles.aiimagelab.core.image.AlphaMatte
import com.frantsiles.aiimagelab.core.image.MaskStroke
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.tasks.components.containers.NormalizedKeypoint
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.interactivesegmenter.InteractiveSegmenter
import com.google.mediapipe.tasks.vision.interactivesegmenter.InteractiveSegmenterOptions
import com.google.mediapipe.tasks.vision.interactivesegmenter.Stroke
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Máscara inteligente con MagicTouch v2 (MediaPipe Interactive Segmenter). Los trazos del usuario se
 * pasan como pinceladas "positivas" sobre el objeto y el modelo devuelve su contorno.
 */
internal class MagicTouchMaskRefiner(
    private val context: Context,
    private val config: SmartMaskConfig,
    override val backend: InferenceBackend,
) : MaskRefiner {

    override val id = "mask.magic-touch.mediapipe.${backend.name.lowercase()}"
    override val displayName = "Ajustar al objeto (MagicTouch)"
    override val runtime = "MediaPipe ${BuildConfig.MEDIAPIPE_VERSION}"

    /** Hilo propio: el delegado GPU queda atado al hilo que lo creó. */
    private val dispatcher = Executors.newSingleThreadExecutor { Thread(it, "mediapipe-$id") }
        .asCoroutineDispatcher()

    private var segmenter: InteractiveSegmenter? = null

    /**
     * Última imagen pasada al modelo. setImage() corre el codificador (la parte cara); si se piden
     * varios ajustes sobre la misma foto, solo cambia el decodificador de trazos.
     */
    private var lastSource: Bitmap? = null
    private var lastSize: Pair<Int, Int>? = null

    override suspend fun prepare(): ToolResult<Unit> = withContext(dispatcher) {
        if (segmenter != null) return@withContext ToolResult.Success(Unit)
        try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(config.modelAssetPath)
                .setDelegate(if (backend == InferenceBackend.GPU) Delegate.GPU else Delegate.CPU)
                .build()
            val options = InteractiveSegmenterOptions.builder().setBaseOptions(baseOptions).build()
            segmenter = InteractiveSegmenter.createFromOptions(context, options)
            ToolResult.Success(Unit)
        } catch (e: Exception) {
            ToolResult.Failure(
                if (backend == InferenceBackend.CPU) ToolError.Failed(e)
                else ToolError.BackendUnavailable(backend, e.message ?: e.javaClass.simpleName),
            )
        }
    }

    override suspend fun refine(
        image: Bitmap,
        positive: List<MaskStroke>,
        negative: List<MaskStroke>,
    ): ToolResult<Bitmap> =
        withContext(dispatcher) {
            val current = segmenter
                ?: return@withContext ToolResult.Failure(ToolError.Failed(IllegalStateException("Falta llamar a prepare()")))
            val hints = positive.filter { it.points.isNotEmpty() }.map { it.toMediaPipe(Stroke.BrushMode.POSITIVE) } +
                negative.filter { it.points.isNotEmpty() }.map { it.toMediaPipe(Stroke.BrushMode.NEGATIVE) }
            if (positive.none { it.points.isNotEmpty() }) return@withContext ToolResult.Failure(ToolError.MaskRequired)
            try {
                ToolResult.Success(segment(current, image, hints))
            } catch (e: OutOfMemoryError) {
                ToolResult.Failure(ToolError.OutOfMemory)
            } catch (e: Exception) {
                ToolResult.Failure(ToolError.Failed(e))
            }
        }

    override suspend fun release() = withContext(dispatcher) {
        segmenter?.closeQuietly(javaClass.simpleName)
        segmenter = null
        lastSource = null
        lastSize = null
    }

    private fun segment(segmenter: InteractiveSegmenter, image: Bitmap, strokes: List<Stroke>): Bitmap {
        if (image !== lastSource || image.isRecycled) {
            val (width, height) = modelSize(image.width, image.height)
            val modelInput = if (width == image.width && height == image.height) image
            else Bitmap.createScaledBitmap(image, width, height, true)
            // El MPImage no se cierra: close() reciclaría el Bitmap que envuelve (ver ADR 0002)
            segmenter.setImage(BitmapImageBuilder(modelInput).build())
            if (modelInput !== image) modelInput.recycle()
            lastSource = image
            lastSize = width to height
        }
        val maskImage = segmenter.segment(strokes)

        val maskWidth = maskImage.width
        val maskHeight = maskImage.height
        val buffer = ByteBufferExtractor.extract(maskImage).order(ByteOrder.nativeOrder())
        val pixels = when (buffer.remaining()) {
            // Confianza float por píxel
            maskWidth * maskHeight * FLOAT_BYTES -> AlphaMatte.toAlphaPixels(
                buffer.asFloatBuffer(), invert = false, config.lowConfidence, config.highConfidence,
            )
            // Categoría por píxel: distinto de 0 = objeto
            maskWidth * maskHeight -> IntArray(maskWidth * maskHeight) { i ->
                if (buffer.get(i).toInt() != 0) OPAQUE_ALPHA else 0
            }
            else -> error("Formato de máscara inesperado: ${buffer.remaining()} bytes para ${maskWidth}x$maskHeight")
        }
        val small = Bitmap.createBitmap(pixels, maskWidth, maskHeight, Bitmap.Config.ARGB_8888)
        val full = Bitmap.createScaledBitmap(small, image.width, image.height, true)
        if (full !== small) small.recycle()
        return full
    }

    /** Pincelada con hasta [SmartMaskConfig.maxPointsPerStroke] puntos muestreados a lo largo del trazo. */
    private fun MaskStroke.toMediaPipe(mode: Stroke.BrushMode): Stroke {
        val step = max(1, points.size / config.maxPointsPerStroke)
        val sampled = points.filterIndexed { i, _ -> i % step == 0 }
        return Stroke.builder()
            .setBrushMode(mode)
            .setPoints(sampled.map { NormalizedKeypoint.create(it.x, it.y) })
            .setCompleted(true)
            .build()
    }

    private fun modelSize(width: Int, height: Int): Pair<Int, Int> {
        val longest = max(width, height)
        if (longest <= config.maxInputDimension) return width to height
        val scale = config.maxInputDimension.toFloat() / longest
        return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
    }

    private companion object {
        const val FLOAT_BYTES = 4
        const val OPAQUE_ALPHA = 0xFF shl 24
    }
}
