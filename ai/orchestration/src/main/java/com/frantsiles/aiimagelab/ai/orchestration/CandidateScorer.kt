package com.frantsiles.aiimagelab.ai.orchestration

import android.graphics.Bitmap
import com.frantsiles.aiimagelab.core.ai.ImageEmbedder
import com.frantsiles.aiimagelab.core.ai.ToolResult
import com.frantsiles.aiimagelab.core.image.PixelRect
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

/** Puntaje de un candidato: total de 0 a 1 y el detalle por métrica. */
class CandidateScore(val total: Float, val parts: Map<ScoreMetric, Float>)

/**
 * Puntúa candidatos de borrado sin conocer la respuesta correcta (no hay "foto sin el objeto").
 * Combina métricas de píxeles ([CandidateMetrics]) con similitud de embeddings: el relleno no debe
 * parecerse al objeto borrado y sí a lo que lo rodea.
 */
class CandidateScorer @Inject internal constructor(
    private val embedders: Set<@JvmSuppressWildcards ImageEmbedder>,
    private val config: RemovalConfig,
) {
    /**
     * Lo que no cambia entre candidatos: la zona original reducida, la marca y los embeddings del
     * objeto y del entorno. Se calcula una vez por tanda.
     *
     * @property maskInPatch caja de la marca en coordenadas de la zona analizada (el parche).
     */
    class Reference internal constructor(
        val original: IntArray,
        val mask: IntArray,
        val width: Int,
        val height: Int,
        val maskInPatch: PixelRect,
        val objectEmbedding: FloatArray?,
        val contextEmbedding: FloatArray?,
    ) {
        /** Cuánto se parecía el objeto a su entorno: línea base para la reaparición. */
        val objectToContext: Float? = if (objectEmbedding != null && contextEmbedding != null) {
            CandidateMetrics.cosine(objectEmbedding, contextEmbedding)
        } else {
            null
        }
    }

    /**
     * @param rect zona que ocupa cada parche de candidato.
     * @param bounds caja de la marca en la foto.
     */
    suspend fun reference(image: Bitmap, mask: Bitmap, rect: PixelRect, bounds: PixelRect): Reference {
        val (w, h) = analysisSize(rect)
        val original = smallCrop(image, rect, w, h)
        val maskPixels = smallCrop(mask, rect, w, h)
        val embedder = readyEmbedder()
        val objectEmbedding = embedder?.let { e -> embedCrop(e, image, bounds) }
        val contextEmbedding = embedder?.let { e ->
            neighbors(bounds, image.width, image.height, config.contextTileFraction)
                .mapNotNull { tile -> embedCrop(e, image, tile) }
                .takeIf { it.isNotEmpty() }
                ?.let { CandidateMetrics.mean(it) }
        }
        val maskInPatch = PixelRect(bounds.left - rect.left, bounds.top - rect.top, bounds.right - rect.left, bounds.bottom - rect.top)
        return Reference(original, maskPixels, w, h, maskInPatch, objectEmbedding, contextEmbedding)
    }

    suspend fun score(reference: Reference, patch: Bitmap): CandidateScore {
        val candidate = smallPixels(patch, reference.width, reference.height)
        val parts = buildMap {
            put(ScoreMetric.LOCAL, CandidateMetrics.localConsistency(candidate, reference.mask, reference.width, reference.height))
            put(ScoreMetric.SEAM, CandidateMetrics.seam(candidate, reference.original, reference.mask, reference.width, reference.height))
            put(ScoreMetric.TEXTURE, CandidateMetrics.texture(candidate, reference.original, reference.mask, reference.width, reference.height))
            val embedder = readyEmbedder()
            val fill = embedder?.let { embedCrop(it, patch, reference.maskInPatch) }
            if (fill != null) {
                reference.objectEmbedding?.let { obj ->
                    val baseline = reference.objectToContext ?: 0f
                    put(ScoreMetric.REAPPEARANCE, CandidateMetrics.reappearance(CandidateMetrics.cosine(fill, obj), baseline))
                }
                reference.contextEmbedding?.let {
                    put(ScoreMetric.CONTEXT, CandidateMetrics.cosine(fill, it).coerceIn(0f, 1f))
                }
            }
        }
        return CandidateScore(CandidateMetrics.combine(parts, config.scoreWeights), parts)
    }

    private suspend fun readyEmbedder(): ImageEmbedder? =
        embedders.firstOrNull { it.prepare() is ToolResult.Success }

    private suspend fun embedCrop(embedder: ImageEmbedder, source: Bitmap, rect: PixelRect): FloatArray? {
        if (rect.width <= 0 || rect.height <= 0) return null
        val crop = source.crop(rect)
        val result = embedder.embed(crop)
        if (crop !== source) crop.recycle()
        return (result as? ToolResult.Success)?.value
    }

    /**
     * Zonas vecinas pegadas a la marca, a izquierda, derecha, arriba y abajo. Son franjas angostas
     * ([fraction] del tamaño de la marca), no del tamaño completo: con objetos grandes, una zona del
     * mismo tamaño caería lejos (p. ej. sobre la persona detrás del pastel).
     */
    private fun neighbors(bounds: PixelRect, width: Int, height: Int, fraction: Float): List<PixelRect> {
        val dx = max(MIN_TILE, (bounds.width * fraction).roundToInt())
        val dy = max(MIN_TILE, (bounds.height * fraction).roundToInt())
        return listOf(
            PixelRect(bounds.left - dx, bounds.top, bounds.left, bounds.bottom),
            PixelRect(bounds.right, bounds.top, bounds.right + dx, bounds.bottom),
            PixelRect(bounds.left, bounds.top - dy, bounds.right, bounds.top),
            PixelRect(bounds.left, bounds.bottom, bounds.right, bounds.bottom + dy),
        ).map { it.clampTo(width, height) }.filter { it.width >= MIN_TILE && it.height >= MIN_TILE }
    }

    private fun PixelRect.shift(dx: Int, dy: Int) = PixelRect(left + dx, top + dy, right + dx, bottom + dy)

    private fun PixelRect.clampTo(width: Int, height: Int) = PixelRect(
        left.coerceIn(0, width), top.coerceIn(0, height), right.coerceIn(0, width), bottom.coerceIn(0, height),
    )

    private fun analysisSize(rect: PixelRect): Pair<Int, Int> {
        val scale = config.metricSize.toFloat() / max(rect.width, rect.height)
        if (scale >= 1f) return rect.width to rect.height
        return max(1, (rect.width * scale).roundToInt()) to max(1, (rect.height * scale).roundToInt())
    }

    private fun Bitmap.crop(rect: PixelRect): Bitmap = Bitmap.createBitmap(this, rect.left, rect.top, rect.width, rect.height)

    private fun smallPixels(bitmap: Bitmap, w: Int, h: Int): IntArray {
        val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val pixels = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        if (small !== bitmap) small.recycle()
        return pixels
    }

    /** Recorta y reduce. Ojo: si [rect] es la foto entera, createBitmap devuelve [source] y no se recicla. */
    private fun smallCrop(source: Bitmap, rect: PixelRect, w: Int, h: Int): IntArray {
        val crop = source.crop(rect)
        val pixels = smallPixels(crop, w, h)
        if (crop !== source) crop.recycle()
        return pixels
    }

    private companion object {
        /** Lado mínimo de una zona vecina para que valga la pena compararla. */
        const val MIN_TILE = 16
    }
}
