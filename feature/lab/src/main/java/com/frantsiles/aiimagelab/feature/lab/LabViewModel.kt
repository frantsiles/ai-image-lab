package com.frantsiles.aiimagelab.feature.lab

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frantsiles.aiimagelab.ai.orchestration.ObjectRemovalOrchestrator
import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.ToolError
import com.frantsiles.aiimagelab.core.ai.ToolRegistry
import com.frantsiles.aiimagelab.core.ai.ToolResult
import com.frantsiles.aiimagelab.core.ai.describe
import com.frantsiles.aiimagelab.core.ai.benchmark.BenchmarkConfig
import com.frantsiles.aiimagelab.core.ai.benchmark.BenchmarkRunner
import com.frantsiles.aiimagelab.core.ai.device.DeviceInfoProvider
import com.frantsiles.aiimagelab.core.image.DefaultDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class LabViewModel @Inject internal constructor(
    private val registry: ToolRegistry,
    private val orchestrator: ObjectRemovalOrchestrator,
    private val deviceInfoProvider: DeviceInfoProvider,
    private val runner: BenchmarkRunner,
    private val config: BenchmarkConfig,
    private val testImages: TestImageFactory,
    @param:DefaultDispatcher private val processingDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        LabUiState(
            device = deviceInfoProvider.current(),
            config = config,
            tools = registry.tools.map { it.toUi() },
            eraseChoices = orchestrator.choiceStats(),
        ),
    )
    val uiState: StateFlow<LabUiState> = _uiState.asStateFlow()

    fun onIntent(intent: LabIntent) {
        when (intent) {
            is LabIntent.RunBenchmark -> runBenchmark(intent.toolId)
            is LabIntent.RefreshDevice -> _uiState.update {
                it.copy(device = deviceInfoProvider.current(), eraseChoices = orchestrator.choiceStats())
            }
        }
    }

    /** Las mediciones van de una en una: correr dos a la vez falsearía los tiempos. */
    private fun runBenchmark(toolId: String) {
        if (_uiState.value.isRunning) return
        val tool = registry.find(toolId) ?: return
        setStatus(toolId, ToolStatus.Running)
        viewModelScope.launch {
            val status = withContext(processingDispatcher) { measure(tool, tool.benchmarkConfig(config)) }
            setStatus(toolId, status)
            _uiState.update { it.copy(device = deviceInfoProvider.current()) }
        }
    }

    private suspend fun measure(tool: ImageTool, config: BenchmarkConfig): ToolStatus {
        val size = config.inputSize
        val input = testImages.create(size)
        val mask = if (tool.requiresMask) testImages.createMask(size) else null
        return try {
            (tool.prepare() as? ToolResult.Failure)?.let { return ToolStatus.Failed(it.error.describe()) }
            var lastOutput: Bitmap? = null
            var failure: ToolError? = null
            val stats = runner.measure(config) {
                when (val result = tool.process(input, mask)) {
                    is ToolResult.Success -> lastOutput = result.value
                    is ToolResult.Failure -> failure = result.error
                }
            }
            failure?.let { ToolStatus.Failed(it.describe()) }
                ?: ToolStatus.Done(stats, checkNotNull(lastOutput).asImageBitmap())
        } catch (e: Exception) {
            ToolStatus.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            tool.release()
        }
    }

    private fun setStatus(toolId: String, status: ToolStatus) = _uiState.update { state ->
        state.copy(tools = state.tools.map { if (it.id == toolId) it.copy(status = status) else it })
    }

    private fun ImageTool.toUi() = ToolUi(
        id, displayName, description, backend, runtime,
        benchmark = benchmarkConfig(config).takeIf { it != config },
    )

}
