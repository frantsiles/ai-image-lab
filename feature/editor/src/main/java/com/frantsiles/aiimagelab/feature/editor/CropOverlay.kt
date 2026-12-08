package com.frantsiles.aiimagelab.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.frantsiles.aiimagelab.core.image.NormalizedRect

private val HandleTouchRadius: Dp = 32.dp
private val HandleRadius: Dp = 8.dp
private val OutlineWidth: Dp = 2.dp
private const val SCRIM_ALPHA = 0.55f
private const val GRID_ALPHA = 0.5f
private const val GRID_DIVISIONS = 3

/** Qué parte del rectángulo se está arrastrando. */
private enum class DragTarget { None, Move, TopLeft, TopRight, BottomLeft, BottomRight }

/**
 * Rectángulo de recorte editable. Debe ocupar exactamente el área donde se dibuja la imagen,
 * porque trabaja en coordenadas normalizadas respecto de su propio tamaño.
 */
@Composable
internal fun CropOverlay(
    rect: NormalizedRect,
    onRectChange: (NormalizedRect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentRect by rememberUpdatedState(rect)
    val currentOnChange by rememberUpdatedState(onRectChange)
    val density = LocalDensity.current
    val touchRadiusPx = with(density) { HandleTouchRadius.toPx() }
    val color = MaterialTheme.colorScheme.primary

    Canvas(
        modifier.pointerInput(Unit) {
            var target = DragTarget.None
            // Copia local: acumula los deltas sin esperar a la recomposición
            var working = currentRect
            detectDragGestures(
                onDragStart = { position ->
                    working = currentRect
                    target = hitTest(working, position, size, touchRadiusPx)
                },
                onDragEnd = { target = DragTarget.None },
                onDragCancel = { target = DragTarget.None },
            ) { change, drag ->
                if (target == DragTarget.None) return@detectDragGestures
                change.consume()
                working = working.drag(target, drag.x / size.width, drag.y / size.height)
                currentOnChange(working)
            }
        },
    ) {
        drawCropFrame(rect, color, HandleRadius.toPx(), OutlineWidth.toPx())
    }
}

private fun NormalizedRect.drag(target: DragTarget, dx: Float, dy: Float): NormalizedRect = when (target) {
    DragTarget.None -> this
    DragTarget.Move -> offsetBy(dx, dy)
    DragTarget.TopLeft -> withEdges(left = left + dx, top = top + dy)
    DragTarget.TopRight -> withEdges(right = right + dx, top = top + dy)
    DragTarget.BottomLeft -> withEdges(left = left + dx, bottom = bottom + dy)
    DragTarget.BottomRight -> withEdges(right = right + dx, bottom = bottom + dy)
}

private fun hitTest(rect: NormalizedRect, position: Offset, size: IntSize, touchRadius: Float): DragTarget {
    val l = rect.left * size.width
    val t = rect.top * size.height
    val r = rect.right * size.width
    val b = rect.bottom * size.height
    val corners = listOf(
        DragTarget.TopLeft to Offset(l, t),
        DragTarget.TopRight to Offset(r, t),
        DragTarget.BottomLeft to Offset(l, b),
        DragTarget.BottomRight to Offset(r, b),
    )
    val nearest = corners.minBy { (_, corner) -> (corner - position).getDistance() }
    return when {
        (nearest.second - position).getDistance() <= touchRadius -> nearest.first
        position.x in l..r && position.y in t..b -> DragTarget.Move
        else -> DragTarget.None
    }
}

private fun DrawScope.drawCropFrame(rect: NormalizedRect, color: Color, handleRadius: Float, strokeWidth: Float) {
    val l = rect.left * size.width
    val t = rect.top * size.height
    val r = rect.right * size.width
    val b = rect.bottom * size.height
    val scrim = Color.Black.copy(alpha = SCRIM_ALPHA)

    // Oscurece lo que queda fuera del recorte
    drawRect(scrim, Offset.Zero, Size(size.width, t))
    drawRect(scrim, Offset(0f, b), Size(size.width, size.height - b))
    drawRect(scrim, Offset(0f, t), Size(l, b - t))
    drawRect(scrim, Offset(r, t), Size(size.width - r, b - t))

    // Regla de tercios
    val grid = Color.White.copy(alpha = GRID_ALPHA)
    for (i in 1 until GRID_DIVISIONS) {
        val x = l + (r - l) * i / GRID_DIVISIONS
        val y = t + (b - t) * i / GRID_DIVISIONS
        drawLine(grid, Offset(x, t), Offset(x, b))
        drawLine(grid, Offset(l, y), Offset(r, y))
    }

    drawRect(color, Offset(l, t), Size(r - l, b - t), style = Stroke(strokeWidth))
    listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach {
        drawCircle(color, handleRadius, it)
    }
}
