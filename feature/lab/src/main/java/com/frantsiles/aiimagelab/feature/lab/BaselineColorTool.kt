package com.frantsiles.aiimagelab.feature.lab

import android.graphics.Bitmap
import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.ToolError
import com.frantsiles.aiimagelab.core.ai.ToolParams
import com.frantsiles.aiimagelab.core.ai.ToolResult
import com.frantsiles.aiimagelab.core.ai.ToolTask
import com.frantsiles.aiimagelab.core.image.Adjustments
import com.frantsiles.aiimagelab.core.image.ImageProcessor
import javax.inject.Inject

/**
 * Herramienta de referencia sin IA: aplica una matriz de color en CPU.
 * Sirve como línea base para comparar el costo de los modelos en cada teléfono.
 */
internal class BaselineColorTool @Inject constructor(
    private val processor: ImageProcessor,
) : ImageTool {
    override val id = "baseline.color-matrix.cpu"
    override val displayName = "Referencia: matriz de color"
    override val modelName = "Matriz de color"
    override val description = "Sin IA. Ajuste de color con Skia en CPU, para tener una línea base."
    override val backend = InferenceBackend.CPU
    override val task = ToolTask.REFERENCE
    override val runtime = "Android Canvas (Skia)"

    override suspend fun prepare(): ToolResult<Unit> = ToolResult.Success(Unit)

    override suspend fun process(input: Bitmap, mask: Bitmap?, params: ToolParams): ToolResult<Bitmap> = try {
        ToolResult.Success(processor.applyAdjustments(input, REFERENCE_ADJUSTMENTS))
    } catch (e: OutOfMemoryError) {
        ToolResult.Failure(ToolError.OutOfMemory)
    }

    override suspend fun release() = Unit

    private companion object {
        val REFERENCE_ADJUSTMENTS = Adjustments(brightness = 0.05f, contrast = 1.2f, saturation = 1.4f)
    }
}
