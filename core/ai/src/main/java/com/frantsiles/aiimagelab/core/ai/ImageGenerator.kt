package com.frantsiles.aiimagelab.core.ai

import android.graphics.Bitmap

/**
 * Contrato de un generador de imágenes a partir de texto. Es aparte de [ImageTool] porque no
 * recibe una imagen de entrada. Cada runtime/modelo/backend es una implementación distinta.
 *
 * Ciclo de vida: [prepare] verifica el modelo y el runtime, [generate] se llama N veces y
 * [release] libera lo que haya quedado cargado.
 */
interface ImageGenerator {
    /** Identificador estable, p. ej. "text-to-image.sdxs.mnn.cpu". */
    val id: String
    val displayName: String
    /** Nombre corto del modelo, p. ej. "SDXS-512". */
    val modelName: String
    /**
     * Versión de los pesos del mismo modelo, p. ej. "int8" o "fp16". Distingue generadores que
     * comparten modelo y backend.
     */
    val variant: String
    val backend: InferenceBackend
    /** Nombre del runtime para mostrar, p. ej. "MNN 3.6.2". */
    val runtime: String
    /** Lados de imagen cuadrada que acepta el modelo, de menor a mayor. */
    val sizes: List<Int>

    suspend fun prepare(): ToolResult<Unit>

    /** @param onStage se llama al empezar cada etapa, para mostrar el avance. */
    suspend fun generate(
        request: GenerationRequest,
        onStage: (GenerationStage) -> Unit = {},
    ): ToolResult<GeneratedImage>

    suspend fun release()
}

/**
 * @property seed la misma semilla con el mismo texto y tamaño da la misma imagen.
 * @property size lado de la imagen cuadrada; debe estar en [ImageGenerator.sizes].
 */
data class GenerationRequest(val prompt: String, val seed: Long, val size: Int)

/** Etapas de un modelo de difusión latente, en orden. */
enum class GenerationStage { ENCODING_TEXT, DENOISING, DECODING }

/** @property stageDurationsMs tiempo de cada etapa, incluida la carga de su modelo. */
data class GeneratedImage(
    val bitmap: Bitmap,
    val request: GenerationRequest,
    val stageDurationsMs: Map<GenerationStage, Long>,
) {
    val totalMs: Long get() = stageDurationsMs.values.sum()
}
