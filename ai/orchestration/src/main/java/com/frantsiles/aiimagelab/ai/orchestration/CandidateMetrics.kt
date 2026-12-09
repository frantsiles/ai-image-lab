package com.frantsiles.aiimagelab.ai.orchestration

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/** Señales con que se puntúa un candidato de borrado. Todas valen de 0 (mal) a 1 (bien). */
enum class ScoreMetric(val label: String) {
    /**
     * Cada bloque del relleno se parece a lo que tiene justo al otro lado del borde. Detecta manchas y
     * objetos inventados (p. ej. una mancha negra en medio de una encimera clara).
     */
    LOCAL("coherencia local"),
    /** El relleno no se parece al objeto borrado más de lo esperable (no "reaparece"). */
    REAPPEARANCE("reaparición"),
    /** El relleno se parece a lo que rodea la marca. */
    CONTEXT("entorno"),
    /** Detalle (bordes) parecido al entorno: penaliza rellenos lisos o borrosos. */
    TEXTURE("textura"),
    /** No se nota el borde de la marca. */
    SEAM("costura"),
}

/**
 * Métricas sobre píxeles ARGB de la zona analizada, reducida a unos cientos de píxeles.
 * `candidate` es la zona con el relleno aplicado, `original` la misma zona antes de borrar y
 * `mask` la marca (alfa ≥ 128 = borrado). Kotlin puro para poder probarlo en JVM.
 */
object CandidateMetrics {

    private const val ALPHA_SHIFT = 24
    private const val HALF_ALPHA = 128
    private const val CHANNEL_MAX = 255f
    private const val STD_SCALE = 128f

    /** Qué tan rápido cae la puntuación de color con la distancia (más alto = más estricto). */
    private const val COLOR_SHARPNESS = 4f

    private fun IntArray.marked(i: Int) = (this[i] ushr ALPHA_SHIFT) >= HALF_ALPHA
    private fun Int.r() = (this shr 16) and 0xFF
    private fun Int.g() = (this shr 8) and 0xFF
    private fun Int.b() = this and 0xFF
    private fun Int.luma() = 0.299f * r() + 0.587f * g() + 0.114f * b()

    /**
     * Coherencia local: el relleno se divide en bloques y cada uno se compara con los píxeles de una
     * franja justo fuera de la marca, solo los más cercanos a ese bloque (a la distancia mínima más un
     * bloque de margen). Así un bloque que continúa el chaleco se compara con el chaleco y uno que
     * continúa la encimera, con la encimera; mezclar ambos daría una desviación enorme y nada parecería
     * raro. Un bloque es anómalo si en algún canal RGB se aleja de sus vecinos más de [zThreshold]
     * desviaciones. Devuelve 1 menos la fracción de bloques anómalos.
     *
     * @param block lado del bloque, en píxeles de la zona analizada.
     * @param band ancho de la franja de referencia fuera de la marca.
     */
    fun localConsistency(
        candidate: IntArray,
        mask: IntArray,
        width: Int,
        height: Int,
        block: Int = 8,
        band: Int = 6,
        zThreshold: Float = 2.5f,
    ): Float {
        val inside = BooleanArray(mask.size) { mask.marked(it) }
        val grown = dilateSquare(inside, width, height, band)
        val ref = candidate.indices.filter { grown[it] && !inside[it] }
        if (ref.isEmpty()) return 1f
        val refX = IntArray(ref.size) { ref[it] % width }
        val refY = IntArray(ref.size) { ref[it] / width }

        var blocks = 0
        var anomalies = 0
        for (by in 0 until height step block) {
            for (bx in 0 until width step block) {
                val x1 = minOf(bx + block, width)
                val y1 = minOf(by + block, height)
                var count = 0
                var r = 0f
                var g = 0f
                var b = 0f
                for (y in by until y1) for (x in bx until x1) {
                    val i = y * width + x
                    if (!inside[i]) continue
                    count++
                    r += candidate[i].r(); g += candidate[i].g(); b += candidate[i].b()
                }
                // Solo bloques mayormente dentro de la marca
                if (count * 2 < (x1 - bx) * (y1 - by)) continue
                val window = nearestBand(candidate, ref, refX, refY, (bx + x1) / 2, (by + y1) / 2, block)
                blocks++
                val means = floatArrayOf(r / count, g / count, b / count)
                val anomalous = (0 until 3).any { c ->
                    abs(means[c] - window.mean[c]) / (window.std[c] + MIN_STD) > zThreshold
                }
                if (anomalous) anomalies++
            }
        }
        return if (blocks == 0) 1f else 1f - anomalies.toFloat() / blocks
    }

    /**
     * Reaparición como castigo, no como premio: compara qué tanto se parece el relleno al objeto
     * ([fillToObject]) con qué tanto se parecía el objeto a su entorno ([objectToContext]). Si el
     * relleno no se parece al objeto más de lo normal, vale 1; si es casi igual al objeto, tiende a 0.
     */
    fun reappearance(fillToObject: Float, objectToContext: Float): Float {
        val baseline = objectToContext.coerceIn(0f, MAX_BASELINE)
        return 1f - ((fillToObject - baseline) / (1f - baseline)).coerceIn(0f, 1f)
    }

    /**
     * Compara media y desviación de cada canal RGB del relleno (dentro de la marca) con el entorno
     * (fuera de la marca, en la imagen original). 1 = estadísticas iguales. Se conserva para el
     * laboratorio, pero no entra en el puntaje: mezcla zonas distintas del entorno (ver ADR 0007).
     */
    fun color(candidate: IntArray, original: IntArray, mask: IntArray): Float {
        val inside = candidate.indices.filter { mask.marked(it) }
        val outside = candidate.indices.filter { !mask.marked(it) }
        if (inside.isEmpty() || outside.isEmpty()) return 1f
        val channels = listOf<(Int) -> Int>({ it.r() }, { it.g() }, { it.b() })
        val distance = channels.map { channel ->
            val (meanIn, stdIn) = stats(inside.map { channel(candidate[it]).toFloat() })
            val (meanOut, stdOut) = stats(outside.map { channel(original[it]).toFloat() })
            abs(meanIn - meanOut) / CHANNEL_MAX + abs(stdIn - stdOut) / STD_SCALE
        }.average().toFloat()
        return exp(-COLOR_SHARPNESS * distance)
    }

    /**
     * Salto de luminancia al cruzar el borde de la marca, comparado con la variación normal entre
     * vecinos del entorno. Si el borde salta igual que el resto de la imagen, vale 1; si salta el
     * doble, 0,5.
     */
    fun seam(candidate: IntArray, original: IntArray, mask: IntArray, width: Int, height: Int): Float {
        var seamSum = 0f
        var seamCount = 0
        var baseSum = 0f
        var baseCount = 0
        forEachNeighborPair(width, height) { a, b ->
            val inA = mask.marked(a)
            val inB = mask.marked(b)
            when {
                inA != inB -> {
                    seamSum += abs(candidate[a].luma() - candidate[b].luma())
                    seamCount++
                }
                !inA -> {
                    baseSum += abs(original[a].luma() - original[b].luma())
                    baseCount++
                }
            }
        }
        if (seamCount == 0 || baseCount == 0) return 1f
        val ratio = (seamSum / seamCount) / (baseSum / baseCount + 1f)
        return 1f / (1f + (ratio - 1f).coerceAtLeast(0f))
    }

    /**
     * Intensidad media de bordes dentro de la marca (relleno) frente a fuera (original).
     * 1 = mismo nivel de detalle; un relleno liso o borroso sobre una textura baja el valor.
     */
    fun texture(candidate: IntArray, original: IntArray, mask: IntArray, width: Int, height: Int): Float {
        var inSum = 0f
        var inCount = 0
        var outSum = 0f
        var outCount = 0
        forEachNeighborPair(width, height) { a, b ->
            val inA = mask.marked(a)
            if (inA != mask.marked(b)) return@forEachNeighborPair
            if (inA) {
                inSum += abs(candidate[a].luma() - candidate[b].luma())
                inCount++
            } else {
                outSum += abs(original[a].luma() - original[b].luma())
                outCount++
            }
        }
        if (inCount == 0 || outCount == 0) return 1f
        val ratio = (inSum / inCount + 1f) / (outSum / outCount + 1f)
        return minOf(ratio, 1f / ratio)
    }

    /** Diferencia media absoluta por canal entre dos imágenes del mismo tamaño (0 = idénticas). */
    fun meanAbsDiff(a: IntArray, b: IntArray): Float {
        require(a.size == b.size) { "Las imágenes deben tener el mismo tamaño" }
        if (a.isEmpty()) return 0f
        var sum = 0L
        for (i in a.indices) {
            sum += abs(a[i].r() - b[i].r()) + abs(a[i].g() - b[i].g()) + abs(a[i].b() - b[i].b())
        }
        return sum.toFloat() / (a.size * 3)
    }

    /** Similitud coseno de dos vectores del mismo tamaño. */
    fun cosine(a: FloatArray, b: FloatArray): Float {
        require(a.size == b.size) { "Los vectores deben tener el mismo tamaño" }
        var dot = 0f
        var na = 0f
        var nb = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val norm = sqrt(na) * sqrt(nb)
        return if (norm == 0f) 0f else dot / norm
    }

    /** Promedio de varios vectores, normalizado. */
    fun mean(vectors: List<FloatArray>): FloatArray {
        require(vectors.isNotEmpty()) { "Se necesita al menos un vector" }
        val sum = FloatArray(vectors.first().size)
        vectors.forEach { v -> v.forEachIndexed { i, x -> sum[i] += x } }
        val norm = sqrt(sum.sumOf { (it * it).toDouble() }).toFloat()
        return if (norm == 0f) sum else FloatArray(sum.size) { sum[it] / norm }
    }

    /**
     * Puntaje total (0 a 1): promedio ponderado de las métricas presentes. Las que faltan (p. ej. sin
     * generador de embeddings) no cuentan, y los pesos se reparten entre las demás.
     */
    fun combine(parts: Map<ScoreMetric, Float>, weights: Map<ScoreMetric, Float>): Float {
        val used = parts.keys.filter { (weights[it] ?: 0f) > 0f }
        val totalWeight = used.sumOf { weights.getValue(it).toDouble() }.toFloat()
        if (totalWeight == 0f) return 0f
        return used.sumOf { (parts.getValue(it) * weights.getValue(it)).toDouble() }.toFloat() / totalWeight
    }

    private const val MIN_STD = 6f
    private const val MAX_BASELINE = 0.95f

    private class Window(val mean: FloatArray, val std: FloatArray)

    /**
     * Media y desviación por canal de los píxeles de referencia más cercanos a (cx, cy): los que están
     * a la distancia mínima más [slack].
     */
    private fun nearestBand(
        pixels: IntArray,
        ref: List<Int>,
        refX: IntArray,
        refY: IntArray,
        cx: Int,
        cy: Int,
        slack: Int,
    ): Window {
        val d2 = IntArray(ref.size) { k ->
            val dx = refX[k] - cx
            val dy = refY[k] - cy
            dx * dx + dy * dy
        }
        val limit = (sqrt(d2.min().toFloat()) + slack).let { it * it }
        val sum = FloatArray(3)
        val sumSq = FloatArray(3)
        var n = 0
        for (k in ref.indices) {
            if (d2[k] > limit) continue
            val p = pixels[ref[k]]
            val channels = floatArrayOf(p.r().toFloat(), p.g().toFloat(), p.b().toFloat())
            for (c in 0 until 3) {
                sum[c] += channels[c]
                sumSq[c] += channels[c] * channels[c]
            }
            n++
        }
        val mean = FloatArray(3) { sum[it] / n }
        val std = FloatArray(3) { sqrt((sumSq[it] / n - mean[it] * mean[it]).coerceAtLeast(0f)) }
        return Window(mean, std)
    }

    /** Dilatación cuadrada simple (radio pequeño, máscara reducida). */
    private fun dilateSquare(mask: BooleanArray, width: Int, height: Int, radius: Int): BooleanArray {
        val out = BooleanArray(mask.size)
        for (y in 0 until height) for (x in 0 until width) {
            if (!mask[y * width + x]) continue
            for (yy in (y - radius).coerceAtLeast(0)..(y + radius).coerceAtMost(height - 1)) {
                for (xx in (x - radius).coerceAtLeast(0)..(x + radius).coerceAtMost(width - 1)) {
                    out[yy * width + xx] = true
                }
            }
        }
        return out
    }

    private fun stats(values: List<Float>): Pair<Float, Float> {
        val mean = values.average().toFloat()
        val variance = values.sumOf { ((it - mean) * (it - mean)).toDouble() }.toFloat() / values.size
        return mean to sqrt(variance)
    }

    /** Recorre cada par de vecinos horizontales y verticales una sola vez. */
    private inline fun forEachNeighborPair(width: Int, height: Int, action: (Int, Int) -> Unit) {
        for (y in 0 until height) {
            for (x in 0 until width) {
                val i = y * width + x
                if (x + 1 < width) action(i, i + 1)
                if (y + 1 < height) action(i, i + width)
            }
        }
    }
}
