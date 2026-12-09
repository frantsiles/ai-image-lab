package com.frantsiles.aiimagelab.feature.lab

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frantsiles.aiimagelab.ai.orchestration.ChoiceStats
import com.frantsiles.aiimagelab.core.ai.device.DeviceInfo

private val PreviewSize = 72.dp

@Composable
fun LabRoute(
    onBack: () -> Unit,
    viewModel: LabViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LabScreen(state = state, onIntent = viewModel::onIntent, onBack = onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LabScreen(state: LabUiState, onIntent: (LabIntent) -> Unit, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lab_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.lab_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.device?.let { device -> item(key = "device") { DeviceCard(device) } }
            state.eraseChoices?.let { stats -> item(key = "erase-choices") { EraseChoicesCard(stats) } }
            item(key = "tools-header") {
                Column {
                    Text(stringResource(R.string.lab_tools), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(
                            R.string.lab_config,
                            state.config.measuredRuns,
                            state.config.warmupRuns,
                            state.config.inputSize,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (state.tools.isEmpty()) {
                item(key = "empty") { Text(stringResource(R.string.lab_no_tools)) }
            }
            items(state.tools, key = { it.id }) { tool ->
                ToolCard(tool, runEnabled = !state.isRunning) { onIntent(LabIntent.RunBenchmark(tool.id)) }
            }
        }
    }
}

@Composable
private fun DeviceCard(device: DeviceInfo) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.lab_device), style = MaterialTheme.typography.titleMedium)
            Text("${device.manufacturer} ${device.model}", style = MaterialTheme.typography.bodyLarge)
            InfoRow(R.string.lab_device_soc, "${device.socManufacturer} ${device.socModel}")
            InfoRow(R.string.lab_device_android, "${device.androidVersion} (API ${device.sdkInt})")
            InfoRow(R.string.lab_device_cpu, device.cpuCores.toString())
            InfoRow(R.string.lab_device_ram, "${device.totalRamMb} MB / ${device.availableRamMb} MB")
            InfoRow(R.string.lab_device_heap, "${device.largeHeapLimitMb} MB")
            InfoRow(R.string.lab_device_gles, device.glEsVersion)
        }
    }
}

/** Qué tan seguido la puntuación automática recomendó lo mismo que eligió el usuario. */
@Composable
private fun EraseChoicesCard(stats: ChoiceStats) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.lab_erase_title), style = MaterialTheme.typography.titleMedium)
            InfoRow(R.string.lab_erase_total, stats.total.toString())
            val agreement = stats.agreement
            InfoRow(
                R.string.lab_erase_agreement,
                if (agreement == null) stringResource(R.string.lab_erase_no_data)
                else stringResource(R.string.lab_erase_agreement_value, stats.agreed, stats.withRecommendation, (agreement * 100).toInt()),
            )
        }
    }
}

@Composable
private fun InfoRow(labelRes: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(labelRes), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ToolCard(tool: ToolUi, runEnabled: Boolean, onRun: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tool.name, style = MaterialTheme.typography.titleSmall)
            Text(tool.description, style = MaterialTheme.typography.bodySmall)
            tool.benchmark?.let {
                Text(
                    stringResource(R.string.lab_config, it.measuredRuns, it.warmupRuns, it.inputSize),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = {}, label = { Text(tool.backend.name) })
                AssistChip(onClick = {}, label = { Text(tool.runtime) })
            }
            when (val status = tool.status) {
                ToolStatus.Idle -> Unit
                ToolStatus.Running -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.lab_running), Modifier.padding(start = 8.dp))
                }
                is ToolStatus.Done -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(status.preview, stringResource(R.string.lab_preview_description), Modifier.size(PreviewSize))
                    Text(
                        stringResource(
                            R.string.lab_stats,
                            status.stats.averageMs,
                            status.stats.medianMs,
                            status.stats.minMs,
                            status.stats.maxMs,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                is ToolStatus.Failed -> Text(status.reason, color = MaterialTheme.colorScheme.error)
            }
            Button(onClick = onRun, enabled = runEnabled, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.lab_run))
            }
        }
    }
}
