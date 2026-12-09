package com.frantsiles.aiimagelab.ai.litert.face

import kotlin.math.sqrt

/**
 * Segunda pasada para los ojos. GFPGAN respeta la forma que trae la cara: si un ojo es redondo y el otro
 * angosto, los limpia pero los deja así. Si se le da la cara entera desenfocada (una foto de mala calidad,
 * lo que sabe reparar), la rearma desde lo que aprendió (su prior de StyleGAN) y dibuja ojos parejos;
 * de esa pasada se toman solo los ojos. Desenfocar solo los ojos no sirve: con el resto nítido, el
 * modelo toma el desenfoque como parte de la cara y deja ojos borrosos.
 *
 * Todo trabaja sobre imágenes planas NCHW de `size`×`size`, sin dependencias de Android.
 */
internal object EyeRefinement {

    /**
     * Máscara de dos elipses, una por ojo: 1 adentro y bajando suave hasta 0 en un anillo de [feather] px.
     *
     * @param eyes centros (x, y) intercalados de los dos ojos.
     */
    fun eyeMask(size: Int, eyes: FloatArray, radiusX: Float, radiusY: Float, feather: Float): FloatArray {
        require(eyes.size == 4) { "Se esperaban 2 ojos (4 valores) y llegaron ${eyes.size}" }
        val mask = FloatArray(size * size)
        for (e in 0 until 2) {
            val cx = eyes[2 * e]
            val cy = eyes[2 * e + 1]
            val reachX = radiusX + feather
            val reachY = radiusY + feather
            val x0 = (cx - reachX).toInt().coerceIn(0, size - 1)
            val x1 = (cx + reachX).toInt().coerceIn(0, size - 1)
            val y0 = (cy - reachY).toInt().coerceIn(0, size - 1)
            val y1 = (cy + reachY).toInt().coerceIn(0, size - 1)
            for (y in y0..y1) {
                for (x in x0..x1) {
                    // Distancia normalizada a la elipse: 1 en su borde; el difuminado se mide en píxeles
                    val nx = (x - cx) / radiusX
                    val ny = (y - cy) / radiusY
                    val r = sqrt(nx * nx + ny * ny)
                    val outside = (r - 1f) * minOf(radiusX, radiusY)
                    val t = (1f - outside / feather).coerceIn(0f, 1f)
                    val value = t * t * (3 - 2 * t)
                    val i = y * size + x
                    if (value > mask[i]) mask[i] = value
                }
            }
        }
        return mask
    }

    /**
     * Desenfoque de caja separable repetido [passes] veces (con 3 se parece a un gaussiano), por canal.
     * En los bordes se repite el último píxel.
     */
    fun blur(chw: FloatArray, size: Int, radius: Int, passes: Int = 3): FloatArray {
        require(radius >= 1) { "El radio debe ser al menos 1" }
        val plane = size * size
        require(chw.size % plane == 0) { "El tamaño no corresponde a planos de $size×$size" }
        val out = chw.copyOf()
        val line = FloatArray(size)
        repeat(passes) {
            for (c in 0 until chw.size / plane) {
                val base = c * plane
                for (y in 0 until size) boxLine(out, base + y * size, 1, size, radius, line)
                for (x in 0 until size) boxLine(out, base + x, size, size, radius, line)
            }
        }
        return out
    }

    /** Mezcla píxel a píxel: [mask] 0 deja [from], 1 deja [to]. La máscara es de un plano y vale para todos. */
    fun blend(from: FloatArray, to: FloatArray, mask: FloatArray): FloatArray {
        require(from.size == to.size && from.size % mask.size == 0) { "Tamaños incompatibles" }
        return FloatArray(from.size) { i ->
            val m = mask[i % mask.size]
            from[i] + (to[i] - from[i]) * m
        }
    }

    /** Promedio móvil de ancho 2·radius+1 sobre una línea (fila o columna) de [data], en su lugar. */
    private fun boxLine(data: FloatArray, start: Int, step: Int, length: Int, radius: Int, scratch: FloatArray) {
        for (i in 0 until length) scratch[i] = data[start + i * step]
        val width = 2 * radius + 1
        var sum = 0f
        for (k in -radius..radius) sum += scratch[k.coerceIn(0, length - 1)]
        for (i in 0 until length) {
            data[start + i * step] = sum / width
            sum += scratch[(i + radius + 1).coerceAtMost(length - 1)] - scratch[(i - radius).coerceAtLeast(0)]
        }
    }
}
