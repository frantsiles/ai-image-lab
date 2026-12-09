package com.frantsiles.aiimagelab.feature.generate

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import com.frantsiles.aiimagelab.core.ai.GenerationStage
import com.frantsiles.aiimagelab.core.ai.InferenceBackend

@Immutable
data class GenerateUiState(
    val prompt: String = "",
    /** Semilla de la próxima imagen; con [randomSeed] se cambia sola antes de generar. */
    val seed: Long = 0,
    val randomSeed: Boolean = true,
    val sizes: List<Int> = emptyList(),
    val size: Int = 0,
    /** Versiones de los pesos del modelo, p. ej. int8 y fp16. */
    val variants: List<String> = emptyList(),
    val variant: String? = null,
    val backends: List<InferenceBackend> = emptyList(),
    val backend: InferenceBackend? = null,
    val modelName: String? = null,
    /** Etapa en curso; null si no se está generando. */
    val stage: GenerationStage? = null,
    val result: GeneratedUi? = null,
    /** El modelo no está en el teléfono: se muestra cómo copiarlo. */
    val modelMissing: Boolean = false,
    /** Ir al editor con la imagen ya entregada; la UI lo consume una vez. */
    val openEditor: Boolean = false,
    val message: GenerateMessage? = null,
) {
    val isGenerating: Boolean get() = stage != null
    val canGenerate: Boolean get() = !isGenerating && prompt.isNotBlank() && variant != null && backend != null
    val isBusy: Boolean get() = isGenerating
}

/** Resultado mostrado: la imagen y cómo se obtuvo. */
@Immutable
data class GeneratedUi(
    val image: ImageBitmap,
    val prompt: String,
    val seed: Long,
    val size: Int,
    val variant: String,
    val backend: InferenceBackend,
    val totalMs: Long,
    val stageMs: Map<GenerationStage, Long>,
)

sealed interface GenerateMessage {
    data object Saved : GenerateMessage
    data object SaveFailed : GenerateMessage
    data class Failed(val reason: String) : GenerateMessage
}

sealed interface GenerateIntent {
    data class ChangePrompt(val prompt: String) : GenerateIntent
    data class ChangeSeed(val seed: Long) : GenerateIntent
    data class SetRandomSeed(val enabled: Boolean) : GenerateIntent
    data object RollSeed : GenerateIntent
    data class SelectSize(val size: Int) : GenerateIntent
    data class SelectVariant(val variant: String) : GenerateIntent
    data class SelectBackend(val backend: InferenceBackend) : GenerateIntent
    data object Generate : GenerateIntent
    /** Misma descripción con otra semilla. */
    data object Variation : GenerateIntent
    data object Save : GenerateIntent
    data object Edit : GenerateIntent
    data object EditorOpened : GenerateIntent
    data object MessageShown : GenerateIntent
}
