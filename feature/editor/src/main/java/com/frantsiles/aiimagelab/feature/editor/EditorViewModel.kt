package com.frantsiles.aiimagelab.feature.editor

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frantsiles.aiimagelab.core.image.Adjustments
import com.frantsiles.aiimagelab.core.image.DefaultDispatcher
import com.frantsiles.aiimagelab.core.image.ImageError
import com.frantsiles.aiimagelab.core.image.ImageProcessor
import com.frantsiles.aiimagelab.core.image.ImageRepository
import com.frantsiles.aiimagelab.core.image.ImageResult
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

@HiltViewModel
class EditorViewModel @Inject constructor(
    private val repository: ImageRepository,
    private val processor: ImageProcessor,
    private val config: EditorConfig,
    @param:DefaultDispatcher private val processingDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    /** Bitmap de trabajo. Vive aquí y no en el estado: la UI solo recibe un ImageBitmap. */
    private var current: Bitmap? = null
    private val history = ArrayDeque<Bitmap>()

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
            is EditorIntent.Undo -> undo()
            is EditorIntent.Save -> save()
            is EditorIntent.MessageShown -> _uiState.update { it.copy(message = null) }
        }
    }

    private fun open(uri: Uri) = runBusy {
        when (val result = repository.load(uri)) {
            is ImageResult.Success -> {
                history.clear()
                publish(result.value)
            }
            is ImageResult.Failure -> showError(result.error, EditorMessage.LoadFailed)
        }
    }

    /** Aplica una operación destructiva guardando el estado anterior para deshacer. */
    private fun edit(operation: (Bitmap) -> Bitmap) {
        val source = current ?: return
        runBusy {
            try {
                val result = withContext(processingDispatcher) { operation(source) }
                history.addLast(source)
                while (history.size > config.maxUndoSteps) history.removeFirst()
                publish(result)
            } catch (e: OutOfMemoryError) {
                _uiState.update { it.copy(message = EditorMessage.OutOfMemory) }
            }
        }
    }

    private fun undo() {
        val previous = history.removeLastOrNull() ?: return
        publish(previous)
    }

    private fun save() {
        val bitmap = current ?: return
        runBusy {
            val name = config.exportNamePrefix + LocalDateTime.now().format(EXPORT_TIMESTAMP)
            when (val result = repository.saveToGallery(bitmap, name)) {
                is ImageResult.Success -> _uiState.update { it.copy(message = EditorMessage.Saved) }
                is ImageResult.Failure -> showError(result.error, EditorMessage.SaveFailed)
            }
        }
    }

    private fun publish(bitmap: Bitmap) {
        current = bitmap
        _uiState.update {
            it.copy(
                image = bitmap.asImageBitmap(),
                canUndo = history.isNotEmpty(),
                mode = EditorMode.Idle,
                adjustments = Adjustments(),
                cropRect = NormalizedRect.FULL,
            )
        }
    }

    private fun resetMode() = _uiState.update {
        it.copy(mode = EditorMode.Idle, adjustments = Adjustments(), cropRect = NormalizedRect.FULL)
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
        val EXPORT_TIMESTAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    }
}
