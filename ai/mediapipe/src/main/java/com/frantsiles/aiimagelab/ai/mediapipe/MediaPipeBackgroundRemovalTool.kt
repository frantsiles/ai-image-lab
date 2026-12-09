package com.frantsiles.aiimagelab.ai.mediapipe

import android.content.Context
import android.graphics.Bitmap
import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.ToolError
import com.frantsiles.aiimagelab.core.ai.ToolParams
import com.frantsiles.aiimagelab.core.ai.ToolResult
import com.frantsiles.aiimagelab.core.ai.ToolTask
import com.frantsiles.aiimagelab.core.image.AlphaMatte
import com.frantsiles.aiimagelab.core.image.ImageProcessor
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Quita el fondo con el Selfie Segmenter de MediaPipe. Se registra una instancia por backend
 * (CPU y GPU) para poder compararlas en el laboratorio.
 */
internal class MediaPipeBackgroundRemovalTool(
    private val context: Context,
    private val processor: ImageProcessor,
    private val config: BackgroundRemovalConfig,
    override val backend: InferenceBackend,
) : ImageTool {

    override val id = "background-removal.mediapipe.${backend.name.lowercase()}"
    override val displayName = "Quitar fondo (personas)"
    override val modelName = "Selfie Segmenter"
    override val description = "MediaPipe Selfie Segmenter. Deja a las personas y vuelve transparente el fondo."
    override val runtime = "MediaPipe ${BuildConfig.MEDIAPIPE_VERSION}"
    override val task = ToolTask.BACKGROUND_REMOVAL

    /**
     * Un hilo propio por herramienta: el delegado GPU queda atado al hilo que lo creó,
     * y así crear, inferir y cerrar siempre ocurren en el mismo hilo y en orden.
     */
    private val dispatcher = Executors.newSingleThreadExecutor { Thread(it, "mediapipe-$id") }
        .asCoroutineDispatcher()

    private var segmenter: ImageSegmenter? = null

    override suspend fun prepare(): ToolResult<Unit> = withContext(dispatcher) {
        if (segmenter != null) return@withContext ToolResult.Success(Unit)
        try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(config.modelAssetPath)
                .setDelegate(backend.toDelegate())
                .build()
            val options = ImageSegmenter.ImageSegmenterOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setOutputConfidenceMasks(true)
                .setOutputCategoryMask(false)
                .build()
            segmenter = ImageSegmenter.createFromOptions(context, options)
            ToolResult.Success(Unit)
        } catch (e: Exception) {
            val reason = e.message ?: e.javaClass.simpleName
            ToolResult.Failure(
                if (backend == InferenceBackend.CPU) ToolError.Failed(e)
                else ToolError.BackendUnavailable(backend, reason),
            )
        }
    }

    override suspend fun process(input: Bitmap, mask: Bitmap?, params: ToolParams): ToolResult<Bitmap> = withContext(dispatcher) {
        val current = segmenter
            ?: return@withContext ToolResult.Failure(ToolError.Failed(IllegalStateException("Falta llamar a prepare()")))
        try {
            // Se segmenta una copia reducida: el modelo trabaja a 256 px y una máscara a tamaño
            // completo solo gasta memoria. La máscara se escala al componer.
            val (modelWidth, modelHeight) = maskSize(input.width, input.height)
            val modelInput = if (modelWidth == input.width && modelHeight == input.height) input
            else Bitmap.createScaledBitmap(input, modelWidth, modelHeight, true)
            // Ojo: el MPImage NO se cierra. MPImage.close() recicla el Bitmap que envuelve, y aquí
            // puede ser la imagen del llamador (que el editor y el laboratorio siguen usando).
            val result = current.segment(BitmapImageBuilder(modelInput).build())
            if (modelInput !== input) modelInput.recycle()
            val masks = result.confidenceMasks().orElse(null).orEmpty()
            if (masks.isEmpty()) {
                return@withContext ToolResult.Failure(ToolError.Failed(IllegalStateException("El modelo no devolvió máscaras")))
            }
            // Con una sola máscara es la probabilidad de persona; con varias, la 0 es el fondo
            val isBackgroundMask = masks.size > 1
            val mask = masks.first()
            val confidences = ByteBufferExtractor.extract(mask).order(ByteOrder.nativeOrder()).asFloatBuffer()
            val alpha = AlphaMatte.toAlphaPixels(confidences, isBackgroundMask, config.lowConfidence, config.highConfidence)
            val output = processor.applyAlphaMask(input, alpha, mask.width, mask.height)
            masks.forEach { it.close() }
            ToolResult.Success(output)
        } catch (e: OutOfMemoryError) {
            ToolResult.Failure(ToolError.OutOfMemory)
        } catch (e: Exception) {
            ToolResult.Failure(ToolError.Failed(e))
        }
    }

    override suspend fun release() = withContext(dispatcher) {
        segmenter?.close()
        segmenter = null
    }

    /** Tamaño de la imagen que recibe el modelo, limitado a [BackgroundRemovalConfig.maxMaskDimension]. */
    private fun maskSize(width: Int, height: Int): Pair<Int, Int> {
        val longest = max(width, height)
        if (longest <= config.maxMaskDimension) return width to height
        val scale = config.maxMaskDimension.toFloat() / longest
        return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
    }

    private fun InferenceBackend.toDelegate(): Delegate = when (this) {
        InferenceBackend.CPU -> Delegate.CPU
        InferenceBackend.GPU -> Delegate.GPU
        InferenceBackend.NPU -> Delegate.NPU
    }
}
