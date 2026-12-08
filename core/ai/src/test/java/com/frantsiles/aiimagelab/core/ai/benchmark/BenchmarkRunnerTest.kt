package com.frantsiles.aiimagelab.core.ai.benchmark

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class BenchmarkRunnerTest {

    @Test
    fun `descarta el calentamiento y mide solo las corridas pedidas`() = runTest {
        // Cada corrida "tarda" lo que diga la lista; el reloj avanza al ejecutar el bloque
        val durationsMs = ArrayDeque(listOf(500L, 500L, 10L, 30L, 20L))
        var now = 0L
        var calls = 0
        val runner = BenchmarkRunner(clockNanos = { now })

        val stats = runner.measure(BenchmarkConfig(warmupRuns = 2, measuredRuns = 3)) {
            calls++
            now += durationsMs.removeFirst() * 1_000_000
        }

        assertEquals(5, calls)
        assertEquals(3, stats.runs)
        assertEquals(20.0, stats.averageMs, 1e-9)
        assertEquals(20.0, stats.medianMs, 1e-9)
        assertEquals(10.0, stats.minMs, 1e-9)
        assertEquals(30.0, stats.maxMs, 1e-9)
    }

    @Test
    fun `la mediana con cantidad par promedia los dos centrales`() {
        val stats = BenchmarkStats.fromNanos(listOf(4_000_000L, 1_000_000L, 3_000_000L, 2_000_000L))
        assertEquals(2.5, stats.medianMs, 1e-9)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rechaza cero corridas medidas`() {
        BenchmarkConfig(measuredRuns = 0)
    }
}
