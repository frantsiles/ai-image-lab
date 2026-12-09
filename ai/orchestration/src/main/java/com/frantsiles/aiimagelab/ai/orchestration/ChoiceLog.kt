package com.frantsiles.aiimagelab.ai.orchestration

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import java.util.Locale
import javax.inject.Inject

/** Una elección del usuario entre candidatos de borrado. */
class ChoiceRecord(
    val candidates: List<Item>,
    val chosen: Int,
    /** El que recomendaba la puntuación automática, si había. */
    val recommended: Int?,
) {
    class Item(val spec: CandidateSpec, val durationMs: Long, val score: CandidateScore?)
}

/** Cuántas veces la recomendación automática coincidió con la elección del usuario. */
data class ChoiceStats(val total: Int, val withRecommendation: Int, val agreed: Int) {
    val agreement: Float? get() = if (withRecommendation == 0) null else agreed.toFloat() / withRecommendation
}

/**
 * Registro de qué candidato elige el usuario y qué recomendaba la puntuación. Es el dato para medir si
 * la puntuación automática acierta.
 */
interface ChoiceLog {
    fun record(record: ChoiceRecord)
    fun stats(): ChoiceStats
}

/** Lectura de las líneas del registro. Kotlin puro para poder probarlo. */
object ChoiceLogFormat {

    private val CHOSEN = Regex("\"chosen\":(-?\\d+)")
    private val RECOMMENDED = Regex("\"recommended\":(-?\\d+|null)")

    fun stats(lines: Sequence<String>): ChoiceStats {
        var total = 0
        var withRecommendation = 0
        var agreed = 0
        lines.filter { it.isNotBlank() }.forEach { line ->
            val chosen = CHOSEN.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: return@forEach
            total++
            val recommended = RECOMMENDED.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: return@forEach
            withRecommendation++
            if (recommended == chosen) agreed++
        }
        return ChoiceStats(total, withRecommendation, agreed)
    }

    fun line(record: ChoiceRecord, time: Instant): String {
        val items = record.candidates.joinToString(",") { item ->
            val parts = item.score?.parts?.entries?.joinToString(",") { (metric, value) -> "\"${metric.name}\":${fmt(value)}" }
            val score = item.score?.let { ""","score":${fmt(it.total)},"parts":{$parts}""" }.orEmpty()
            """{"label":"${item.spec.label}","model":"${item.spec.model}","contextScale":${item.spec.contextScale},""" +
                """"mirrored":${item.spec.mirrored},"ms":${item.durationMs}$score}"""
        }
        return """{"time":"$time","chosen":${record.chosen},"recommended":${record.recommended},"candidates":[$items]}"""
    }

    private fun fmt(value: Float) = String.format(Locale.ROOT, "%.4f", value)
}

/** Una línea JSON por elección en `files/lab/erase_choices.jsonl`. */
internal class FileChoiceLog @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ChoiceLog {

    private val file get() = File(context.filesDir, LOG_PATH)

    override fun record(record: ChoiceRecord) {
        file.apply { parentFile?.mkdirs() }.appendText(ChoiceLogFormat.line(record, Instant.now()) + "\n")
    }

    override fun stats(): ChoiceStats =
        if (!file.exists()) ChoiceStats(0, 0, 0) else file.useLines { ChoiceLogFormat.stats(it) }

    private companion object {
        const val LOG_PATH = "lab/erase_choices.jsonl"
    }
}
