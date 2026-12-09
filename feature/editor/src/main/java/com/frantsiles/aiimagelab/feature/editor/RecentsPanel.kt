package com.frantsiles.aiimagelab.feature.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Lado mínimo de cada miniatura; la cuadrícula pone tantas columnas como quepan. */
private val RECENT_CELL_MIN_SIZE: Dp = 96.dp
private val RECENT_CELL_SPACING: Dp = 6.dp
private val RECENT_CELL_CORNER: Dp = 8.dp

/**
 * Cuadrícula de fotos recientes con su encabezado. Tocar abre la foto; mantener presionada la quita
 * de recientes (solo la copia de la app: el original sigue en la galería).
 */
@Composable
internal fun RecentsSection(
    recents: List<RecentUi>,
    enabled: Boolean,
    onOpen: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(RECENT_CELL_SPACING)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.editor_recents), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.editor_recents_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onClear, enabled = enabled) { Text(stringResource(R.string.editor_recents_clear)) }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(RECENT_CELL_MIN_SIZE),
            horizontalArrangement = Arrangement.spacedBy(RECENT_CELL_SPACING),
            verticalArrangement = Arrangement.spacedBy(RECENT_CELL_SPACING),
        ) {
            items(recents, key = { it.id }) { recent ->
                RecentCell(
                    recent = recent,
                    enabled = enabled,
                    onClick = { onOpen(recent.id) },
                    onLongClick = { onRemove(recent.id) },
                )
            }
        }
    }
}

@Composable
private fun RecentCell(recent: RecentUi, enabled: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val shape = RoundedCornerShape(RECENT_CELL_CORNER)
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = shape,
        modifier = Modifier
            .aspectRatio(1f)
            .clip(shape)
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick),
    ) {
        Box(Modifier.fillMaxSize()) {
            recent.thumbnail?.let {
                Image(
                    bitmap = it,
                    contentDescription = stringResource(R.string.editor_recent_description),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** Contenido de la hoja inferior de recientes, cuando ya hay una foto abierta. */
@Composable
internal fun RecentsSheetContent(
    recents: List<RecentUi>,
    enabled: Boolean,
    onOpen: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
) {
    RecentsSection(
        recents = recents,
        enabled = enabled,
        onOpen = onOpen,
        onRemove = onRemove,
        onClear = onClear,
        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
    )
}
