package com.frantsiles.aiimagelab.ai.mnn

import com.frantsiles.aiimagelab.core.ai.InferenceBackend

/** Una entrada de un modelo: valores y forma NCHW. */
internal class MnnInput private constructor(val name: String, val values: Any, val shape: IntArray) {
    companion object {
        fun floats(name: String, values: FloatArray, vararg shape: Int) = MnnInput(name, values, shape)
        fun ints(name: String, values: IntArray, vararg shape: Int) = MnnInput(name, values, shape)
    }
}

/**
 * Parámetros del runtime de MNN.
 *
 * @property winogradMemoryLevel 0 desactiva la convolución Winograd que reserva más memoria.
 *   En el Note 20 bajó la UNet de SDXS de 50 s a 8,5 s y el pico de 4,1 a 2,9 GB (ADR 0009).
 */
data class MnnRuntimeConfig(
    val cpuThreads: Int = 4,
    val winogradMemoryLevel: Int = 0,
)

/**
 * Runtime de MNN para un backend. No es seguro entre hilos: quien lo usa debe llamarlo siempre
 * desde el mismo hilo. Cada modelo se carga, se ejecuta y se libera en [run] para no dejar
 * cientos de MB ocupados entre generaciones.
 */
internal class MnnSession(backend: InferenceBackend, config: MnnRuntimeConfig, cachePath: String?) : AutoCloseable {

    private var runtime: Long = MnnNative.createRuntime(
        backend = backend.toForwardType(),
        threads = config.cpuThreads,
        precision = PRECISION_HIGH,
        memory = MEMORY_LOW,
        winogradLevel = config.winogradMemoryLevel,
        cachePath = cachePath.takeIf { backend == InferenceBackend.GPU },
    )

    /** Carga [path], lo ejecuta con [inputs] y devuelve la salida [outputName] como float. */
    fun run(path: String, outputName: String, vararg inputs: MnnInput): FloatArray {
        check(runtime != 0L) { "Sesión de MNN cerrada" }
        val module = MnnNative.loadModule(runtime, path, inputs.map { it.name }.toTypedArray(), outputName)
        try {
            return MnnNative.forward(
                module,
                inputs.map { it.values }.toTypedArray(),
                inputs.map { it.shape }.toTypedArray(),
            )
        } finally {
            MnnNative.releaseModule(module)
        }
    }

    override fun close() {
        if (runtime != 0L) {
            MnnNative.releaseRuntime(runtime)
            runtime = 0L
        }
    }

    private companion object {
        // Valores de MNNForwardType y BackendConfig (MNN/MNNForwardType.h)
        const val FORWARD_CPU = 0
        const val FORWARD_OPENCL = 3
        /** fp32: en fp16 la UNet de un paso da otra imagen (ver ficha del modelo). */
        const val PRECISION_HIGH = 1
        const val MEMORY_LOW = 2

        fun InferenceBackend.toForwardType(): Int = when (this) {
            InferenceBackend.CPU -> FORWARD_CPU
            InferenceBackend.GPU -> FORWARD_OPENCL
            InferenceBackend.NPU -> error("MNN no tiene backend NPU para este equipo")
        }
    }
}
