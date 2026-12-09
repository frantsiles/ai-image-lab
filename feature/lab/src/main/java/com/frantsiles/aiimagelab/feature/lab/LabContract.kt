package com.frantsiles.aiimagelab.feature.lab

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import com.frantsiles.aiimagelab.ai.orchestration.ChoiceStats
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.benchmark.BenchmarkConfig
import com.frantsiles.aiimagelab.core.ai.benchmark.BenchmarkStats
import com.frantsiles.aiimagelab.core.ai.device.DeviceInfo

@Immutable
data class LabUiState(
    val device: DeviceInfo? = null,
    val config: BenchmarkConfig = BenchmarkConfig(),
    val tools: List<ToolUi> = emptyList(),
    /** Elecciones registradas al borrar objetos y cuántas coincidieron con la recomendación. */
    val eraseChoices: ChoiceStats? = null,
) {
    val isRunning: Boolean get() = tools.any { it.status is ToolStatus.Running }
}

@Immutable
data class ToolUi(
    val id: String,
    val name: String,
    val description: String,
    val backend: InferenceBackend,
    val runtime: String,
    /** Medición propia de la herramienta, o null si usa la general. */
    val benchmark: BenchmarkConfig? = null,
    val status: ToolStatus = ToolStatus.Idle,
)

sealed interface ToolStatus {
    data object Idle : ToolStatus
    data object Running : ToolStatus
    data class Done(val stats: BenchmarkStats, val preview: ImageBitmap) : ToolStatus
    data class Failed(val reason: String) : ToolStatus
}

sealed interface LabIntent {
    data class RunBenchmark(val toolId: String) : LabIntent
    data object RefreshDevice : LabIntent
}
