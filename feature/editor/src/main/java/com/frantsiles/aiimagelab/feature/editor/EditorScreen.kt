package com.frantsiles.aiimagelab.feature.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.ToolTask
import com.frantsiles.aiimagelab.core.image.Adjustments
import com.frantsiles.aiimagelab.core.image.MaskStroke
import com.frantsiles.aiimagelab.core.image.ColorMatrixFactory
import com.frantsiles.aiimagelab.core.image.NormalizedRect
import kotlin.math.min

/** Punto de entrada del feature: conecta el ViewModel con la UI sin estado. */
@Composable
fun EditorRoute(
    onOpenLab: () -> Unit,
    onOpenGenerate: () -> Unit,
    viewModel: EditorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    EditorScreen(state = state, onIntent = viewModel::onIntent, onOpenLab = onOpenLab, onOpenGenerate = onOpenGenerate)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorScreen(
    state: EditorUiState,
    onIntent: (EditorIntent) -> Unit,
    onOpenLab: () -> Unit,
    onOpenGenerate: () -> Unit,
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { onIntent(EditorIntent.OpenImage(it)) }
    }
    val openPicker = {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    var showRecents by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val messageText = state.message?.let { messageText(it) }
    LaunchedEffect(state.message) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            onIntent(EditorIntent.MessageShown)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.editor_title)) },
                actions = {
                    ToolbarIcon(Icons.Default.AddPhotoAlternate, R.string.editor_open, !state.isBusy, openPicker)
                    ToolbarIcon(Icons.Default.Brush, R.string.editor_generate, !state.isBusy, onOpenGenerate)
                    if (state.hasImage && state.recents.isNotEmpty()) {
                        ToolbarIcon(Icons.Default.History, R.string.editor_recents, !state.isBusy) {
                            showRecents = true
                        }
                    }
                    if (state.hasImage) {
                        CompareToggle(
                            checked = state.comparing,
                            enabled = state.compareReference != null || state.comparing,
                            onCheckedChange = { onIntent(EditorIntent.SetComparing(it)) },
                        )
                    }
                    ToolbarIcon(Icons.AutoMirrored.Filled.Undo, R.string.editor_undo, state.canUndo && !state.isBusy) {
                        onIntent(EditorIntent.Undo)
                    }
                    ToolbarIcon(Icons.Default.Save, R.string.editor_save, state.hasImage && !state.isBusy) {
                        onIntent(EditorIntent.Save)
                    }
                    ToolbarIcon(Icons.Default.Science, R.string.editor_lab, true, onOpenLab)
                },
            )
        },
        bottomBar = {
            if (state.hasImage) EditorBottomBar(state, onIntent)
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.isBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.comparing && state.canChooseCompareTarget) CompareTargetRow(state.compareTarget, onIntent)
            Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                val image = state.image
                if (image == null) {
                    EmptyState(state = state, onIntent = onIntent, onOpen = openPicker, onGenerate = onOpenGenerate)
                } else {
                    EditableImage(
                        image = state.candidatePreview ?: image,
                        adjustments = state.adjustments,
                        cropRect = state.cropRect.takeIf { state.mode == EditorMode.Crop },
                        showCheckerboard = state.hasTransparency,
                        onCropChange = { onIntent(EditorIntent.ChangeCrop(it)) },
                        eraseStrokes = state.strokes.takeIf { state.mode == EditorMode.Erase },
                        smartMask = state.smartMask.takeIf { state.mode == EditorMode.Erase },
                        brushSize = state.brushSize,
                        onStrokeFinished = { onIntent(EditorIntent.AddStroke(it)) },
                        compareBefore = state.compareBefore,
                    )
                }
            }
        }
    }
    if (showRecents) RecentsSheet(state, onIntent, onDismiss = { showRecents = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecentsSheet(state: EditorUiState, onIntent: (EditorIntent) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        RecentsSheetContent(
            recents = state.recents,
            enabled = !state.isBusy,
            onOpen = {
                onIntent(EditorIntent.OpenRecent(it))
                onDismiss()
            },
            onRemove = { onIntent(EditorIntent.RemoveRecent(it)) },
            onClear = {
                onIntent(EditorIntent.ClearRecents)
                onDismiss()
            },
        )
    }
}

@Composable
private fun CompareToggle(checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    IconToggleButton(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled) {
        Icon(Icons.Default.Compare, contentDescription = stringResource(R.string.editor_compare))
    }
}

@Composable
private fun CompareTargetRow(target: CompareTarget, onIntent: (EditorIntent) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.editor_compare_with), style = MaterialTheme.typography.labelLarge)
        FilterChip(
            selected = target == CompareTarget.PREVIOUS,
            onClick = { onIntent(EditorIntent.SetCompareTarget(CompareTarget.PREVIOUS)) },
            label = { Text(stringResource(R.string.editor_compare_previous)) },
        )
        FilterChip(
            selected = target == CompareTarget.ORIGINAL,
            onClick = { onIntent(EditorIntent.SetCompareTarget(CompareTarget.ORIGINAL)) },
            label = { Text(stringResource(R.string.editor_compare_original)) },
        )
    }
}

@Composable
private fun ToolbarIcon(icon: ImageVector, labelRes: Int, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(icon, contentDescription = stringResource(labelRes))
    }
}

@Composable
private fun EmptyState(
    state: EditorUiState,
    onIntent: (EditorIntent) -> Unit,
    onOpen: () -> Unit,
    onGenerate: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Sin recientes el botón queda centrado; con recientes sube y deja la cuadrícula debajo
        if (state.recents.isEmpty()) Spacer(Modifier.weight(1f))
        Text(stringResource(R.string.editor_empty), style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onOpen, enabled = !state.isBusy) { Text(stringResource(R.string.editor_open)) }
            FilledTonalButton(onClick = onGenerate, enabled = !state.isBusy) {
                Text(stringResource(R.string.editor_generate))
            }
        }
        if (state.recents.isEmpty()) {
            Spacer(Modifier.weight(1f))
        } else {
            RecentsSection(
                recents = state.recents,
                enabled = !state.isBusy,
                onOpen = { onIntent(EditorIntent.OpenRecent(it)) },
                onRemove = { onIntent(EditorIntent.RemoveRecent(it)) },
                onClear = { onIntent(EditorIntent.ClearRecents) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }
}

/**
 * Dibuja la imagen ajustada al espacio disponible. El contenedor mide exactamente lo mismo
 * que la imagen para que el overlay de recorte trabaje en sus mismas coordenadas.
 */
@Composable
private fun EditableImage(
    image: ImageBitmap,
    adjustments: Adjustments,
    cropRect: NormalizedRect?,
    showCheckerboard: Boolean,
    onCropChange: (NormalizedRect) -> Unit,
    eraseStrokes: List<MaskStroke>?,
    smartMask: ImageBitmap?,
    brushSize: Float,
    onStrokeFinished: (MaskStroke) -> Unit,
    compareBefore: ImageBitmap?,
) {
    // La vista previa usa la misma matriz que el render final, aplicada en GPU por Compose
    val colorFilter = remember(adjustments) {
        if (adjustments.isNeutral) null
        else ColorFilter.colorMatrix(ColorMatrix(ColorMatrixFactory.create(adjustments)))
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val scale = min(
            constraints.maxWidth.toFloat() / image.width,
            constraints.maxHeight.toFloat() / image.height,
        )
        val displaySize = with(LocalDensity.current) {
            DpSize((image.width * scale).toDp(), (image.height * scale).toDp())
        }
        val checkerboard = if (showCheckerboard) Modifier.checkerboard() else Modifier
        Box(Modifier.size(displaySize).then(checkerboard)) {
            Image(
                bitmap = image,
                contentDescription = stringResource(R.string.editor_image_description),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
                colorFilter = colorFilter,
            )
            if (compareBefore != null) {
                BeforeAfterOverlay(before = compareBefore, modifier = Modifier.fillMaxSize())
            }
            if (cropRect != null) {
                CropOverlay(rect = cropRect, onRectChange = onCropChange, modifier = Modifier.fillMaxSize())
            }
            if (smartMask != null) {
                // Máscara ajustada en el color principal, para distinguirla de los trazos
                Image(
                    bitmap = smartMask,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds,
                    alpha = SMART_MASK_ALPHA,
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary, BlendMode.SrcIn),
                )
            }
            if (eraseStrokes != null) {
                MaskOverlay(
                    strokes = eraseStrokes,
                    brushSize = brushSize,
                    onStrokeFinished = onStrokeFinished,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun EditorBottomBar(state: EditorUiState, onIntent: (EditorIntent) -> Unit) {
    when (state.mode) {
        EditorMode.Idle -> BottomAppBar {
            val enabled = !state.isBusy
            ToolItem(Icons.Default.Tune, R.string.editor_tool_adjust, enabled) {
                onIntent(EditorIntent.SetMode(EditorMode.Adjust))
            }
            ToolItem(Icons.Default.Crop, R.string.editor_tool_crop, enabled) {
                onIntent(EditorIntent.SetMode(EditorMode.Crop))
            }
            ToolItem(Icons.AutoMirrored.Filled.RotateRight, R.string.editor_tool_rotate, enabled) {
                onIntent(EditorIntent.RotateRight)
            }
            ToolItem(Icons.Default.Flip, R.string.editor_tool_flip, enabled) {
                onIntent(EditorIntent.FlipHorizontal)
            }
            if (state.aiTasks.isNotEmpty()) {
                ToolItem(Icons.Default.AutoAwesome, R.string.editor_tool_ai, enabled) {
                    onIntent(EditorIntent.SetMode(EditorMode.Ai))
                }
            }
        }
        EditorMode.Adjust -> AdjustPanel(state, onIntent)
        EditorMode.Ai -> AiPanel(state, onIntent)
        EditorMode.Erase -> ErasePanel(state, onIntent)
        EditorMode.Candidates -> CandidatesPanel(state, onIntent)
        EditorMode.Crop -> ConfirmBar(
            busy = state.isBusy,
            onCancel = { onIntent(EditorIntent.CancelMode) },
            onApply = { onIntent(EditorIntent.ApplyCrop) },
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ToolItem(
    icon: ImageVector,
    labelRes: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    NavigationBarItem(
        selected = false,
        onClick = onClick,
        enabled = enabled,
        icon = { Icon(icon, contentDescription = null) },
        label = { Text(stringResource(labelRes)) },
    )
}

@Composable
private fun AdjustPanel(state: EditorUiState, onIntent: (EditorIntent) -> Unit) {
    val adj = state.adjustments
    val change = { new: Adjustments -> onIntent(EditorIntent.ChangeAdjustments(new)) }
    Surface(tonalElevation = 3.dp) {
        // Con edge-to-edge el panel llega hasta abajo: se aparta de la barra de navegación
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            LabeledSlider(R.string.editor_brightness, adj.brightness, Adjustments.BRIGHTNESS_RANGE) {
                change(adj.copy(brightness = it))
            }
            LabeledSlider(R.string.editor_contrast, adj.contrast, Adjustments.CONTRAST_RANGE) {
                change(adj.copy(contrast = it))
            }
            LabeledSlider(R.string.editor_saturation, adj.saturation, Adjustments.SATURATION_RANGE) {
                change(adj.copy(saturation = it))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { change(Adjustments()) }, enabled = !adj.isNeutral) {
                    Text(stringResource(R.string.editor_reset))
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onIntent(EditorIntent.CancelMode) }) {
                    Text(stringResource(R.string.editor_cancel))
                }
                FilledTonalButton(
                    onClick = { onIntent(EditorIntent.ApplyAdjustments) },
                    enabled = !adj.isNeutral && !state.isBusy,
                ) { Text(stringResource(R.string.editor_apply)) }
            }
        }
    }
}

/** Acciones de IA disponibles; cada una se ejecuta al tocarla. */
@Composable
private fun AiPanel(state: EditorUiState, onIntent: (EditorIntent) -> Unit) {
    Surface(tonalElevation = 3.dp) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BackendSelector(state, onIntent)
            state.aiTasks.forEach { task ->
                FilledTonalButton(
                    onClick = { onIntent(EditorIntent.RunAiTask(task)) },
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(task.icon(), contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(task.labelRes()))
                }
            }
            TextButton(onClick = { onIntent(EditorIntent.CancelMode) }, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.editor_close))
            }
        }
    }
}

/** Pincel para marcar lo que se quiere borrar. */
@Composable
private fun ErasePanel(state: EditorUiState, onIntent: (EditorIntent) -> Unit) {
    val hasStrokes = state.strokes.isNotEmpty()
    Surface(tonalElevation = 3.dp) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(stringResource(R.string.editor_erase_hint), style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.editor_explore),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = state.exploreCandidates,
                    onCheckedChange = { onIntent(EditorIntent.SetExplore(it)) },
                    enabled = !state.isBusy,
                )
            }
            if (!state.exploreCandidates && state.eraseModels.size > 1) {
                ChipRow(
                    label = stringResource(R.string.editor_model),
                    options = state.eraseModels,
                    selected = state.eraseModel,
                    optionLabel = { it.orEmpty() },
                    enabled = !state.isBusy,
                    onSelect = { model -> model?.let { onIntent(EditorIntent.SelectEraseModel(it)) } },
                )
            }
            BackendSelector(state, onIntent)
            LabeledSlider(R.string.editor_brush_size, state.brushSize, EditorUiState.BRUSH_SIZE_RANGE) {
                onIntent(EditorIntent.ChangeBrushSize(it))
            }
            // Dos filas: herramientas del pincel arriba, confirmar abajo (en una sola no caben)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onIntent(EditorIntent.UndoStroke) }, enabled = hasStrokes && !state.isBusy) {
                    Text(stringResource(R.string.editor_undo_stroke))
                }
                if (state.smartMaskAvailable) {
                    if (state.smartMask == null) {
                        TextButton(onClick = { onIntent(EditorIntent.RefineMask) }, enabled = hasStrokes && !state.isBusy) {
                            Text(stringResource(R.string.editor_refine_mask))
                        }
                    } else {
                        TextButton(onClick = { onIntent(EditorIntent.ClearSmartMask) }, enabled = !state.isBusy) {
                            Text(stringResource(R.string.editor_clear_refine))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onIntent(EditorIntent.CancelMode) }, enabled = !state.isBusy) {
                    Text(stringResource(R.string.editor_cancel))
                }
                Button(onClick = { onIntent(EditorIntent.ApplyErase) }, enabled = hasStrokes && !state.isBusy) {
                    Text(stringResource(R.string.editor_erase_apply))
                }
            }
        }
    }
}

/** Permite forzar el backend para comparar resultados; "Auto" usa el orden de preferencia. */
@Composable
private fun BackendSelector(state: EditorUiState, onIntent: (EditorIntent) -> Unit) {
    if (state.aiBackends.size < 2) return
    val auto = stringResource(R.string.editor_backend_auto)
    ChipRow(
        label = stringResource(R.string.editor_backend),
        options = listOf(null) + state.aiBackends,
        selected = state.forcedBackend,
        optionLabel = { it?.name ?: auto },
        enabled = !state.isBusy,
        onSelect = { onIntent(EditorIntent.ForceBackend(it)) },
    )
}

/** Fila de chips de selección única con una etiqueta delante. */
@Composable
private fun <T> ChipRow(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                enabled = enabled,
                label = { Text(optionLabel(option)) },
            )
        }
    }
}

private fun ToolTask.icon(): ImageVector = when (this) {
    ToolTask.INPAINTING -> Icons.Default.AutoFixNormal
    ToolTask.BACKGROUND_REMOVAL -> Icons.Default.AutoFixHigh
    ToolTask.SUPER_RESOLUTION -> Icons.Default.HighQuality
    ToolTask.FACE_RESTORATION -> Icons.Default.Face
    ToolTask.REFERENCE -> Icons.Default.Tune
}

private fun ToolTask.labelRes(): Int = when (this) {
    ToolTask.INPAINTING -> R.string.editor_ai_inpainting
    ToolTask.BACKGROUND_REMOVAL -> R.string.editor_ai_remove_bg
    ToolTask.SUPER_RESOLUTION -> R.string.editor_ai_super_resolution
    ToolTask.FACE_RESTORATION -> R.string.editor_ai_face_restoration
    ToolTask.REFERENCE -> R.string.editor_tool_adjust
}

@Composable
private fun LabeledSlider(
    labelRes: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column {
        Text(stringResource(labelRes), style = MaterialTheme.typography.labelMedium)
        Slider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.height(32.dp))
    }
}

@Composable
private fun ConfirmBar(busy: Boolean, onCancel: () -> Unit, onApply: () -> Unit) {
    BottomAppBar {
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onCancel) { Text(stringResource(R.string.editor_cancel)) }
        Button(onClick = onApply, enabled = !busy, modifier = Modifier.padding(end = 8.dp)) {
            Text(stringResource(R.string.editor_apply))
        }
    }
}

@Composable
private fun messageText(message: EditorMessage): String = when (message) {
    EditorMessage.Saved -> stringResource(R.string.editor_msg_saved)
    EditorMessage.LoadFailed -> stringResource(R.string.editor_msg_load_failed)
    EditorMessage.SaveFailed -> stringResource(R.string.editor_msg_save_failed)
    EditorMessage.OutOfMemory -> stringResource(R.string.editor_msg_oom)
    is EditorMessage.AiTaskDone -> stringResource(
        R.string.editor_msg_ai_done,
        stringResource(message.task.labelRes()),
        message.durationMs,
        message.backend.name,
    )
    is EditorMessage.SharedReceived -> stringResource(R.string.editor_msg_shared, message.count)
    is EditorMessage.AiFailed -> stringResource(R.string.editor_msg_ai_failed, message.reason)
    is EditorMessage.MaskRefined ->
        stringResource(R.string.editor_msg_mask_refined, message.hint, (message.iou * PERCENT).toInt())
}

private const val SMART_MASK_ALPHA = 0.5f
private const val PERCENT = 100
private val CheckerCell: Dp = 12.dp
private val CheckerLight = Color(0xFFE6E6E6)
private val CheckerDark = Color(0xFFBDBDBD)

/** Damero detrás de la imagen para que se note qué partes son transparentes. */
private fun Modifier.checkerboard(): Modifier = drawBehind {
    val cell = CheckerCell.toPx()
    drawRect(CheckerLight)
    var y = 0f
    var row = 0
    while (y < size.height) {
        var x = if (row % 2 == 0) 0f else cell
        while (x < size.width) {
            drawRect(
                CheckerDark,
                Offset(x, y),
                Size(minOf(cell, size.width - x), minOf(cell, size.height - y)),
            )
            x += cell * 2
        }
        y += cell
        row++
    }
}
