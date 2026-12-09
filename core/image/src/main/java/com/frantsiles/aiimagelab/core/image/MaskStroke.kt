package com.frantsiles.aiimagelab.core.image

/**
 * Trazo de pincel sobre la imagen, en coordenadas normalizadas [0, 1].
 * Independiente de la resolución: la UI lo dibuja sobre la vista y [ImageProcessor.rasterizeMask]
 * lo convierte a una máscara del tamaño real de la imagen.
 *
 * @property points puntos (x, y) del recorrido; un solo punto es un toque.
 * @property width grosor del pincel como fracción del ancho de la imagen.
 */
data class MaskStroke(
    val points: List<NormalizedPoint>,
    val width: Float,
)

data class NormalizedPoint(val x: Float, val y: Float)
