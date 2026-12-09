package com.frantsiles.aiimagelab.ai.mnn

/**
 * Funciones nativas de `libmnn_jni.so` (ver src/main/cpp). Usar solo a través de [MnnSession].
 * Los errores llegan como [IllegalStateException].
 */
internal object MnnNative {

    /** null si la biblioteca cargó; si no, el error (p. ej. en una ABI sin MNN compilado). */
    val loadError: Throwable? by lazy {
        try {
            System.loadLibrary("mnn_jni")
            null
        } catch (e: UnsatisfiedLinkError) {
            e
        }
    }

    external fun createRuntime(
        backend: Int,
        threads: Int,
        precision: Int,
        memory: Int,
        winogradLevel: Int,
        cachePath: String?,
    ): Long

    external fun releaseRuntime(handle: Long)

    external fun loadModule(runtime: Long, path: String, inputNames: Array<String>, outputName: String): Long

    external fun releaseModule(handle: Long)

    /** Cada entrada es FloatArray o IntArray, con su forma NCHW en [shapes]. */
    external fun forward(module: Long, inputs: Array<Any>, shapes: Array<IntArray>): FloatArray
}
