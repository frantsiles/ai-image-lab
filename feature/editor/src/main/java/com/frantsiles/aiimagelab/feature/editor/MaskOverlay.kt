package com.frantsiles.aiimagelab.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import com.frantsiles.aiimagelab.core.image.MaskStroke
import com.frantsiles.aiimagelab.core.image.NormalizedPoint

/** Opacidad de la capa de trazos: se aplica a la capa entera para que los cruces no se oscurezcan más. */
private const val MASK_ALPHA = 0.5f

/**
 * Pincel para marcar lo que se quiere borrar. Debe ocupar exactamente el área de la imagen,
 * porque guarda los puntos normalizados respecto de su propio tamaño.
 * El trazo en curso vive aquí y solo se entrega al soltar el dedo, así no se actualiza el
 * estado de la pantalla con cada movimiento.
 */
@Composable
internal fun MaskOverlay(
    strokes: List<MaskStroke>,
    brushSize: Float,
    onStrokeFinished: (MaskStroke) -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = remember { mutableStateListOf<NormalizedPoint>() }
    val currentBrush by rememberUpdatedState(brushSize)
    val onFinished by rememberUpdatedState(onStrokeFinished)
    val color = MaterialTheme.colorScheme.error

    Canvas(
        modifier
            .graphicsLayer { alpha = MASK_ALPHA }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    current.clear()
                    current.add(down.position.normalized(size))
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        current.add(change.position.normalized(size))
                    }
                    onFinished(MaskStroke(current.toList(), currentBrush))
                    current.clear()
                }
            },
    ) {
        strokes.forEach { drawMaskStroke(it.points, it.width, color) }
        if (current.isNotEmpty()) drawMaskStroke(current, brushSize, color)
    }
}

private fun Offset.normalized(size: IntSize) = NormalizedPoint(
    (x / size.width).coerceIn(0f, 1f),
    (y / size.height).coerceIn(0f, 1f),
)

private fun DrawScope.drawMaskStroke(points: List<NormalizedPoint>, width: Float, color: Color) {
    val brush = width * size.width
    val first = points.first()
    if (points.size == 1) {
        drawCircle(color, brush / 2, Offset(first.x * size.width, first.y * size.height))
        return
    }
    val path = Path().apply {
        moveTo(first.x * size.width, first.y * size.height)
        for (i in 1 until points.size) lineTo(points[i].x * size.width, points[i].y * size.height)
    }
    drawPath(path, color, style = Stroke(width = brush, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
