package com.frantsiles.aiimagelab.feature.editor

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.ToolTask
import com.frantsiles.aiimagelab.core.image.Adjustments
import com.frantsiles.aiimagelab.core.image.MaskStroke
import com.frantsiles.aiimagelab.core.image.NormalizedRect

/** Herramienta activa en la barra inferior. */
enum class EditorMode { Idle, Adjust, Crop, Ai, Erase, Candidates }

/** Con qué se compara la imagen actual cuando no hay una vista previa en curso. */
enum class CompareTarget { PREVIOUS, ORIGINAL }

@Immutable
data class EditorUiState(
    val image: ImageBitmap? = null,
    val mode: EditorMode = EditorMode.Idle,
    /** Ajustes en vista previa; se aplican al Bitmap solo al confirmar. */
    val adjustments: Adjustments = Adjustments(),
    val cropRect: NormalizedRect = NormalizedRect.FULL,
    /** Trazos del pincel de borrar, en coordenadas normalizadas. */
    val strokes: List<MaskStroke> = emptyList(),
    /** Grosor del pincel como fracción del ancho de la imagen. */
    val brushSize: Float = DEFAULT_BRUSH_SIZE,
    val isBusy: Boolean = false,
    val canUndo: Boolean = false,
    /** La imagen tiene fondo transparente: se muestra sobre un damero y se exporta como PNG. */
    val hasTransparency: Boolean = false,
    /** Tareas de IA con al menos una herramienta registrada, en el orden en que se muestran. */
    val aiTasks: List<ToolTask> = emptyList(),
    /** Backends disponibles entre las herramientas de IA, para elegir con cuál ejecutar. */
    val aiBackends: List<InferenceBackend> = emptyList(),
    /** Backend forzado por el usuario; null = automático (orden de preferencia de la config). */
    val forcedBackend: InferenceBackend? = null,
    /** Modelos disponibles para borrar objetos y el elegido (en modo de un solo resultado). */
    val eraseModels: List<String> = emptyList(),
    val eraseModel: String? = null,
    /** Hay un modelo para ajustar la marca al contorno del objeto. */
    val smartMaskAvailable: Boolean = false,
    /** Máscara ajustada al objeto, para mostrarla sobre la imagen; null si se usan los trazos tal cual. */
    val smartMask: ImageBitmap? = null,
    /** Generar varios candidatos y elegir, en vez de un solo resultado. */
    val exploreCandidates: Boolean = true,
    val candidates: List<CandidateUi> = emptyList(),
    val selectedCandidate: Int = NO_SELECTION,
    /** Foto con el candidato elegido aplicado, para previsualizarla. */
    val candidatePreview: ImageBitmap? = null,
    /** La puntuación no encontró una ganadora clara (los dos primeros casi empatan). */
    val candidatesTie: Boolean = false,
    /** Candidatos terminados (bien o con error) y total; null si no se está generando. */
    val candidateProgress: Pair<Int, Int>? = null,
    /** Divisor antes/después activo sobre la imagen. */
    val comparing: Boolean = false,
    val compareTarget: CompareTarget = CompareTarget.PREVIOUS,
    /** Imagen antes del último cambio; null si no hay historial. */
    val previousImage: ImageBitmap? = null,
    /** Imagen tal como se abrió; null si es la misma que se muestra. */
    val originalImage: ImageBitmap? = null,
    /** Fotos abiertas hace poco, la más reciente primero. */
    val recents: List<RecentUi> = emptyList(),
    val message: EditorMessage? = null,
) {
    val hasImage: Boolean get() = image != null

    /**
     * Imagen "antes" contra la que se puede comparar ahora, o null si no hay.
     * En una vista previa (ajustes o candidatos) es la imagen sin aplicar; si no, el paso anterior
     * o el original. Recortar y pintar la marca usan gestos sobre la imagen, así que no comparan.
     */
    val compareReference: ImageBitmap?
        get() {
            val current = image ?: return null
            val reference = when (mode) {
                EditorMode.Adjust -> current.takeUnless { adjustments.isNeutral }
                EditorMode.Candidates -> current.takeIf { candidatePreview != null }
                EditorMode.Idle, EditorMode.Ai -> when (compareTarget) {
                    CompareTarget.PREVIOUS -> previousImage
                    CompareTarget.ORIGINAL -> originalImage
                }
                EditorMode.Crop, EditorMode.Erase -> null
            } ?: return null
            // Tras recortar o rotar la forma cambia y un divisor no tiene sentido
            return reference.takeIf { sameAspect(it.width, it.height, current.width, current.height) }
        }

    /** La imagen "antes" que se dibuja con el divisor, solo si el usuario activó la comparación. */
    val compareBefore: ImageBitmap? get() = if (comparing) compareReference else null

    /** Hay más de una referencia posible: se ofrece elegir entre paso anterior y original. */
    val canChooseCompareTarget: Boolean
        get() = (mode == EditorMode.Idle || mode == EditorMode.Ai) &&
            previousImage != null && originalImage != null && previousImage !== originalImage

    companion object {
        const val NO_SELECTION = -1
        const val DEFAULT_BRUSH_SIZE = 0.05f
        val BRUSH_SIZE_RANGE = 0.01f..0.15f

        /** Diferencia relativa de proporción que se acepta como "misma forma" (redondeos al escalar). */
        const val ASPECT_TOLERANCE = 0.01f

        fun sameAspect(widthA: Int, heightA: Int, widthB: Int, heightB: Int): Boolean {
            if (widthA <= 0 || heightA <= 0 || widthB <= 0 || heightB <= 0) return false
            val a = widthA.toFloat() / heightA
            val b = widthB.toFloat() / heightB
            return kotlin.math.abs(a - b) / b <= ASPECT_TOLERANCE
        }
    }
}

/** Un candidato de borrado tal como se muestra en la lista. */
@Immutable
data class CandidateUi(
    val label: String,
    val thumbnail: ImageBitmap? = null,
    val durationMs: Long? = null,
    val backend: InferenceBackend? = null,
    val error: String? = null,
    /** Puntaje automático de 0 a 100. */
    val score: Int? = null,
    /** Detalle del puntaje por métrica, p. ej. "reaparición 72 · entorno 81 …". */
    val scoreDetail: String? = null,
    /** Es el de mayor puntaje. */
    val recommended: Boolean = false,
    /** Salió igual a otro candidato (su etiqueta); se descarta. */
    val duplicateOf: String? = null,
) {
    val isReady: Boolean get() = thumbnail != null
}

/** Una foto reciente; la miniatura llega después de la lista. */
@Immutable
data class RecentUi(val id: String, val thumbnail: ImageBitmap? = null)

/** Mensajes de un solo uso para la UI; el texto vive en strings.xml. */
sealed interface EditorMessage {
    data object Saved : EditorMessage
    data object LoadFailed : EditorMessage
    /** Llegaron varias fotos compartidas: se abrió la primera y el resto quedó en recientes. */
    data class SharedReceived(val count: Int) : EditorMessage
    data object SaveFailed : EditorMessage
    data object OutOfMemory : EditorMessage
    data class AiTaskDone(val task: ToolTask, val durationMs: Long, val backend: InferenceBackend) : EditorMessage
    data class AiFailed(val reason: String) : EditorMessage
    /** Ajuste al objeto listo: qué indicación ganó y cuánto coincide con lo pintado. */
    data class MaskRefined(val hint: String, val iou: Float) : EditorMessage
}

sealed interface EditorIntent {
    data class OpenImage(val uri: Uri) : EditorIntent
    data class OpenRecent(val id: String) : EditorIntent
    data class SetComparing(val enabled: Boolean) : EditorIntent
    data class SetCompareTarget(val target: CompareTarget) : EditorIntent
    data class RemoveRecent(val id: String) : EditorIntent
    data object ClearRecents : EditorIntent
    data class SetMode(val mode: EditorMode) : EditorIntent
    data class ChangeAdjustments(val adjustments: Adjustments) : EditorIntent
    data object ApplyAdjustments : EditorIntent
    data class ChangeCrop(val rect: NormalizedRect) : EditorIntent
    data object ApplyCrop : EditorIntent
    /** Sale del modo actual descartando la vista previa. */
    data object CancelMode : EditorIntent
    data object RotateRight : EditorIntent
    data object FlipHorizontal : EditorIntent
    data class RunAiTask(val task: ToolTask) : EditorIntent
    data class AddStroke(val stroke: MaskStroke) : EditorIntent
    data class ForceBackend(val backend: InferenceBackend?) : EditorIntent
    data class SelectEraseModel(val model: String) : EditorIntent
    data object UndoStroke : EditorIntent
    data class ChangeBrushSize(val size: Float) : EditorIntent
    /** Borra lo marcado con el pincel (inpainting). */
    data object ApplyErase : EditorIntent
    /** Ajusta los trazos al contorno del objeto (máscara inteligente). */
    data object RefineMask : EditorIntent
    data object ClearSmartMask : EditorIntent
    data class SetExplore(val enabled: Boolean) : EditorIntent
    data class SelectCandidate(val index: Int) : EditorIntent
    data object ApplyCandidate : EditorIntent
    data object Undo : EditorIntent
    data object Save : EditorIntent
    data object MessageShown : EditorIntent
}
