package com.frantsiles.aiimagelab.feature.editor

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.ToolTask
import com.frantsiles.aiimagelab.core.image.Adjustments
import com.frantsiles.aiimagelab.core.image.NormalizedRect

/** Herramienta activa en la barra inferior. */
enum class EditorMode { Idle, Adjust, Crop, Ai }

@Immutable
data class EditorUiState(
    val image: ImageBitmap? = null,
    val mode: EditorMode = EditorMode.Idle,
    /** Ajustes en vista previa; se aplican al Bitmap solo al confirmar. */
    val adjustments: Adjustments = Adjustments(),
    val cropRect: NormalizedRect = NormalizedRect.FULL,
    val isBusy: Boolean = false,
    val canUndo: Boolean = false,
    /** La imagen tiene fondo transparente: se muestra sobre un damero y se exporta como PNG. */
    val hasTransparency: Boolean = false,
    /** Tareas de IA con al menos una herramienta registrada, en el orden en que se muestran. */
    val aiTasks: List<ToolTask> = emptyList(),
    val message: EditorMessage? = null,
) {
    val hasImage: Boolean get() = image != null
}

/** Mensajes de un solo uso para la UI; el texto vive en strings.xml. */
sealed interface EditorMessage {
    data object Saved : EditorMessage
    data object LoadFailed : EditorMessage
    data object SaveFailed : EditorMessage
    data object OutOfMemory : EditorMessage
    data class AiTaskDone(val task: ToolTask, val durationMs: Long, val backend: InferenceBackend) : EditorMessage
    data class AiFailed(val reason: String) : EditorMessage
}

sealed interface EditorIntent {
    data class OpenImage(val uri: Uri) : EditorIntent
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
    data object Undo : EditorIntent
    data object Save : EditorIntent
    data object MessageShown : EditorIntent
}
