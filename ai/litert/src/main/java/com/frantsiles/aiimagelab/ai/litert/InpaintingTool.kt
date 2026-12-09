package com.frantsiles.aiimagelab.ai.litert

import android.content.Context
import android.graphics.Bitmap
import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.ToolError
import com.frantsiles.aiimagelab.core.ai.ToolParams
import com.frantsiles.aiimagelab.core.ai.ToolResult
import com.frantsiles.aiimagelab.core.ai.ToolTask
import com.frantsiles.aiimagelab.core.ai.benchmark.BenchmarkConfig
import com.frantsiles.aiimagelab.core.image.ImageProcessor
import com.frantsiles.aiimagelab.core.image.InpaintRegion
import com.frantsiles.aiimagelab.core.image.PixelRect
import kotlin.math.max

/**
 * Borra lo marcado y rellena el hueco con un [InpaintingModel] sobre LiteRT.
 *
 * Solo se procesa una zona alrededor de la marca ([InpaintRegion]): se escala al tamaño del modelo,
 * se rellena y el resultado se pega de vuelta únicamente donde estaba la marca, con un borde suave.
 * Fuera de ella la imagen conserva su resolución original.
 */
internal class InpaintingTool(
    context: Context,
    private val processor: ImageProcessor,
    private val config: InpaintingConfig,
    private val model: InpaintingModel,
    override val backend: InferenceBackend,
    /** true para modelos lentos: el laboratorio los mide con menos corridas. */
    private val slow: Boolean = false,
) : ImageTool {

    override val id = "inpainting.${model.key}.litert.${backend.name.lowercase()}"
    override val displayName = model.displayName
    override val modelName = model.shortName
    override val description = model.description
    override val runtime = "LiteRT ${BuildConfig.LITERT_VERSION}"
    override val task = ToolTask.INPAINTING
    override val requiresMask = true

    override fun benchmarkConfig(default: BenchmarkConfig) =
        if (slow) default.copy(warmupRuns = 1, measuredRuns = config.slowModelBenchmarkRuns) else default

    private val runner = LiteRtModelRunner(context, ModelSource.Asset(model.assetPath), backend, "litert-$id")

    override suspend fun prepare(): ToolResult<Unit> = runner.prepare()

    override suspend fun process(input: Bitmap, mask: Bitmap?, params: ToolParams): ToolResult<Bitmap> {
        if (mask == null || mask.width != input.width || mask.height != input.height) {
            return ToolResult.Failure(ToolError.MaskRequired)
        }
        val contextScale = params.contextScale ?: config.contextScale
        return runner.withSession { session -> inpaint(session, input, mask, contextScale) }
    }

    override suspend fun release() = runner.release()

    private fun inpaint(
        session: LiteRtModelRunner.Session,
        input: Bitmap,
        mask: Bitmap,
        contextScale: Float,
    ): ToolResult<Bitmap> {
        val maskPixels = IntArray(mask.width * mask.height)
            .also { mask.getPixels(it, 0, mask.width, 0, 0, mask.width, mask.height) }
        val bounds = InpaintRegion.maskBounds(maskPixels, mask.width, mask.height)
            ?: return ToolResult.Failure(ToolError.MaskRequired)
        val region = InpaintRegion.contextRect(
            bounds, input.width, input.height, contextScale, config.minContextSide,
        )

        val size = model.size
        val crop = input.region(region)
        val cropMask = mask.region(region)
        val modelImage = Bitmap.createScaledBitmap(crop, size, size, true)
        val modelMask = Bitmap.createScaledBitmap(cropMask, size, size, true)
        val imagePixels = IntArray(size * size).also { modelImage.getPixels(it, 0, size, 0, 0, size, size) }
        val maskAlpha = IntArray(size * size).also { modelMask.getPixels(it, 0, size, 0, 0, size, size) }
        val erase = FloatArray(size * size) { if ((maskAlpha[it] ushr ALPHA_SHIFT) >= config.maskThreshold) 1f else 0f }

        val output = session.run(*model.inputs(imagePixels, erase))
        // Fuera de la marca se conserva el píxel original; dentro, el del modelo
        val filled = IntArray(size * size) { i -> if (erase[i] == 0f) imagePixels[i] else model.outputPixel(output, i) }
        val generated = Bitmap.createBitmap(filled, size, size, Bitmap.Config.ARGB_8888)

        val patch = Bitmap.createScaledBitmap(generated, region.width, region.height, true)
        val feather = max(config.minFeatherRadius, max(region.width, region.height) * config.featherFraction)
        val result = processor.pasteMasked(input, patch, cropMask, region, feather)
        listOf(crop, cropMask, modelImage, modelMask, generated, patch).distinct()
            .filter { it !== input && it !== mask }
            .forEach { it.recycle() }
        return ToolResult.Success(result)
    }

    private fun Bitmap.region(rect: PixelRect): Bitmap =
        Bitmap.createBitmap(this, rect.left, rect.top, rect.width, rect.height)

    private companion object {
        const val ALPHA_SHIFT = 24
    }
}
