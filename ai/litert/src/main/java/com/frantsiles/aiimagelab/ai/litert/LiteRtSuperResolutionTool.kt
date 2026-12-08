package com.frantsiles.aiimagelab.ai.litert

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.ToolError
import com.frantsiles.aiimagelab.core.ai.ToolResult
import com.frantsiles.aiimagelab.core.ai.ToolTask
import com.frantsiles.aiimagelab.core.image.TilePlanner
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.Environment
import com.google.ai.edge.litert.TensorBuffer
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Superresolución ×4 con Real-ESRGAN General x4v3 sobre LiteRT (API CompiledModel).
 * El modelo tiene entrada fija de 128x128, así que la imagen se procesa por teselas solapadas.
 */
internal class LiteRtSuperResolutionTool(
    private val context: Context,
    private val config: SuperResolutionConfig,
    override val backend: InferenceBackend,
) : ImageTool {

    override val id = "super-resolution.real-esrgan.litert.${backend.name.lowercase()}"
    override val displayName = "Mejorar resolución ×${config.scale}"
    override val description = "Real-ESRGAN General x4v3. Multiplica por ${config.scale} el ancho y el alto " +
        "y reconstruye detalle. Acepta hasta ${config.maxInputDimension} px por lado."
    override val runtime = "LiteRT ${BuildConfig.LITERT_VERSION}"
    override val task = ToolTask.SUPER_RESOLUTION
    override val benchmarkInputSize = config.benchmarkInputSize

    /** Un hilo propio: el acelerador GPU queda atado al hilo que creó el modelo. */
    private val dispatcher = Executors.newSingleThreadExecutor { Thread(it, "litert-$id") }
        .asCoroutineDispatcher()

    private var session: Session? = null

    /** Recursos nativos de una carga del modelo; se crean y liberan juntos. */
    private class Session(
        val environment: Environment,
        val model: CompiledModel,
        val inputs: List<TensorBuffer>,
        val outputs: List<TensorBuffer>,
    ) {
        fun close() {
            inputs.forEach { it.close() }
            outputs.forEach { it.close() }
            model.close()
            environment.close()
        }
    }

    override suspend fun prepare(): ToolResult<Unit> = withContext(dispatcher) {
        if (session != null) return@withContext ToolResult.Success(Unit)
        var environment: Environment? = null
        try {
            environment = Environment.create()
            // Sin respaldo automático a CPU: si el GPU no puede, mejor saberlo que medir otra cosa
            val options = CompiledModel.Options(backend.toAccelerator()).disableAutoFallbackToCpu()
            val model = CompiledModel.create(context.assets, config.modelAssetPath, options, environment)
            session = Session(environment, model, model.createInputBuffers(), model.createOutputBuffers())
            ToolResult.Success(Unit)
        } catch (e: Exception) {
            environment?.close()
            ToolResult.Failure(
                if (backend == InferenceBackend.CPU) ToolError.Failed(e)
                else ToolError.BackendUnavailable(backend, e.message ?: e.javaClass.simpleName),
            )
        }
    }

    override suspend fun process(input: Bitmap): ToolResult<Bitmap> = withContext(dispatcher) {
        val current = session
            ?: return@withContext ToolResult.Failure(ToolError.Failed(IllegalStateException("Falta llamar a prepare()")))
        if (max(input.width, input.height) > config.maxInputDimension) {
            return@withContext ToolResult.Failure(ToolError.InputTooLarge(config.maxInputDimension))
        }
        try {
            ToolResult.Success(upscale(current, input))
        } catch (e: OutOfMemoryError) {
            ToolResult.Failure(ToolError.OutOfMemory)
        } catch (e: Exception) {
            ToolResult.Failure(ToolError.Failed(e))
        }
    }

    override suspend fun release() = withContext(dispatcher) {
        session?.close()
        session = null
    }

    private fun upscale(session: Session, input: Bitmap): Bitmap {
        val tile = config.tileSize
        val scale = config.scale
        val outTile = tile * scale
        val width = input.width
        val height = input.height

        val source = IntArray(width * height).also { input.getPixels(it, 0, width, 0, 0, width, height) }
        val output = Bitmap.createBitmap(width * scale, height * scale, Bitmap.Config.ARGB_8888)
        val tileInput = FloatArray(tile * tile * CHANNELS)
        val tileOutput = IntArray(outTile * outTile)
        var hasTransparency = false

        val columns = TilePlanner.axis(width, tile, config.tileOverlap)
        val rows = TilePlanner.axis(height, tile, config.tileOverlap)
        for (row in rows) {
            for (column in columns) {
                // Entrada NHWC float [0,1] RGB; fuera de la imagen se repite el borde
                var i = 0
                for (ty in 0 until tile) {
                    val sy = (row.start + ty).coerceIn(0, height - 1)
                    for (tx in 0 until tile) {
                        val sx = (column.start + tx).coerceIn(0, width - 1)
                        val pixel = source[sy * width + sx]
                        if (pixel ushr ALPHA_SHIFT != OPAQUE) hasTransparency = true
                        tileInput[i++] = ((pixel shr 16) and CHANNEL_MASK) / CHANNEL_MAX
                        tileInput[i++] = ((pixel shr 8) and CHANNEL_MASK) / CHANNEL_MAX
                        tileInput[i++] = (pixel and CHANNEL_MASK) / CHANNEL_MAX
                    }
                }
                session.inputs[0].writeFloat(tileInput)
                session.model.run(session.inputs, session.outputs)
                val result = session.outputs[0].readFloat()

                var o = 0
                for (p in tileOutput.indices) {
                    val r = toChannel(result[o++])
                    val g = toChannel(result[o++])
                    val b = toChannel(result[o++])
                    tileOutput[p] = (OPAQUE shl ALPHA_SHIFT) or (r shl 16) or (g shl 8) or b
                }
                // Solo se copia la zona que conserva esta tesela, ya escalada
                val keepX = column.keepFrom * scale
                val keepY = row.keepFrom * scale
                val offset = (keepY - row.start * scale) * outTile + (keepX - column.start * scale)
                output.setPixels(
                    tileOutput, offset, outTile,
                    keepX, keepY,
                    (column.keepTo - column.keepFrom) * scale,
                    (row.keepTo - row.keepFrom) * scale,
                )
            }
        }
        if (hasTransparency) restoreAlpha(input, output)
        return output
    }

    /**
     * El modelo solo trabaja con RGB. Si la imagen tenía transparencia (p. ej. tras quitar el fondo),
     * se recupera escalando el alfa original con filtrado bilineal.
     */
    private fun restoreAlpha(input: Bitmap, output: Bitmap) {
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        Canvas(output).drawBitmap(input, null, Rect(0, 0, output.width, output.height), paint)
    }

    private fun toChannel(value: Float): Int = (value * CHANNEL_MAX).roundToInt().coerceIn(0, CHANNEL_MASK)

    private fun InferenceBackend.toAccelerator(): Accelerator = when (this) {
        InferenceBackend.CPU -> Accelerator.CPU
        InferenceBackend.GPU -> Accelerator.GPU
        InferenceBackend.NPU -> Accelerator.NPU
    }

    private companion object {
        const val CHANNELS = 3
        const val CHANNEL_MASK = 0xFF
        const val CHANNEL_MAX = 255f
        const val ALPHA_SHIFT = 24
        const val OPAQUE = 0xFF
    }
}
