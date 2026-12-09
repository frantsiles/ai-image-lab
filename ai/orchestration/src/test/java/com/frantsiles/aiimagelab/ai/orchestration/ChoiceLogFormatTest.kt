package com.frantsiles.aiimagelab.ai.orchestration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ChoiceLogFormatTest {

    private fun record(chosen: Int, recommended: Int?) = ChoiceRecord(
        candidates = listOf(
            ChoiceRecord.Item(CandidateSpec("LaMa", 2f), 900, CandidateScore(0.8f, mapOf(ScoreMetric.SEAM to 0.9f))),
            ChoiceRecord.Item(CandidateSpec("MI-GAN", 2f), 250, null),
        ),
        chosen = chosen,
        recommended = recommended,
    )

    @Test
    fun `las estadisticas cuentan aciertos solo donde habia recomendacion`() {
        val now = Instant.parse("2026-12-08T20:00:00Z")
        val lines = sequenceOf(
            ChoiceLogFormat.line(record(chosen = 0, recommended = 0), now),
            ChoiceLogFormat.line(record(chosen = 1, recommended = 0), now),
            ChoiceLogFormat.line(record(chosen = 1, recommended = null), now),
            "",
        )
        assertEquals(ChoiceStats(total = 3, withRecommendation = 2, agreed = 1), ChoiceLogFormat.stats(lines))
    }

    @Test
    fun `lee las lineas de la fase 1, que no tenian recomendacion`() {
        val old = """{"time":"2026-12-08T19:00:00Z","chosen":2,"candidates":[]}"""
        assertEquals(ChoiceStats(1, 0, 0), ChoiceLogFormat.stats(sequenceOf(old)))
        assertNull(ChoiceStats(1, 0, 0).agreement)
    }

    @Test
    fun `la linea incluye puntajes con punto decimal`() {
        val line = ChoiceLogFormat.line(record(0, 0), Instant.parse("2026-12-08T20:00:00Z"))
        assertEquals(true, line.contains("\"score\":0.8000"))
        assertEquals(true, line.contains("\"SEAM\":0.9000"))
    }
}
