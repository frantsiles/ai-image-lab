package com.frantsiles.aiimagelab.core.ai

import android.graphics.Bitmap
import com.frantsiles.aiimagelab.core.ai.benchmark.BenchmarkConfig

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
    /** Borra lo marcado en la máscara y rellena el hueco (inpainting). Requiere máscara. */
    INPAINTING,
    /** Encuentra los rostros y los rehace con más detalle; el resto de la imagen no cambia. */
    FACE_RESTORATION,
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

    /** Nombre corto del modelo, para elegir entre varias herramientas de la misma tarea (p. ej. "LaMa"). */
    val modelName: String get() = displayName
    val backend: InferenceBackend
    val task: ToolTask
    /** Nombre del runtime para mostrar en el laboratorio, p. ej. "LiteRT 1.x". */
    val runtime: String

    /**
     * Medición del laboratorio para esta herramienta a partir de la general. Las herramientas caras
     * la ajustan (menos corridas, imagen más pequeña) para que medir no tarde minutos.
     */
    fun benchmarkConfig(default: BenchmarkConfig): BenchmarkConfig = default

    /** true si [process] necesita una máscara (p. ej. borrar objetos). */
    val requiresMask: Boolean get() = false

    suspend fun prepare(): ToolResult<Unit>

    /**
     * Procesa [input] sin modificarlo y devuelve una imagen nueva.
     *
     * @param mask del mismo tamaño que [input]; los píxeles con alfa > 0 marcan la zona a procesar.
     *   Solo la usan las herramientas con [requiresMask].
     * @param params ajustes por llamada (p. ej. cuánto contexto usar). Las herramientas ignoran los que
     *   no les aplican; sirven para que un orquestador genere variantes de un mismo modelo.
     */
    suspend fun process(input: Bitmap, mask: Bitmap? = null, params: ToolParams = ToolParams()): ToolResult<Bitmap>

    suspend fun release()
}

/**
 * Ajustes opcionales por llamada a [ImageTool.process]. null = usar el valor de la configuración de la herramienta.
 *
 * @property contextScale para inpainting: cuánto contexto tomar alrededor de la marca (2 = el doble de su tamaño).
 */
data class ToolParams(
    val contextScale: Float? = null,
)

sealed interface ToolError {
    /** El modelo no está en el dispositivo (ver models/README.md). */
    data class ModelNotFound(val modelName: String) : ToolError
    /** El backend pedido no está disponible en este equipo (p. ej. sin delegado GPU). */
    data class BackendUnavailable(val backend: InferenceBackend, val reason: String) : ToolError
    data object OutOfMemory : ToolError
    /** La entrada supera lo que la herramienta acepta (p. ej. la salida ×4 no cabría en memoria). */
    data class InputTooLarge(val maxInputDimension: Int) : ToolError
    /** La herramienta necesita una máscara y no se pasó, o está vacía. */
    data object MaskRequired : ToolError
    /** No había nada que procesar en la imagen (p. ej. ningún rostro). [what] va en plural: "rostros". */
    data class NothingDetected(val what: String) : ToolError
    data class Failed(val cause: Throwable) : ToolError
}

/** Descripción breve para mostrar al usuario o en el laboratorio. */
fun ToolError.describe(): String = when (this) {
    is ToolError.ModelNotFound -> "Modelo no encontrado: $modelName"
    is ToolError.BackendUnavailable -> "$backend no disponible: $reason"
    is ToolError.OutOfMemory -> "Sin memoria suficiente"
    is ToolError.MaskRequired -> "marca primero la zona a borrar"
    is ToolError.NothingDetected -> "no se encontraron $what en la imagen"
    is ToolError.InputTooLarge -> "la imagen supera $maxInputDimension px por lado; recórtala o redúcela primero"
    is ToolError.Failed -> cause.message ?: cause.javaClass.simpleName
}

sealed interface ToolResult<out T> {
    data class Success<T>(val value: T) : ToolResult<T>
    data class Failure(val error: ToolError) : ToolResult<Nothing>
}
