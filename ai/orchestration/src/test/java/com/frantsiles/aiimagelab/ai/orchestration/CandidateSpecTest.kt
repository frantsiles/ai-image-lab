package com.frantsiles.aiimagelab.ai.orchestration

import org.junit.Assert.assertEquals
import org.junit.Test

class CandidateSpecTest {

    @Test
    fun `la etiqueta omite decimales cero y marca el espejo`() {
        assertEquals("LaMa · ×2", CandidateSpec("LaMa", 2f).label)
        assertEquals("LaMa · ×1.5 · espejo", CandidateSpec("LaMa", 1.5f, mirrored = true).label)
    }

    @Test
    fun `el plan por defecto no repite recetas`() {
        val plan = RemovalConfig.DEFAULT_PLAN
        assertEquals(plan.size, plan.distinct().size)
    }
}
