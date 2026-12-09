package com.frantsiles.aiimagelab.ai.mnn

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.frantsiles.aiimagelab.core.ai.GeneratedImage
import com.frantsiles.aiimagelab.core.ai.GenerationRequest
import com.frantsiles.aiimagelab.core.ai.GenerationStage
import com.frantsiles.aiimagelab.core.ai.ImageGenerator
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.ToolError
import com.frantsiles.aiimagelab.core.ai.ToolResult
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

/**
 * Texto a imagen con SDXS-512 en un paso sobre MNN: CLIP → UNet (t = 999) → TAESD.
 *
 * Cada modelo se carga, se usa y se libera en su etapa: así el pico de memoria es el de la UNet sola
 * (~2,9 GB en CPU con fp16, ~1,2 GB con int8) y no queda nada ocupado entre generaciones.
 * Todo corre en un hilo propio, porque el runtime de MNN no es seguro entre hilos.
 */
internal class SdxsGenerator(
    private val context: Context,
    private val config: SdxsConfig,
    private val weights: SdxsVariant,
    override val backend: InferenceBackend,
) : ImageGenerator {

    override val id = "text-to-image.sdxs-${weights.name}.mnn.${backend.name.lowercase()}"
    override val displayName = "SDXS-512 DreamShaper"
    override val modelName = "SDXS-512"
    override val variant = weights.name
    override val runtime = "MNN ${BuildConfig.MNN_VERSION}"
    override val sizes = config.sizes

    private val dispatcher = Executors.newSingleThreadExecutor { Thread(it, "sdxs-${weights.name}-${backend.name.lowercase()}") }
        .asCoroutineDispatcher()

    private var session: MnnSession? = null
    private var tokenizer: ClipTokenizer? = null
    private val alphaBar by lazy { OneStepDiffusion.alphaBar(config.timestep, config.schedule) }

    private val modelDir: File? get() = context.getExternalFilesDir(null)?.let { File(it, weights.modelDir) }

    override suspend fun prepare(): ToolResult<Unit> = withContext(dispatcher) {
        if (session != null) return@withContext ToolResult.Success(Unit)
        val dir = modelDir
        if (dir == null || config.requiredFiles.any { !File(dir, it).isFile }) {
            return@withContext ToolResult.Failure(ToolError.ModelNotFound("$modelName $variant (${dir?.path ?: weights.modelDir})"))
        }
        MnnNative.loadError?.let {
            return@withContext ToolResult.Failure(ToolError.BackendUnavailable(backend, "MNN no está disponible: ${it.message}"))
        }
        try {
            tokenizer = ClipTokenizer(File(dir, config.mergesFile).readLines())
            val cache = File(context.cacheDir, config.openClCacheFile(weights)).also { it.parentFile?.mkdirs() }
            session = MnnSession(backend, config.runtime, cache.path)
            ToolResult.Success(Unit)
        } catch (e: IllegalStateException) {
            ToolResult.Failure(
                if (backend == InferenceBackend.CPU) ToolError.Failed(e)
                else ToolError.BackendUnavailable(backend, e.message ?: e.javaClass.simpleName),
            )
        } catch (e: Exception) {
            ToolResult.Failure(ToolError.Failed(e))
        }
    }

    override suspend fun generate(
        request: GenerationRequest,
        onStage: (GenerationStage) -> Unit,
    ): ToolResult<GeneratedImage> = withContext(dispatcher) {
        val current = session
        val tok = tokenizer
        val dir = modelDir
        if (current == null || tok == null || dir == null) {
            return@withContext ToolResult.Failure(ToolError.Failed(IllegalStateException("Llama a prepare() primero")))
        }
        require(request.size in config.sizes) { "Tamaño ${request.size} no soportado; usa uno de ${config.sizes}" }
        val durations = linkedMapOf<GenerationStage, Long>()
        fun <T> stage(stage: GenerationStage, block: () -> T): T {
            onStage(stage)
            val start = SystemClock.elapsedRealtime()
            return block().also { durations[stage] = SystemClock.elapsedRealtime() - start }
        }

        try {
            val ids = tok.encode(request.prompt)
            val text = stage(GenerationStage.ENCODING_TEXT) {
                current.run(
                    File(dir, config.textEncoderFile).path, "h",
                    MnnInput.ints("ids", ids, 1, config.textLength),
                )
            }
            val side = request.size / config.latentScale
            val latentSize = config.latentChannels * side * side
            val noise = OneStepDiffusion.noise(latentSize, request.seed)
            val latent = stage(GenerationStage.DENOISING) {
                val predictedNoise = current.run(
                    File(dir, config.unetFile).path, "y",
                    MnnInput.floats("x", noise, 1, config.latentChannels, side, side),
                    MnnInput.floats("t", floatArrayOf(config.timestep.toFloat()), 1),
                    MnnInput.floats("e", text, 1, config.textLength, config.textDim),
                )
                OneStepDiffusion.predictOriginal(noise, predictedNoise, alphaBar)
            }
            val bitmap = stage(GenerationStage.DECODING) {
                val planar = current.run(
                    File(dir, config.decoderFile).path, "img",
                    MnnInput.floats("z", latent, 1, config.latentChannels, side, side),
                )
                val pixels = OneStepDiffusion.planarToArgb(planar, request.size, request.size)
                Bitmap.createBitmap(request.size, request.size, Bitmap.Config.ARGB_8888).apply {
                    setPixels(pixels, 0, request.size, 0, 0, request.size, request.size)
                }
            }
            ToolResult.Success(GeneratedImage(bitmap, request, durations))
        } catch (e: OutOfMemoryError) {
            ToolResult.Failure(ToolError.OutOfMemory)
        } catch (e: Exception) {
            ToolResult.Failure(ToolError.Failed(e))
        }
    }

    override suspend fun release() = withContext(dispatcher) {
        session?.close()
        session = null
        tokenizer = null
    }
}
