package com.frantsiles.aiimagelab.ai.litert

import android.content.Context
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.ToolError
import com.frantsiles.aiimagelab.core.ai.ToolResult
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.Environment
import com.google.ai.edge.litert.TensorBuffer
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/** De dónde se carga un modelo LiteRT. */
internal sealed interface ModelSource {
    /** Dentro del APK (lo descarga Gradle a los assets). */
    data class Asset(val path: String) : ModelSource
    /** Archivo en el teléfono, para modelos demasiado grandes para el APK. */
    data class File(val file: java.io.File) : ModelSource
}

/**
 * Ciclo de vida de un modelo LiteRT (CompiledModel) con entradas y salidas float.
 * Todo ocurre en un hilo propio: el acelerador GPU queda atado al hilo que creó el modelo.
 */
internal class LiteRtModelRunner(
    private val context: Context,
    private val source: ModelSource,
    private val backend: InferenceBackend,
    threadName: String,
) {
    private val dispatcher = Executors.newSingleThreadExecutor { Thread(it, threadName) }
        .asCoroutineDispatcher()

    private var session: Session? = null

    /** Modelo cargado con sus búferes. Solo se usa dentro de [withSession]. */
    class Session internal constructor(
        private val environment: Environment,
        private val model: CompiledModel,
        private val inputs: List<TensorBuffer>,
        private val outputs: List<TensorBuffer>,
    ) {
        /** Búferes por nombre de la firma; se crean la primera vez que se piden. */
        private val namedInputs = HashMap<String, TensorBuffer>()
        private val namedOutputs = HashMap<String, TensorBuffer>()

        /**
         * Escribe cada entrada en su tensor (en el orden de la firma del modelo), ejecuta
         * y devuelve el primer tensor de salida.
         */
        fun run(vararg input: FloatArray): FloatArray {
            require(input.size == inputs.size) { "El modelo espera ${inputs.size} entradas y recibió ${input.size}" }
            input.forEachIndexed { i, values -> inputs[i].writeFloat(values) }
            model.run(inputs, outputs)
            return outputs[0].readFloat()
        }

        /**
         * Para modelos con varias salidas: entradas y salidas por su nombre en la firma, así no
         * depende del orden en que LiteRT las lista (que puede ser alfabético: output_0, output_1, output_10…).
         */
        fun runNamed(input: Map<String, FloatArray>, outputNames: List<String>): Map<String, FloatArray> {
            val inputBuffers = input.mapValues { (name, values) ->
                namedInputs.getOrPut(name) { model.createInputBuffer(name) }.also { it.writeFloat(values) }
            }
            val outputBuffers = outputNames.associateWith { name ->
                namedOutputs.getOrPut(name) { model.createOutputBuffer(name) }
            }
            model.run(inputBuffers, outputBuffers)
            return outputBuffers.mapValues { (_, buffer) -> buffer.readFloat() }
        }

        internal fun close() {
            (inputs + outputs + namedInputs.values + namedOutputs.values).forEach { it.close() }
            model.close()
            environment.close()
        }
    }

    /** Carga el modelo si no está cargado. Sin respaldo automático a CPU: si el backend falla, se informa. */
    suspend fun prepare(): ToolResult<Unit> = withContext(dispatcher) {
        if (session != null) return@withContext ToolResult.Success(Unit)
        var environment: Environment? = null
        try {
            environment = Environment.create()
            val options = CompiledModel.Options(backend.toAccelerator()).disableAutoFallbackToCpu()
            val model = when (source) {
                is ModelSource.Asset -> CompiledModel.create(context.assets, source.path, options, environment)
                is ModelSource.File -> CompiledModel.create(source.file.path, options, environment)
            }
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

    /**
     * Ejecuta [block] en el hilo del modelo. Traduce los errores a [ToolError]:
     * las excepciones no salen de esta capa.
     */
    suspend fun <T> withSession(block: (Session) -> ToolResult<T>): ToolResult<T> = withContext(dispatcher) {
        val current = session
            ?: return@withContext ToolResult.Failure(ToolError.Failed(IllegalStateException("Falta llamar a prepare()")))
        try {
            block(current)
        } catch (e: OutOfMemoryError) {
            ToolResult.Failure(ToolError.OutOfMemory)
        } catch (e: Exception) {
            ToolResult.Failure(ToolError.Failed(e))
        }
    }

    suspend fun release() = withContext(dispatcher) {
        session?.close()
        session = null
    }

    private fun InferenceBackend.toAccelerator(): Accelerator = when (this) {
        InferenceBackend.CPU -> Accelerator.CPU
        InferenceBackend.GPU -> Accelerator.GPU
        InferenceBackend.NPU -> Accelerator.NPU
    }
}
