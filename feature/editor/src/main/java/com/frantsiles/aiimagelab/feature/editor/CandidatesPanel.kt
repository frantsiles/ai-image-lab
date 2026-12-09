package com.frantsiles.aiimagelab.feature.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale

private val ThumbnailSize = 96.dp
private val CardWidth = 112.dp
private const val MILLIS_PER_SECOND = 1000f

/**
 * Lista de candidatos de borrado. Cada uno aparece en cuanto termina; al tocarlo se previsualiza
 * sobre la foto. "Usar este" lo aplica y registra la elección para el laboratorio.
 */
@Composable
internal fun CandidatesPanel(state: EditorUiState, onIntent: (EditorIntent) -> Unit) {
    val selected = state.candidates.getOrNull(state.selectedCandidate)
    Surface(tonalElevation = 3.dp) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val status = state.candidateProgress
                ?.let { (done, total) -> stringResource(R.string.editor_candidates_progress, done, total) }
                ?: if (state.candidatesTie) stringResource(R.string.editor_candidates_tie)
                else stringResource(R.string.editor_candidates_pick)
            Text(status, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp))
            selected?.scoreDetail?.let { detail ->
                Text(
                    stringResource(R.string.editor_candidate_detail, selected.score ?: 0, detail),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(state.candidates, key = { i, c -> "$i-${c.label}" }) { index, candidate ->
                    CandidateCard(
                        candidate = candidate,
                        selected = index == state.selectedCandidate,
                        onClick = { onIntent(EditorIntent.SelectCandidate(index)) },
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onIntent(EditorIntent.CancelMode) }) {
                    Text(stringResource(R.string.editor_cancel))
                }
                Button(
                    onClick = { onIntent(EditorIntent.ApplyCandidate) },
                    enabled = selected?.isReady == true && state.candidatePreview != null,
                ) { Text(stringResource(R.string.editor_candidates_use)) }
            }
        }
    }
}

@Composable
private fun CandidateCard(candidate: CandidateUi, selected: Boolean, onClick: () -> Unit) {
    val border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null
    OutlinedCard(
        onClick = onClick,
        enabled = candidate.isReady,
        modifier = Modifier.width(CardWidth),
        border = border ?: androidx.compose.material3.CardDefaults.outlinedCardBorder(candidate.isReady),
    ) {
        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(ThumbnailSize), contentAlignment = Alignment.Center) {
                when {
                    candidate.thumbnail != null -> Image(
                        bitmap = candidate.thumbnail,
                        contentDescription = candidate.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(ThumbnailSize),
                    )
                    candidate.duplicateOf != null -> Text(
                        stringResource(R.string.editor_candidate_duplicate, candidate.duplicateOf),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    candidate.error != null -> Text(
                        stringResource(R.string.editor_candidate_failed),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    else -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            }
            if (candidate.recommended) {
                Text(
                    stringResource(R.string.editor_candidate_recommended),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                candidate.label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            candidate.score?.let {
                Text(stringResource(R.string.editor_candidate_score, it), style = MaterialTheme.typography.labelMedium)
            }
            candidate.durationMs?.let { ms ->
                Text(
                    String.format(Locale.ROOT, "%.1f s · %s", ms / MILLIS_PER_SECOND, candidate.backend?.name.orEmpty()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
