package com.frantsiles.aiimagelab.core.ai.benchmark

/**
 * Parámetros de una medición.
 *
 * @property warmupRuns ejecuciones descartadas (compilación de shaders GPU, cachés, JIT).
 * @property measuredRuns ejecuciones que cuentan para las estadísticas.
 * @property inputSize lado de la imagen cuadrada de prueba, en píxeles.
 */
data class BenchmarkConfig(
    val warmupRuns: Int = 2,
    val measuredRuns: Int = 10,
    val inputSize: Int = 1024,
) {
    init {
        require(warmupRuns >= 0) { "warmupRuns no puede ser negativo" }
        require(measuredRuns > 0) { "measuredRuns debe ser mayor que cero" }
        require(inputSize > 0) { "inputSize debe ser mayor que cero" }
    }
}

/** Resultado de una medición, en milisegundos. */
data class BenchmarkStats(
    val runs: Int,
    val averageMs: Double,
    val medianMs: Double,
    val minMs: Double,
    val maxMs: Double,
) {
    companion object {
        private const val NANOS_PER_MILLI = 1_000_000.0

        fun fromNanos(samples: List<Long>): BenchmarkStats {
            require(samples.isNotEmpty()) { "Se necesita al menos una muestra" }
            val ms = samples.map { it / NANOS_PER_MILLI }.sorted()
            val mid = ms.size / 2
            val median = if (ms.size % 2 == 0) (ms[mid - 1] + ms[mid]) / 2 else ms[mid]
            return BenchmarkStats(ms.size, ms.average(), median, ms.first(), ms.last())
        }
    }
}

/**
 * Mide el tiempo de [block] según [config]. El reloj es inyectable para poder probarlo.
 */
class BenchmarkRunner(
    private val clockNanos: () -> Long = System::nanoTime,
) {
    suspend fun measure(config: BenchmarkConfig, block: suspend () -> Unit): BenchmarkStats {
        repeat(config.warmupRuns) { block() }
        val samples = List(config.measuredRuns) {
            val start = clockNanos()
            block()
            clockNanos() - start
        }
        return BenchmarkStats.fromNanos(samples)
    }
}
