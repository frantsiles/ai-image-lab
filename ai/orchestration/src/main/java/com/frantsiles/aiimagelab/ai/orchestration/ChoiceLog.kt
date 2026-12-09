package com.frantsiles.aiimagelab.ai.orchestration

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import javax.inject.Inject

/**
 * Registro de qué candidato elige el usuario. Es el dato que permite, más adelante, comprobar si una
 * puntuación automática coincide con lo que una persona considera mejor.
 */
interface ChoiceLog {
    fun record(candidates: List<CandidateSpec>, chosenIndex: Int, durationsMs: List<Long>)
}

/** Una línea JSON por elección en `files/lab/erase_choices.jsonl`. */
internal class FileChoiceLog @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ChoiceLog {

    override fun record(candidates: List<CandidateSpec>, chosenIndex: Int, durationsMs: List<Long>) {
        val file = File(context.filesDir, LOG_PATH).apply { parentFile?.mkdirs() }
        val items = candidates.mapIndexed { i, spec ->
            """{"label":"${spec.label}","model":"${spec.model}","contextScale":${spec.contextScale},""" +
                """"mirrored":${spec.mirrored},"ms":${durationsMs.getOrNull(i) ?: -1}}"""
        }
        val line = """{"time":"${Instant.now()}","chosen":$chosenIndex,"candidates":[${items.joinToString(",")}]}"""
        file.appendText(line + "\n")
    }

    private companion object {
        const val LOG_PATH = "lab/erase_choices.jsonl"
    }
}
