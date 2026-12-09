package com.frantsiles.aiimagelab.feature.generate

import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frantsiles.aiimagelab.core.ai.GeneratedImage
import com.frantsiles.aiimagelab.core.ai.GenerationRequest
import com.frantsiles.aiimagelab.core.ai.ImageGenerator
import com.frantsiles.aiimagelab.core.ai.ToolError
import com.frantsiles.aiimagelab.core.ai.ToolResult
import com.frantsiles.aiimagelab.core.ai.describe
import com.frantsiles.aiimagelab.core.image.ExportFormat
import com.frantsiles.aiimagelab.core.image.ImageRepository
import com.frantsiles.aiimagelab.core.image.ImageResult
import com.frantsiles.aiimagelab.core.image.SharedImageInbox
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.random.Random

@HiltViewModel
class GenerateViewModel @Inject constructor(
    generators: Set<@JvmSuppressWildcards ImageGenerator>,
    private val repository: ImageRepository,
    private val inbox: SharedImageInbox,
    private val config: GenerateConfig,
) : ViewModel() {

    private val catalog = GeneratorCatalog(generators, config)

    private val _uiState = MutableStateFlow(initialState())
    val uiState: StateFlow<GenerateUiState> = _uiState.asStateFlow()

    /** Última imagen generada a resolución completa (la UI solo recibe un ImageBitmap). */
    private var last: GeneratedImage? = null

    /** Generador usado la última vez; se libera al pasar a otro para no tener dos runtimes abiertos. */
    private var active: ImageGenerator? = null

    fun onIntent(intent: GenerateIntent) {
        when (intent) {
            is GenerateIntent.ChangePrompt -> _uiState.update { it.copy(prompt = intent.prompt) }
            is GenerateIntent.ChangeSeed -> _uiState.update { it.copy(seed = intent.seed, randomSeed = false) }
            is GenerateIntent.SetRandomSeed -> _uiState.update { it.copy(randomSeed = intent.enabled) }
            is GenerateIntent.RollSeed -> _uiState.update { it.copy(seed = newSeed()) }
            is GenerateIntent.SelectSize -> _uiState.update { it.copy(size = intent.size) }
            is GenerateIntent.SelectVariant -> selectVariant(intent.variant)
            is GenerateIntent.SelectBackend -> _uiState.update { it.copy(backend = intent.backend, modelMissing = false) }
            is GenerateIntent.Generate -> generate(rollSeed = _uiState.value.randomSeed)
            is GenerateIntent.Variation -> generate(rollSeed = true)
            is GenerateIntent.Save -> save()
            is GenerateIntent.Edit -> edit()
            is GenerateIntent.EditorOpened -> _uiState.update { it.copy(openEditor = false) }
            is GenerateIntent.MessageShown -> _uiState.update { it.copy(message = null) }
        }
    }

    private fun initialState(): GenerateUiState {
        val first = catalog.default
        val sizes = first?.sizes.orEmpty()
        return GenerateUiState(
            seed = newSeed(),
            sizes = sizes,
            size = (if (config.preferLargestSize) sizes.lastOrNull() else sizes.firstOrNull()) ?: 0,
            variants = catalog.variants,
            variant = first?.variant,
            backends = catalog.backends(first?.variant),
            backend = first?.backend,
            modelName = first?.modelName,
        )
    }

    private fun selectVariant(variant: String) = _uiState.update {
        it.copy(
            variant = variant,
            backends = catalog.backends(variant),
            backend = catalog.backendFor(variant, it.backend),
            modelMissing = false,
        )
    }

    private fun generate(rollSeed: Boolean) {
        val state = _uiState.value
        if (state.isGenerating || state.prompt.isBlank()) return
        val generator = catalog.find(state.variant, state.backend) ?: return
        val seed = if (rollSeed) newSeed() else state.seed
        _uiState.update { it.copy(seed = seed, stage = it.stage ?: FIRST_STAGE, modelMissing = false) }
        viewModelScope.launch {
            try {
                active?.takeIf { it !== generator }?.release()
                active = generator
                val prepared = generator.prepare()
                if (prepared is ToolResult.Failure) {
                    onFailure(prepared.error)
                    return@launch
                }
                val request = GenerationRequest(state.prompt.trim(), seed, state.size)
                val result = generator.generate(request) { stage -> _uiState.update { it.copy(stage = stage) } }
                when (result) {
                    is ToolResult.Success -> show(result.value, generator)
                    is ToolResult.Failure -> onFailure(result.error)
                }
            } finally {
                _uiState.update { it.copy(stage = null) }
            }
        }
    }

    private fun show(image: GeneratedImage, generator: ImageGenerator) {
        last = image
        _uiState.update {
            it.copy(
                result = GeneratedUi(
                    image = image.bitmap.asImageBitmap(),
                    prompt = image.request.prompt,
                    seed = image.request.seed,
                    size = image.request.size,
                    variant = generator.variant,
                    backend = generator.backend,
                    totalMs = image.totalMs,
                    stageMs = image.stageDurationsMs,
                ),
            )
        }
    }

    private fun onFailure(error: ToolError) = _uiState.update {
        if (error is ToolError.ModelNotFound) it.copy(modelMissing = true)
        else it.copy(message = GenerateMessage.Failed(error.describe()))
    }

    private fun save() {
        val image = last ?: return
        viewModelScope.launch {
            val name = config.exportNamePrefix + LocalDateTime.now().format(EXPORT_TIMESTAMP)
            val message = when (repository.saveToGallery(image.bitmap, name, ExportFormat.PNG)) {
                is ImageResult.Success -> GenerateMessage.Saved
                is ImageResult.Failure -> GenerateMessage.SaveFailed
            }
            _uiState.update { it.copy(message = message) }
        }
    }

    /** Deja la imagen en la bandeja de entrada del editor, que la abre y la suma a recientes. */
    private fun edit() {
        val image = last ?: return
        viewModelScope.launch {
            val name = "generated_" + LocalDateTime.now().format(EXPORT_TIMESTAMP)
            when (val saved = repository.saveTemporary(image.bitmap, name)) {
                is ImageResult.Success -> {
                    inbox.offer(listOf(saved.value))
                    _uiState.update { it.copy(openEditor = true) }
                }
                is ImageResult.Failure -> _uiState.update { it.copy(message = GenerateMessage.SaveFailed) }
            }
        }
    }

    private fun newSeed(): Long = Random.nextLong(0, MAX_SEED)

    private companion object {
        val FIRST_STAGE = com.frantsiles.aiimagelab.core.ai.GenerationStage.ENCODING_TEXT
        /** Semillas cortas: fáciles de anotar para repetir una imagen. */
        const val MAX_SEED = 1_000_000_000L
        val EXPORT_TIMESTAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    }
}
