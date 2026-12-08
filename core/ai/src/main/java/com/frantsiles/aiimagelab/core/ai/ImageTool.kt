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
    data class Failed(val cause: Throwable) : ToolError
}

sealed interface ToolResult<out T> {
    data class Success<T>(val value: T) : ToolResult<T>
    data class Failure(val error: ToolError) : ToolResult<Nothing>
}
