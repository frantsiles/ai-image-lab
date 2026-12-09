package com.frantsiles.aiimagelab.ai.orchestration

import android.graphics.Bitmap
import android.os.SystemClock
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.MaskRefiner
import com.frantsiles.aiimagelab.core.ai.ToolError
import com.frantsiles.aiimagelab.core.ai.ToolParams
import com.frantsiles.aiimagelab.core.ai.ToolRegistry
import com.frantsiles.aiimagelab.core.ai.ToolResult
import com.frantsiles.aiimagelab.core.ai.ToolTask
import com.frantsiles.aiimagelab.core.image.DefaultDispatcher
import com.frantsiles.aiimagelab.core.image.ImageProcessor
import com.frantsiles.aiimagelab.core.image.InpaintRegion
import com.frantsiles.aiimagelab.core.image.MaskGeometry
import com.frantsiles.aiimagelab.core.image.MaskStroke
import com.frantsiles.aiimagelab.core.image.PixelRect
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/** Un relleno ya generado. Solo guarda la zona que cambió, no la foto entera. */
class EraseCandidate(
    val spec: CandidateSpec,
    val patch: Bitmap,
    val rect: PixelRect,
    val durationMs: Long,
    val backend: InferenceBackend,
    /** Puntaje automático; null si no se pudo calcular. */
    val score: CandidateScore? = null,
)

/**
 * Máscara ajustada al objeto.
 *
 * @property hint qué indicación dio el mejor ajuste (para el laboratorio).
 * @property iou coincidencia con lo que pintó el usuario.
 */
class SmartMaskResult(val mask: Bitmap, val hint: String, val iou: Float)

sealed interface CandidateEvent {
    data class Started(val index: Int, val total: Int, val spec: CandidateSpec) : CandidateEvent
    class Ready(val index: Int, val candidate: EraseCandidate) : CandidateEvent
    data class Failed(val index: Int, val spec: CandidateSpec, val error: ToolError) : CandidateEvent
    /** El candidato [index] salió igual al [sameAs]: se descarta y no cuenta en la puntuación. */
    data class Duplicate(val index: Int, val sameAs: Int) : CandidateEvent
    /**
     * Todos terminaron. [recommended] es el de mayor puntaje, o null si ninguno se pudo puntuar o si
     * hay empate (los dos primeros están a menos de [RemovalConfig.minScoreGap]).
     */
    data class Ranked(val recommended: Int?, val tie: Boolean) : CandidateEvent
}

/**
 * Orquesta el borrado de objetos: máscara inteligente, varios candidatos con distintos modelos y
 * ajustes, y registro de cuál elige el usuario. Solo usa contratos de `core:ai`.
 */
@Singleton
class ObjectRemovalOrchestrator @Inject internal constructor(
    private val registry: ToolRegistry,
    private val refiners: Set<@JvmSuppressWildcards MaskRefiner>,
    private val processor: ImageProcessor,
    private val config: RemovalConfig,
    private val choiceLog: ChoiceLog,
    private val scorer: CandidateScorer,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) {
    val hasSmartMask: Boolean get() = refiners.isNotEmpty()
    val plan: List<CandidateSpec> get() = config.plan

    /**
     * Convierte los trazos en la máscara exacta del objeto.
     *
     * Prueba varias formas de indicarle al modelo qué es el objeto y se queda con la que más coincide
     * con lo pintado (IoU). El resultado se recorta a lo pintado (con algo de holgura) para que nunca
     * se extienda a algo que el usuario no marcó, y luego se agranda un poco para incluir borde y sombra.
     */
    suspend fun smartMask(
        image: Bitmap,
        strokes: List<MaskStroke>,
        backends: List<InferenceBackend>,
    ): ToolResult<SmartMaskResult> {
        var lastError: ToolError = ToolError.BackendUnavailable(backends.firstOrNull() ?: InferenceBackend.GPU, "sin refinador")
        for (refiner in refiners.filter { it.backend in backends }.sortedBy { backends.indexOf(it.backend) }) {
            val prepared = refiner.prepare()
            if (prepared is ToolResult.Failure) {
                lastError = prepared.error
                if (prepared.error is ToolError.BackendUnavailable) continue else break
            }
            return refineWithHints(refiner, image, strokes)
        }
        return ToolResult.Failure(lastError)
    }

    private suspend fun refineWithHints(
        refiner: MaskRefiner,
        image: Bitmap,
        strokes: List<MaskStroke>,
    ): ToolResult<SmartMaskResult> {
        val painted = withContext(dispatcher) { processor.rasterizeMask(image.width, image.height, strokes) }
        val paintedSmall = withContext(dispatcher) { smallPixels(painted) }
        val (sw, sh) = metricDims(image)
        val bounds = InpaintRegion.maskBounds(paintedSmall, sw, sh)
            ?: return ToolResult.Failure(ToolError.MaskRequired)
        val ring = MaskStroke(MaskGeometry.ring(bounds, sw, sh, config.ringMargin, config.ringPointsPerSide), 0f)
        val center = MaskGeometry.centroid(paintedSmall, sw, sh)?.let { MaskStroke(listOf(it), 0f) }

        val attempts = buildList {
            add(HintAttempt("trazos + anillo", strokes, listOf(ring)))
            if (center != null) add(HintAttempt("centro + anillo", listOf(center), listOf(ring)))
            add(HintAttempt("trazos", strokes, emptyList()))
        }
        var best: Bitmap? = null
        var bestIou = -1f
        var bestLabel = ""
        var lastError: ToolError = ToolError.MaskRequired
        for (attempt in attempts) {
            when (val result = refiner.refine(image, attempt.positive, attempt.negative)) {
                is ToolResult.Success -> {
                    val iou = withContext(dispatcher) { MaskGeometry.iou(smallPixels(result.value), paintedSmall) }
                    if (iou > bestIou) {
                        best?.recycle()
                        best = result.value
                        bestIou = iou
                        bestLabel = attempt.label
                    } else {
                        result.value.recycle()
                    }
                }
                is ToolResult.Failure -> lastError = result.error
            }
        }
        val chosen = best ?: return ToolResult.Failure(lastError)
        if (bestIou < config.minIou) {
            chosen.recycle()
            return ToolResult.Failure(
                ToolError.Failed(IllegalStateException("el ajuste no coincide con lo marcado; usa los trazos tal cual")),
            )
        }
        return withContext(dispatcher) {
            val longest = max(image.width, image.height)
            val solid = fillGaps(chosen)
            val limit = processor.dilateMask(painted, longest * config.limitFraction)
            val trimmed = processor.intersectMasks(solid, limit)
            val radius = max(config.minDilation, longest * config.dilationFraction)
            val dilated = processor.dilateMask(trimmed, radius)
            listOf(painted, limit, trimmed, chosen, solid).distinct().forEach { it.recycle() }
            ToolResult.Success(SmartMaskResult(dilated, bestLabel, bestIou))
        }
    }

    /**
     * Cierra franjas angostas y rellena huecos interiores de la máscara. Los segmentadores suelen dejar
     * fuera partes oscuras del objeto (p. ej. chorreados de chocolate); si quedan como huecos, el modelo
     * de borrado las trata como fondo a conservar y deja un "fantasma". Se trabaja a resolución reducida
     * y el resultado se une a la máscara fina, que conserva el detalle del contorno.
     */
    private fun fillGaps(mask: Bitmap): Bitmap {
        val scale = config.morphologySize.toFloat() / max(mask.width, mask.height)
        val w = max(1, (mask.width * scale).roundToInt())
        val h = max(1, (mask.height * scale).roundToInt())
        val small = Bitmap.createScaledBitmap(mask, w, h, true)
        val pixels = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        if (small !== mask) small.recycle()
        val radius = max(1, (max(w, h) * config.closeFraction).roundToInt())
        val closed = MaskGeometry.fillHoles(MaskGeometry.close(MaskGeometry.toBooleans(pixels), w, h, radius), w, h)
        val solidSmall = Bitmap.createBitmap(MaskGeometry.toPixels(closed), w, h, Bitmap.Config.ARGB_8888)
        val solid = Bitmap.createScaledBitmap(solidSmall, mask.width, mask.height, true)
        if (solid !== solidSmall) solidSmall.recycle()
        val union = processor.unionMasks(mask, solid)
        solid.recycle()
        return union
    }

    /** Versión reducida del parche para comparar candidatos entre sí. */
    private fun fingerprint(patch: Bitmap): IntArray {
        val small = Bitmap.createScaledBitmap(patch, FINGERPRINT_SIZE, FINGERPRINT_SIZE, true)
        val pixels = IntArray(FINGERPRINT_SIZE * FINGERPRINT_SIZE)
            .also { small.getPixels(it, 0, FINGERPRINT_SIZE, 0, 0, FINGERPRINT_SIZE, FINGERPRINT_SIZE) }
        if (small !== patch) small.recycle()
        return pixels
    }

    private class HintAttempt(val label: String, val positive: List<MaskStroke>, val negative: List<MaskStroke>)

    private fun metricDims(image: Bitmap): Pair<Int, Int> {
        val scale = config.metricSize.toFloat() / max(image.width, image.height)
        return max(1, (image.width * scale).roundToInt()) to max(1, (image.height * scale).roundToInt())
    }

    /** Píxeles de la máscara reducida a [RemovalConfig.metricSize], para medir rápido. */
    private fun smallPixels(mask: Bitmap): IntArray {
        val (w, h) = metricDims(mask)
        val small = Bitmap.createScaledBitmap(mask, w, h, true)
        val pixels = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        if (small !== mask) small.recycle()
        return pixels
    }

    /**
     * Genera los candidatos del plan uno por uno y los emite a medida que terminan, para que la
     * interfaz los muestre sin esperar al último. Un candidato que falla no detiene a los demás.
     */
    fun candidates(image: Bitmap, mask: Bitmap, backends: List<InferenceBackend>): Flow<CandidateEvent> = flow {
        val maskPixels = IntArray(mask.width * mask.height).also { mask.getPixels(it, 0, mask.width, 0, 0, mask.width, mask.height) }
        val bounds = InpaintRegion.maskBounds(maskPixels, mask.width, mask.height)
        if (bounds == null) {
            config.plan.forEachIndexed { i, spec -> emit(CandidateEvent.Failed(i, spec, ToolError.MaskRequired)) }
            return@flow
        }
        val margin = (max(image.width, image.height) * config.patchMarginFraction).roundToInt()
        val rect = InpaintRegion.expand(bounds, margin, image.width, image.height)
        // La imagen y la máscara espejadas se calculan una sola vez, si algún candidato las usa
        val mirroredInputs by lazy { processor.flipHorizontal(image) to processor.flipHorizontal(mask) }
        val reference = scorer.reference(image, mask, rect, bounds)
        val scores = mutableMapOf<Int, Float>()
        val fingerprints = mutableMapOf<Int, IntArray>()

        config.plan.forEachIndexed { index, spec ->
            emit(CandidateEvent.Started(index, config.plan.size, spec))
            val (input, inputMask) = if (spec.mirrored) mirroredInputs else image to mask
            val event = generate(index, spec, input, inputMask, rect, backends)
            if (event is CandidateEvent.Ready) {
                val fingerprint = fingerprint(event.candidate.patch)
                val sameAs = fingerprints.entries.firstOrNull { (_, other) ->
                    CandidateMetrics.meanAbsDiff(fingerprint, other) < config.duplicateThreshold
                }?.key
                if (sameAs != null) {
                    event.candidate.patch.recycle()
                    emit(CandidateEvent.Duplicate(index, sameAs))
                } else {
                    fingerprints[index] = fingerprint
                    val score = scorer.score(reference, event.candidate.patch)
                    scores[index] = score.total
                    emit(CandidateEvent.Ready(index, event.candidate.withScore(score)))
                }
            } else {
                emit(event)
            }
        }
        if (config.plan.any { it.mirrored }) mirroredInputs.let { (i, m) -> i.recycle(); m.recycle() }
        val ranking = scores.entries.sortedByDescending { it.value }
        val tie = ranking.size >= 2 && ranking[0].value - ranking[1].value < config.minScoreGap
        emit(CandidateEvent.Ranked(recommended = ranking.firstOrNull()?.key.takeUnless { tie }, tie = tie))
    }.flowOn(dispatcher)

    /** Foto completa con el relleno del candidato aplicado. */
    suspend fun compose(image: Bitmap, candidate: EraseCandidate): Bitmap = withContext(dispatcher) {
        processor.pastePatch(image, candidate.patch, candidate.rect.left, candidate.rect.top)
    }

    /**
     * @param chosenIndex y [recommendedIndex] son posiciones dentro de [candidates].
     */
    fun recordChoice(candidates: List<EraseCandidate>, chosenIndex: Int, recommendedIndex: Int?) {
        choiceLog.record(
            ChoiceRecord(
                candidates = candidates.map { ChoiceRecord.Item(it.spec, it.durationMs, it.score) },
                chosen = chosenIndex,
                recommended = recommendedIndex,
            ),
        )
    }

    fun choiceStats(): ChoiceStats = choiceLog.stats()

    private companion object {
        const val FINGERPRINT_SIZE = 64
    }

    private fun EraseCandidate.withScore(score: CandidateScore) =
        EraseCandidate(spec, patch, rect, durationMs, backend, score)

    private suspend fun generate(
        index: Int,
        spec: CandidateSpec,
        input: Bitmap,
        mask: Bitmap,
        rect: PixelRect,
        backends: List<InferenceBackend>,
    ): CandidateEvent {
        val tools = ToolSelector.select(registry.tools, ToolTask.INPAINTING, spec.model, backends)
        var lastError: ToolError = ToolError.ModelNotFound(spec.model)
        for (tool in tools) {
            val prepared = tool.prepare()
            if (prepared is ToolResult.Failure) {
                lastError = prepared.error
                if (prepared.error is ToolError.BackendUnavailable) continue else break
            }
            val start = SystemClock.elapsedRealtime()
            when (val result = tool.process(input, mask, ToolParams(contextScale = spec.contextScale))) {
                is ToolResult.Success -> {
                    val elapsed = SystemClock.elapsedRealtime() - start
                    val full = if (spec.mirrored) processor.flipHorizontal(result.value).also { result.value.recycle() }
                    else result.value
                    val patch = Bitmap.createBitmap(full, rect.left, rect.top, rect.width, rect.height)
                    if (patch !== full) full.recycle()
                    return CandidateEvent.Ready(index, EraseCandidate(spec, patch, rect, elapsed, tool.backend))
                }
                is ToolResult.Failure -> {
                    lastError = result.error
                    break
                }
            }
        }
        return CandidateEvent.Failed(index, spec, lastError)
    }
}
