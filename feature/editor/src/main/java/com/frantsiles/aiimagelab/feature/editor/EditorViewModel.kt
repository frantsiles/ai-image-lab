package com.frantsiles.aiimagelab.feature.editor

import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.ToolError
import com.frantsiles.aiimagelab.core.ai.ToolRegistry
import com.frantsiles.aiimagelab.core.ai.ToolResult
import com.frantsiles.aiimagelab.core.ai.describe
import com.frantsiles.aiimagelab.core.ai.ToolTask
import com.frantsiles.aiimagelab.core.image.Adjustments
import com.frantsiles.aiimagelab.core.image.DefaultDispatcher
import com.frantsiles.aiimagelab.core.image.ExportFormat
import com.frantsiles.aiimagelab.core.image.ImageError
import com.frantsiles.aiimagelab.core.image.ImageProcessor
import com.frantsiles.aiimagelab.core.image.ImageRepository
import com.frantsiles.aiimagelab.core.image.ImageResult
import com.frantsiles.aiimagelab.core.image.MaskStroke
import com.frantsiles.aiimagelab.core.image.NormalizedRect
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/** Un estado de la imagen en el historial. */
private data class Frame(val bitmap: Bitmap, val hasTransparency: Boolean)

@HiltViewModel
class EditorViewModel @Inject constructor(
    private val repository: ImageRepository,
    private val processor: ImageProcessor,
    private val toolRegistry: ToolRegistry,
    private val config: EditorConfig,
    @param:DefaultDispatcher private val processingDispatcher: CoroutineDispatcher,
) : ViewModel() {

    /** Herramientas de IA por tarea, cada lista en el orden de preferencia de backend. */
    private val toolsByTask: Map<ToolTask, List<ImageTool>> = toolRegistry.tools
        .filter { it.task in AI_TASKS }
        .sortedBy { config.backendPreference.indexOf(it.backend).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
        .groupBy { it.task }

    private val _uiState = MutableStateFlow(
        EditorUiState(
            aiTasks = AI_TASKS.filter { it in toolsByTask },
            aiBackends = toolsByTask.values.flatten().map { it.backend }.distinct()
                .sortedBy { config.backendPreference.indexOf(it) },
            eraseModels = eraseModels(),
            eraseModel = eraseModels().firstOrNull(),
        ),
    )
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    /** Imagen de trabajo. Vive aquí y no en el estado: la UI solo recibe un ImageBitmap. */
    private var current: Frame? = null
    private val history = ArrayDeque<Frame>()

    fun onIntent(intent: EditorIntent) {
        when (intent) {
            is EditorIntent.OpenImage -> open(intent.uri)
            is EditorIntent.SetMode -> _uiState.update { it.copy(mode = intent.mode) }
            is EditorIntent.ChangeAdjustments -> _uiState.update { it.copy(adjustments = intent.adjustments) }
            is EditorIntent.ApplyAdjustments -> {
                val adjustments = _uiState.value.adjustments
                edit { processor.applyAdjustments(it, adjustments) }
            }
            is EditorIntent.ChangeCrop -> _uiState.update { it.copy(cropRect = intent.rect) }
            is EditorIntent.ApplyCrop -> {
                val rect = _uiState.value.cropRect
                if (rect.isFull) resetMode() else edit { processor.crop(it, rect) }
            }
            is EditorIntent.CancelMode -> resetMode()
            is EditorIntent.RotateRight -> edit { processor.rotate(it) }
            is EditorIntent.FlipHorizontal -> edit { processor.flipHorizontal(it) }
            is EditorIntent.RunAiTask -> when (intent.task) {
                // Borrar necesita que el usuario marque antes la zona
                ToolTask.INPAINTING -> _uiState.update { it.copy(mode = EditorMode.Erase) }
                else -> runAiTask(intent.task)
            }
            is EditorIntent.AddStroke -> _uiState.update { it.copy(strokes = it.strokes + intent.stroke) }
            is EditorIntent.ForceBackend -> _uiState.update { it.copy(forcedBackend = intent.backend) }
            is EditorIntent.SelectEraseModel -> _uiState.update { it.copy(eraseModel = intent.model) }
            is EditorIntent.UndoStroke -> _uiState.update { it.copy(strokes = it.strokes.dropLast(1)) }
            is EditorIntent.ChangeBrushSize -> _uiState.update { it.copy(brushSize = intent.size) }
            is EditorIntent.ApplyErase -> {
                val strokes = _uiState.value.strokes
                if (strokes.isNotEmpty()) runAiTask(ToolTask.INPAINTING, strokes)
            }
            is EditorIntent.Undo -> undo()
            is EditorIntent.Save -> save()
            is EditorIntent.MessageShown -> _uiState.update { it.copy(message = null) }
        }
    }

    private fun open(uri: Uri) = runBusy {
        when (val result = repository.load(uri)) {
            is ImageResult.Success -> {
                history.clear()
                publish(Frame(result.value, hasTransparency = false))
            }
            is ImageResult.Failure -> showError(result.error, EditorMessage.LoadFailed)
        }
    }

    /** Modelos de borrado en el orden de [EditorConfig.eraseModelPreference]. */
    private fun eraseModels(): List<String> =
        toolRegistry.tools.filter { it.task == ToolTask.INPAINTING }.map { it.modelName }.distinct()
            .sortedBy { config.eraseModelPreference.indexOf(it).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }

    /** Aplica una operación local (sin IA); conserva la transparencia que ya tuviera la imagen. */
    private fun edit(operation: (Bitmap) -> Bitmap) {
        val source = current ?: return
        runBusy {
            try {
                val result = withContext(processingDispatcher) { operation(source.bitmap) }
                commit(source, Frame(result, source.hasTransparency))
            } catch (e: OutOfMemoryError) {
                _uiState.update { it.copy(message = EditorMessage.OutOfMemory) }
            }
        }
    }

    /**
     * Prueba las herramientas de la tarea en orden de preferencia y usa la primera cuyo backend
     * esté disponible. Solo se mide [ImageTool.process]; la carga del modelo ocurre una vez.
     */
    private fun runAiTask(task: ToolTask, strokes: List<MaskStroke> = emptyList()) {
        val source = current ?: return
        val state = _uiState.value
        val forced = state.forcedBackend
        val model = state.eraseModel.takeIf { task == ToolTask.INPAINTING }
        val tools = toolsByTask[task].orEmpty()
            .filter { forced == null || it.backend == forced }
            .filter { model == null || it.modelName == model }
        runBusy {
            val mask = if (strokes.isEmpty()) null else withContext(processingDispatcher) {
                processor.rasterizeMask(source.bitmap.width, source.bitmap.height, strokes)
            }
            var lastError: ToolError? = null
            for (tool in tools) {
                val prepared = tool.prepare()
                if (prepared is ToolResult.Failure) {
                    lastError = prepared.error
                    if (prepared.error is ToolError.BackendUnavailable) continue else break
                }
                val start = SystemClock.elapsedRealtime()
                when (val result = tool.process(source.bitmap, mask)) {
                    is ToolResult.Success -> {
                        val transparent = task == ToolTask.BACKGROUND_REMOVAL || source.hasTransparency
                        commit(source, Frame(result.value, transparent))
                        val elapsed = SystemClock.elapsedRealtime() - start
                        _uiState.update { it.copy(message = EditorMessage.AiTaskDone(task, elapsed, tool.backend)) }
                        return@runBusy
                    }
                    is ToolResult.Failure -> {
                        lastError = result.error
                        break
                    }
                }
            }
            _uiState.update {
                it.copy(message = if (lastError is ToolError.OutOfMemory) EditorMessage.OutOfMemory
                else EditorMessage.AiFailed(lastError?.describe() ?: "Sin herramientas disponibles"))
            }
        }
    }

    private fun commit(previous: Frame, next: Frame) {
        history.addLast(previous)
        while (history.size > config.maxUndoSteps) history.removeFirst()
        publish(next)
    }

    private fun undo() {
        val previous = history.removeLastOrNull() ?: return
        publish(previous)
    }

    private fun save() {
        val frame = current ?: return
        runBusy {
            val name = config.exportNamePrefix + LocalDateTime.now().format(EXPORT_TIMESTAMP)
            val format = if (frame.hasTransparency) ExportFormat.PNG else ExportFormat.JPEG
            when (val result = repository.saveToGallery(frame.bitmap, name, format)) {
                is ImageResult.Success -> _uiState.update { it.copy(message = EditorMessage.Saved) }
                is ImageResult.Failure -> showError(result.error, EditorMessage.SaveFailed)
            }
        }
    }

    private fun publish(frame: Frame) {
        current = frame
        _uiState.update {
            it.copy(
                image = frame.bitmap.asImageBitmap(),
                hasTransparency = frame.hasTransparency,
                canUndo = history.isNotEmpty(),
                mode = EditorMode.Idle,
                adjustments = Adjustments(),
                cropRect = NormalizedRect.FULL,
                strokes = emptyList(),
            )
        }
    }

    private fun resetMode() = _uiState.update {
        it.copy(
            mode = EditorMode.Idle,
            adjustments = Adjustments(),
            cropRect = NormalizedRect.FULL,
            strokes = emptyList(),
        )
    }

    private fun showError(error: ImageError, fallback: EditorMessage) = _uiState.update {
        it.copy(message = if (error is ImageError.OutOfMemory) EditorMessage.OutOfMemory else fallback)
    }

    /** Ejecuta [block] marcando la UI como ocupada; ignora nuevas operaciones mientras tanto. */
    private fun runBusy(block: suspend () -> Unit) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }


    private companion object {
        /** Tareas de IA que ofrece el editor, en el orden en que se muestran. */
        val AI_TASKS = listOf(ToolTask.INPAINTING, ToolTask.BACKGROUND_REMOVAL, ToolTask.SUPER_RESOLUTION)
        val EXPORT_TIMESTAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    }
}
