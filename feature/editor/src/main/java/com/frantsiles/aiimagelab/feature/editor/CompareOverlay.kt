package com.frantsiles.aiimagelab.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** Posición inicial del divisor: mitad y mitad. */
private const val DEFAULT_SPLIT = 0.5f
private val DIVIDER_WIDTH = 2.dp
private val HANDLE_RADIUS = 14.dp
private val ARROW_SIZE = 5.dp
private val LABEL_PADDING = 8.dp
private val LABEL_CORNER = 6.dp
private const val LABEL_BACKGROUND_ALPHA = 0.55f
private val DIVIDER_COLOR = Color.White
private val DIVIDER_SHADOW = Color.Black.copy(alpha = 0.35f)

/**
 * Divisor antes/después sobre la imagen: a la izquierda de la línea se ve [before], a la derecha
 * lo que haya debajo (la imagen actual). Tocar o arrastrar en cualquier punto mueve la línea.
 * Se dibuja encima de la imagen y ocupa su mismo tamaño, así ambas quedan en las mismas coordenadas.
 */
@Composable
internal fun BeforeAfterOverlay(before: ImageBitmap, modifier: Modifier = Modifier) {
    var split by rememberSaveable { mutableFloatStateOf(DEFAULT_SPLIT) }
    Box(
        modifier.pointerInput(Unit) {
            fun moveTo(x: Float) {
                split = (x / size.width).coerceIn(0f, 1f)
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                moveTo(down.position.x)
                down.consume()
                drag(down.id) { change ->
                    moveTo(change.position.x)
                    change.consume()
                }
            }
        },
    ) {
        // Sin filtro de color: en la vista previa de ajustes "antes" es la imagen sin ajustar
        Image(
            bitmap = before,
            contentDescription = stringResource(R.string.editor_compare_before),
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    clipRect(right = size.width * split) { this@drawWithContent.drawContent() }
                },
        )
        Canvas(Modifier.fillMaxSize()) {
            val x = size.width * split
            val y = size.height / 2
            val stroke = DIVIDER_WIDTH.toPx()
            val radius = HANDLE_RADIUS.toPx()
            val arrow = ARROW_SIZE.toPx()
            drawLine(DIVIDER_SHADOW, Offset(x + stroke, 0f), Offset(x + stroke, size.height), stroke)
            drawLine(DIVIDER_COLOR, Offset(x, 0f), Offset(x, size.height), stroke)
            drawCircle(DIVIDER_SHADOW, radius + stroke, Offset(x, y))
            drawCircle(DIVIDER_COLOR, radius, Offset(x, y))
            // Flechas ◀ ▶ dentro de la manija
            val left = Path().apply {
                moveTo(x - arrow * 0.4f, y - arrow)
                lineTo(x - arrow * 1.6f, y)
                lineTo(x - arrow * 0.4f, y + arrow)
                close()
            }
            val right = Path().apply {
                moveTo(x + arrow * 0.4f, y - arrow)
                lineTo(x + arrow * 1.6f, y)
                lineTo(x + arrow * 0.4f, y + arrow)
                close()
            }
            drawPath(left, DIVIDER_SHADOW)
            drawPath(right, DIVIDER_SHADOW)
            drawCircle(DIVIDER_SHADOW, radius, Offset(x, y), style = Stroke(stroke / 2))
        }
        CompareLabel(R.string.editor_compare_before, Modifier.align(Alignment.TopStart))
        CompareLabel(R.string.editor_compare_after, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun CompareLabel(textRes: Int, modifier: Modifier) {
    Text(
        text = stringResource(textRes),
        color = Color.White,
        style = MaterialTheme.typography.labelMedium,
        modifier = modifier
            .padding(LABEL_PADDING)
            .background(Color.Black.copy(alpha = LABEL_BACKGROUND_ALPHA), RoundedCornerShape(LABEL_CORNER))
            .padding(horizontal = LABEL_PADDING, vertical = LABEL_PADDING / 2),
    )
}
