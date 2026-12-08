package com.frantsiles.aiimagelab.core.image

/**
 * Tramo de un eje para procesar por teselas.
 *
 * @property start donde empieza la tesela (puede ser menor que 0 o pasarse del final si la imagen
 *   es más pequeña que la tesela; se rellena repitiendo el borde).
 * @property keepFrom inicio, en la imagen, de la parte de esta tesela que se conserva.
 * @property keepTo fin (exclusivo) de la parte que se conserva.
 */
data class AxisSpan(val start: Int, val keepFrom: Int, val keepTo: Int)

/**
 * Divide una imagen en teselas de tamaño fijo para modelos con entrada fija (p. ej. 128x128).
 * Las teselas se solapan y cada una aporta solo su zona central: así no se ven costuras,
 * porque los bordes de una tesela (donde el modelo tiene menos contexto) se descartan.
 * Kotlin puro para poder probarlo en JVM.
 */
object TilePlanner {

    /**
     * Calcula los tramos de un eje de longitud [length]. Los tramos cubren [0, length) sin huecos
     * ni superposición en la parte conservada.
     */
    fun axis(length: Int, tile: Int, overlap: Int): List<AxisSpan> {
        require(length > 0 && tile > 0) { "length y tile deben ser positivos" }
        require(overlap in 0 until tile) { "overlap debe estar en [0, tile)" }
        if (length <= tile) return listOf(AxisSpan(0, 0, length))

        val step = tile - overlap
        val starts = buildList {
            var s = 0
            while (s + tile < length) {
                add(s)
                s += step
            }
            // La última tesela se alinea al final para no salirse de la imagen
            add(length - tile)
        }.distinct()

        return starts.mapIndexed { i, start ->
            // El límite entre dos teselas es la mitad de su solapamiento
            val from = if (i == 0) 0 else (starts[i - 1] + tile + start) / 2
            val to = if (i == starts.lastIndex) length else (start + tile + starts[i + 1]) / 2
            AxisSpan(start, from, to)
        }
    }
}
