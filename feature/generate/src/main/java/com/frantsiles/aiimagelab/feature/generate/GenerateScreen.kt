package com.frantsiles.aiimagelab.feature.generate

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frantsiles.aiimagelab.core.ai.GenerationStage
import java.util.Locale

/** Punto de entrada del feature: conecta el ViewModel con la UI sin estado. */
@Composable
fun GenerateRoute(
    onBack: () -> Unit,
    onOpenEditor: () -> Unit,
    viewModel: GenerateViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.openEditor) {
        if (state.openEditor) {
            viewModel.onIntent(GenerateIntent.EditorOpened)
            onOpenEditor()
        }
    }
    GenerateScreen(state = state, onIntent = viewModel::onIntent, onBack = onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GenerateScreen(
    state: GenerateUiState,
    onIntent: (GenerateIntent) -> Unit,
    onBack: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val messageText = state.message?.let { messageText(it) }
    LaunchedEffect(state.message) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            onIntent(GenerateIntent.MessageShown)
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.generate_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.generate_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.modelMissing) ModelMissingCard(state.modelName, state.variant)
            PromptField(state, onIntent)
            SeedRow(state, onIntent)
            OptionChips(
                label = stringResource(R.string.generate_size),
                options = state.sizes,
                selected = state.size,
                enabled = !state.isBusy,
                text = { "$it × $it" },
                onSelect = { onIntent(GenerateIntent.SelectSize(it)) },
            )
            if (state.variants.size > 1) {
                OptionChips(
                    label = stringResource(R.string.generate_variant),
                    options = state.variants,
                    selected = state.variant,
                    enabled = !state.isBusy,
                    text = { it },
                    onSelect = { onIntent(GenerateIntent.SelectVariant(it)) },
                )
            }
            if (state.backends.size > 1) {
                OptionChips(
                    label = stringResource(R.string.generate_backend),
                    options = state.backends,
                    selected = state.backend,
                    enabled = !state.isBusy,
                    text = { it.name },
                    onSelect = { onIntent(GenerateIntent.SelectBackend(it)) },
                )
            }
            Button(
                onClick = { onIntent(GenerateIntent.Generate) },
                enabled = state.canGenerate,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.generate_run)) }
            state.stage?.let { StageProgress(it) }
            state.result?.let { ResultCard(it, busy = state.isBusy, onIntent = onIntent) }
        }
    }
}

@Composable
private fun PromptField(state: GenerateUiState, onIntent: (GenerateIntent) -> Unit) {
    OutlinedTextField(
        value = state.prompt,
        onValueChange = { onIntent(GenerateIntent.ChangePrompt(it)) },
        label = { Text(stringResource(R.string.generate_prompt)) },
        placeholder = { Text(stringResource(R.string.generate_prompt_placeholder)) },
        supportingText = { Text(stringResource(R.string.generate_prompt_hint)) },
        minLines = 3,
        enabled = !state.isBusy,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SeedRow(state: GenerateUiState, onIntent: (GenerateIntent) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = state.seed.toString(),
            onValueChange = { text -> text.toLongOrNull()?.let { onIntent(GenerateIntent.ChangeSeed(it)) } },
            label = { Text(stringResource(R.string.generate_seed)) },
            singleLine = true,
            enabled = !state.isBusy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { onIntent(GenerateIntent.RollSeed) }, enabled = !state.isBusy) {
            Icon(Icons.Default.Casino, contentDescription = stringResource(R.string.generate_seed_roll))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Switch(
                checked = state.randomSeed,
                onCheckedChange = { onIntent(GenerateIntent.SetRandomSeed(it)) },
                enabled = !state.isBusy,
            )
            Text(stringResource(R.string.generate_seed_random), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun <T> OptionChips(
    label: String,
    options: List<T>,
    selected: T?,
    enabled: Boolean,
    text: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                enabled = enabled,
                label = { Text(text(option)) },
            )
        }
    }
}

@Composable
private fun StageProgress(stage: GenerationStage) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(stringResource(stage.labelRes()), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ResultCard(result: GeneratedUi, busy: Boolean, onIntent: (GenerateIntent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(
            bitmap = result.image,
            contentDescription = result.prompt,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)),
        )
        Text(
            stringResource(
                R.string.generate_info,
                result.variant,
                result.backend.name,
                seconds(result.totalMs),
                result.seed,
                result.size,
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(
                R.string.generate_stages,
                seconds(result.stageMs[GenerationStage.ENCODING_TEXT] ?: 0),
                seconds(result.stageMs[GenerationStage.DENOISING] ?: 0),
                seconds(result.stageMs[GenerationStage.DECODING] ?: 0),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { onIntent(GenerateIntent.Edit) }, enabled = !busy) {
                Text(stringResource(R.string.generate_edit))
            }
            OutlinedButton(onClick = { onIntent(GenerateIntent.Save) }, enabled = !busy) {
                Text(stringResource(R.string.generate_save))
            }
            OutlinedButton(onClick = { onIntent(GenerateIntent.Variation) }, enabled = !busy) {
                Text(stringResource(R.string.generate_variation))
            }
        }
    }
}

@Composable
private fun ModelMissingCard(modelName: String?, variant: String?) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.generate_model_missing, listOfNotNull(modelName, variant).joinToString(" ")),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(stringResource(R.string.generate_model_missing_hint), style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun GenerationStage.labelRes(): Int = when (this) {
    GenerationStage.ENCODING_TEXT -> R.string.generate_stage_text
    GenerationStage.DENOISING -> R.string.generate_stage_denoise
    GenerationStage.DECODING -> R.string.generate_stage_decode
}

private fun seconds(ms: Long): String = String.format(Locale.getDefault(), "%.1f", ms / MS_PER_SECOND)

private const val MS_PER_SECOND = 1000f

@Composable
private fun messageText(message: GenerateMessage): String = when (message) {
    GenerateMessage.Saved -> stringResource(R.string.generate_msg_saved)
    GenerateMessage.SaveFailed -> stringResource(R.string.generate_msg_save_failed)
    is GenerateMessage.Failed -> stringResource(R.string.generate_msg_failed, message.reason)
}
