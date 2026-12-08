package com.frantsiles.aiimagelab.core.ai

import android.graphics.Bitmap

/** Dónde corre la inferencia. Permite comparar el mismo modelo en distintos backends. */
enum class InferenceBackend { CPU, GPU, NPU }

/** Qué hace la herramienta. El editor busca herramientas por tarea, no por id. */
enum class ToolTask {
    /** Herramientas sin IA que sirven como línea base de tiempos. */
    REFERENCE,
    /** Deja el fondo transparente; la salida tiene canal alfa. */
    BACKGROUND_REMOVAL,
    /** Aumenta la resolución (superresolución); la salida es más grande que la entrada. */
    SUPER_RESOLUTION,
}

/**
 * Contrato común de toda herramienta de IA (o de referencia) que transforma una imagen.
 * Cada runtime (LiteRT, MediaPipe, ONNX Runtime, MNN…) es una implementación distinta;
 * las pantallas solo conocen este contrato.
 *
 * Ciclo de vida: [prepare] carga el modelo (costoso, una vez), [process] se llama N veces
 * y [release] libera memoria nativa/GPU.
 */
interface ImageTool {
    /** Identificador estable, p. ej. "background-removal.mediapipe.gpu". */
    val id: String
    val displayName: String
    val description: String
    val backend: InferenceBackend
    val task: ToolTask
    /** Nombre del runtime para mostrar en el laboratorio, p. ej. "LiteRT 1.x". */
    val runtime: String

    /**
     * Lado de la imagen de prueba del laboratorio para esta herramienta, o null para usar el general.
     * Sirve para herramientas caras (p. ej. superresolución ×4) cuya medición a 1024 px tardaría minutos.
     */
    val benchmarkInputSize: Int? get() = null

    suspend fun prepare(): ToolResult<Unit>

    /** Procesa [input] sin modificarlo y devuelve una imagen nueva. */
    suspend fun process(input: Bitmap): ToolResult<Bitmap>

    suspend fun release()
}

sealed interface ToolError {
    /** El modelo no está en el dispositivo (ver models/README.md). */
    data class ModelNotFound(val modelName: String) : ToolError
    /** El backend pedido no está disponible en este equipo (p. ej. sin delegado GPU). */
    data class BackendUnavailable(val backend: InferenceBackend, val reason: String) : ToolError
    data object OutOfMemory : ToolError
    /** La entrada supera lo que la herramienta acepta (p. ej. la salida ×4 no cabría en memoria). */
    data class InputTooLarge(val maxInputDimension: Int) : ToolError
    data class Failed(val cause: Throwable) : ToolError
}

/** Descripción breve para mostrar al usuario o en el laboratorio. */
fun ToolError.describe(): String = when (this) {
    is ToolError.ModelNotFound -> "Modelo no encontrado: $modelName"
    is ToolError.BackendUnavailable -> "$backend no disponible: $reason"
    is ToolError.OutOfMemory -> "Sin memoria suficiente"
    is ToolError.InputTooLarge -> "la imagen supera $maxInputDimension px por lado; recórtala o redúcela primero"
    is ToolError.Failed -> cause.message ?: cause.javaClass.simpleName
}

sealed interface ToolResult<out T> {
    data class Success<T>(val value: T) : ToolResult<T>
    data class Failure(val error: ToolError) : ToolResult<Nothing>
}
