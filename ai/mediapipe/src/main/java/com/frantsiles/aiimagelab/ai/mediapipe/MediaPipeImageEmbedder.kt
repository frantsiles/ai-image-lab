package com.frantsiles.aiimagelab.ai.mediapipe

import android.content.Context
import android.graphics.Bitmap
import com.frantsiles.aiimagelab.core.ai.ImageEmbedder
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.ToolError
import com.frantsiles.aiimagelab.core.ai.ToolResult
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imageembedder.ImageEmbedder as MpImageEmbedder
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/** Embeddings de 1024 dimensiones con MobileNet-V3 Small (MediaPipe Image Embedder). */
internal class MediaPipeImageEmbedder(
    private val context: Context,
    private val modelAssetPath: String,
    override val backend: InferenceBackend,
) : ImageEmbedder {

    override val id = "embedder.mobilenet-v3-small.mediapipe.${backend.name.lowercase()}"
    override val displayName = "MobileNet-V3 Small (embeddings)"
    override val runtime = "MediaPipe ${BuildConfig.MEDIAPIPE_VERSION}"

    private val dispatcher = Executors.newSingleThreadExecutor { Thread(it, "mediapipe-$id") }
        .asCoroutineDispatcher()

    private var embedder: MpImageEmbedder? = null

    override suspend fun prepare(): ToolResult<Unit> = withContext(dispatcher) {
        if (embedder != null) return@withContext ToolResult.Success(Unit)
        try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(modelAssetPath)
                .setDelegate(if (backend == InferenceBackend.GPU) Delegate.GPU else Delegate.CPU)
                .build()
            val options = MpImageEmbedder.ImageEmbedderOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setL2Normalize(true)
                .setQuantize(false)
                .build()
            embedder = MpImageEmbedder.createFromOptions(context, options)
            ToolResult.Success(Unit)
        } catch (e: Exception) {
            ToolResult.Failure(
                if (backend == InferenceBackend.CPU) ToolError.Failed(e)
                else ToolError.BackendUnavailable(backend, e.message ?: e.javaClass.simpleName),
            )
        }
    }

    override suspend fun embed(image: Bitmap): ToolResult<FloatArray> = withContext(dispatcher) {
        val current = embedder
            ?: return@withContext ToolResult.Failure(ToolError.Failed(IllegalStateException("Falta llamar a prepare()")))
        try {
            // El MPImage no se cierra: close() reciclaría el Bitmap del llamador (ver ADR 0002)
            val result = current.embed(BitmapImageBuilder(image).build())
            val vector = result.embeddingResult().embeddings().first().floatEmbedding()
            ToolResult.Success(vector)
        } catch (e: Exception) {
            ToolResult.Failure(ToolError.Failed(e))
        }
    }

    override suspend fun release() = withContext(dispatcher) {
        embedder?.closeQuietly(javaClass.simpleName)
        embedder = null
    }
}
