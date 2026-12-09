package com.frantsiles.aiimagelab.feature.editor

import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frantsiles.aiimagelab.ai.orchestration.CandidateEvent
import com.frantsiles.aiimagelab.ai.orchestration.EraseCandidate
import com.frantsiles.aiimagelab.ai.orchestration.ObjectRemovalOrchestrator
import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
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
import com.frantsiles.aiimagelab.core.image.NormalizedRect
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import kotlin.math.roundToInt
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/** Un estado de la imagen en el historial. */
private data class Frame(val bitmap: Bitmap, val hasTransparency: Boolean)

@HiltViewModel
class EditorViewModel @Inject constructor(
    private val repository: ImageRepository,
    private val processor: ImageProcessor,
    private val toolRegistry: ToolRegistry,
    private val orchestrator: ObjectRemovalOrchestrator,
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
            smartMaskAvailable = orchestrator.hasSmartMask,
        ),
    )
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    /** Imagen de trabajo. Vive aquí y no en el estado: la UI solo recibe un ImageBitmap. */
    private var current: Frame? = null
    private val history = ArrayDeque<Frame>()

    /** Máscara ajustada al objeto, a la resolución de la foto. */
    private var smartMask: Bitmap? = null

    /** Candidatos de borrado generados, en el orden del plan (null = pendiente o fallido). */
    private var candidates: MutableList<EraseCandidate?> = mutableListOf()
    private var candidatesJob: Job? = null
    /** Índice recomendado por la puntuación, cuando todos terminaron. */
    private var recommendedIndex: Int? = null
    /** El usuario tocó un candidato: la recomendación ya no cambia su selección. */
    private var userPicked = false
    private var previewJob: Job? = null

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
            is EditorIntent.CancelMode ->
                // Cancelar los candidatos vuelve al pincel, con los trazos y el ajuste intactos
                if (_uiState.value.mode == EditorMode.Candidates) closeCandidates() else resetMode()
            is EditorIntent.RotateRight -> edit { processor.rotate(it) }
            is EditorIntent.FlipHorizontal -> edit { processor.flipHorizontal(it) }
            is EditorIntent.RunAiTask -> when (intent.task) {
                // Borrar necesita que el usuario marque antes la zona
                ToolTask.INPAINTING -> _uiState.update { it.copy(mode = EditorMode.Erase) }
                else -> runAiTask(intent.task)
            }
            is EditorIntent.AddStroke -> {
                // Un trazo nuevo invalida el ajuste anterior
                clearSmartMask()
                _uiState.update { it.copy(strokes = it.strokes + intent.stroke) }
            }
            is EditorIntent.ForceBackend -> _uiState.update { it.copy(forcedBackend = intent.backend) }
            is EditorIntent.SelectEraseModel -> _uiState.update { it.copy(eraseModel = intent.model) }
            is EditorIntent.UndoStroke -> {
                clearSmartMask()
                _uiState.update { it.copy(strokes = it.strokes.dropLast(1)) }
            }
            is EditorIntent.ChangeBrushSize -> _uiState.update { it.copy(brushSize = intent.size) }
            is EditorIntent.ApplyErase -> applyErase()
            is EditorIntent.RefineMask -> refineMask()
            is EditorIntent.ClearSmartMask -> clearSmartMask()
            is EditorIntent.SetExplore -> _uiState.update { it.copy(exploreCandidates = intent.enabled) }
            is EditorIntent.SelectCandidate -> {
                userPicked = true
                selectCandidate(intent.index)
            }
            is EditorIntent.ApplyCandidate -> applyCandidate()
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
    private fun runAiTask(task: ToolTask, mask: Bitmap? = null) {
        val source = current ?: return
        val state = _uiState.value
        val forced = state.forcedBackend
        val model = state.eraseModel.takeIf { task == ToolTask.INPAINTING }
        val tools = toolsByTask[task].orEmpty()
            .filter { forced == null || it.backend == forced }
            .filter { model == null || it.modelName == model }
        runBusy {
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

    /** Backends a probar: el forzado por el usuario o el orden de preferencia de la configuración. */
    private fun backends(): List<InferenceBackend> =
        _uiState.value.forcedBackend?.let { listOf(it) } ?: config.backendPreference

    // ---------- Borrar objetos: máscara inteligente y candidatos ----------

    private fun refineMask() {
        val source = current ?: return
        val strokes = _uiState.value.strokes
        if (strokes.isEmpty()) return
        runBusy {
            when (val result = orchestrator.smartMask(source.bitmap, strokes, backends())) {
                is ToolResult.Success -> {
                    val refined = result.value
                    smartMask = refined.mask
                    _uiState.update {
                        it.copy(
                            smartMask = refined.mask.asImageBitmap(),
                            message = EditorMessage.MaskRefined(refined.hint, refined.iou),
                        )
                    }
                }
                is ToolResult.Failure -> _uiState.update {
                    it.copy(message = EditorMessage.AiFailed(result.error.describe()))
                }
            }
        }
    }

    private fun clearSmartMask() {
        smartMask = null
        _uiState.update { it.copy(smartMask = null) }
    }

    /** Usa la máscara ajustada si existe; si no, los trazos tal cual. */
    private suspend fun eraseMask(source: Frame): Bitmap? {
        smartMask?.let { return it }
        val strokes = _uiState.value.strokes
        if (strokes.isEmpty()) return null
        return withContext(processingDispatcher) {
            processor.rasterizeMask(source.bitmap.width, source.bitmap.height, strokes)
        }
    }

    private fun applyErase() {
        val source = current ?: return
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            val mask = eraseMask(source) ?: return@launch
            if (_uiState.value.exploreCandidates) startCandidates(source, mask) else runAiTask(ToolTask.INPAINTING, mask)
        }
    }

    private fun startCandidates(source: Frame, mask: Bitmap) {
        val plan = orchestrator.plan
        candidates = MutableList(plan.size) { null }
        recommendedIndex = null
        userPicked = false
        _uiState.update {
            it.copy(
                mode = EditorMode.Candidates,
                candidates = plan.map { spec -> CandidateUi(spec.label) },
                selectedCandidate = EditorUiState.NO_SELECTION,
                candidatePreview = null,
                candidatesTie = false,
                candidateProgress = 0 to plan.size,
                isBusy = true,
            )
        }
        candidatesJob = viewModelScope.launch {
            try {
                orchestrator.candidates(source.bitmap, mask, backends()).collect { event -> onCandidateEvent(event) }
            } finally {
                _uiState.update { it.copy(isBusy = false, candidateProgress = null) }
            }
        }
    }

    private suspend fun onCandidateEvent(event: CandidateEvent) {
        when (event) {
            is CandidateEvent.Started -> Unit
            is CandidateEvent.Ready -> {
                val candidate = event.candidate
                candidates[event.index] = candidate
                val thumbnail = withContext(processingDispatcher) { thumbnailOf(candidate.patch) }
                val score = candidate.score
                updateCandidate(event.index) {
                    it.copy(
                        thumbnail = thumbnail.asImageBitmap(),
                        durationMs = candidate.durationMs,
                        backend = candidate.backend,
                        score = score?.let { s -> (s.total * PERCENT).roundToInt() },
                        scoreDetail = score?.parts?.entries?.joinToString(" · ") { (metric, value) ->
                            "${metric.label} ${(value * PERCENT).roundToInt()}"
                        },
                    )
                }
                // El primero que termina se muestra de inmediato
                if (_uiState.value.selectedCandidate == EditorUiState.NO_SELECTION) selectCandidate(event.index)
            }
            is CandidateEvent.Failed -> updateCandidate(event.index) { it.copy(error = event.error.describe()) }
            is CandidateEvent.Duplicate -> {
                val original = _uiState.value.candidates.getOrNull(event.sameAs)?.label.orEmpty()
                updateCandidate(event.index) { it.copy(duplicateOf = original) }
            }
            is CandidateEvent.Ranked -> {
                recommendedIndex = event.recommended
                _uiState.update { state ->
                    state.copy(
                        candidates = state.candidates.mapIndexed { i, c -> c.copy(recommended = i == event.recommended) },
                        candidatesTie = event.tie,
                    )
                }
                // Si el usuario no eligió nada todavía, se le muestra la recomendada
                event.recommended?.let { if (!userPicked) selectCandidate(it) }
            }
        }
    }

    private fun updateCandidate(index: Int, change: (CandidateUi) -> CandidateUi) = _uiState.update { state ->
        val done = state.candidateProgress?.let { (finished, total) -> finished + 1 to total }
        state.copy(
            candidates = state.candidates.mapIndexed { i, c -> if (i == index) change(c) else c },
            candidateProgress = done,
        )
    }

    private fun selectCandidate(index: Int) {
        val source = current ?: return
        val candidate = candidates.getOrNull(index) ?: return
        _uiState.update { it.copy(selectedCandidate = index) }
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            val preview = orchestrator.compose(source.bitmap, candidate)
            _uiState.update { it.copy(candidatePreview = preview.asImageBitmap()) }
        }
    }

    private fun applyCandidate() {
        val source = current ?: return
        val index = _uiState.value.selectedCandidate
        val candidate = candidates.getOrNull(index) ?: return
        candidatesJob?.cancel()
        previewJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            try {
                val ready = candidates.filterNotNull()
                val recommended = recommendedIndex?.let { candidates.getOrNull(it) }?.let { ready.indexOf(it) }
                orchestrator.recordChoice(ready, ready.indexOf(candidate), recommended)
                val result = orchestrator.compose(source.bitmap, candidate)
                discardCandidates()
                commit(source, Frame(result, source.hasTransparency))
                _uiState.update {
                    it.copy(message = EditorMessage.AiTaskDone(ToolTask.INPAINTING, candidate.durationMs, candidate.backend))
                }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    /** Sale de la lista de candidatos y vuelve al pincel. */
    private fun closeCandidates() {
        candidatesJob?.cancel()
        previewJob?.cancel()
        discardCandidates()
        _uiState.update { it.copy(mode = EditorMode.Erase) }
    }

    private fun discardCandidates() {
        candidates.filterNotNull().forEach { it.patch.recycle() }
        candidates = mutableListOf()
        _uiState.update {
            it.copy(
                candidates = emptyList(),
                selectedCandidate = EditorUiState.NO_SELECTION,
                candidatePreview = null,
                candidateProgress = null,
            )
        }
    }

    private fun thumbnailOf(patch: Bitmap): Bitmap {
        val scale = THUMBNAIL_SIZE.toFloat() / maxOf(patch.width, patch.height)
        if (scale >= 1f) return patch
        return Bitmap.createScaledBitmap(
            patch,
            (patch.width * scale).toInt().coerceAtLeast(1),
            (patch.height * scale).toInt().coerceAtLeast(1),
            true,
        )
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
                smartMask = null,
            )
        }
        smartMask = null
    }

    private fun resetMode() {
        candidatesJob?.cancel()
        previewJob?.cancel()
        discardCandidates()
        smartMask = null
        _uiState.update {
            it.copy(
                mode = EditorMode.Idle,
                adjustments = Adjustments(),
                cropRect = NormalizedRect.FULL,
                strokes = emptyList(),
                smartMask = null,
            )
        }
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
        /** Lado máximo de las miniaturas de candidatos, en píxeles. */
        const val THUMBNAIL_SIZE = 320
        const val PERCENT = 100
        val EXPORT_TIMESTAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    }
}
