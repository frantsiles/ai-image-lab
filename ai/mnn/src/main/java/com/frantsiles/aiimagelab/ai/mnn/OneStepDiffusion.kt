package com.frantsiles.aiimagelab.ai.mnn

import java.util.Random
import kotlin.math.sqrt

/**
 * Matemática de un modelo destilado a un paso (SDXS), sin dependencias de Android.
 *
 * Con predicción de ruido (épsilon) y un solo paso desde t, el scheduler Euler se reduce a
 * x0 = (xₜ − √(1−ᾱₜ)·ε) / √ᾱₜ, donde xₜ es el ruido inicial (la entrada de la UNet ya escalada).
 */
object OneStepDiffusion {

    /** Parámetros del scheduler de entrenamiento (los de SD 1.x: `scaled_linear`). */
    data class Schedule(
        val trainSteps: Int = 1000,
        val betaStart: Double = 0.00085,
        val betaEnd: Double = 0.012,
    )

    /** ᾱₜ: producto acumulado de (1 − βᵢ) hasta el paso [timestep], con βᵢ lineales en raíz. */
    fun alphaBar(timestep: Int, schedule: Schedule = Schedule()): Double {
        require(timestep in 0 until schedule.trainSteps) { "Paso fuera de rango: $timestep" }
        val start = sqrt(schedule.betaStart)
        val end = sqrt(schedule.betaEnd)
        var product = 1.0
        for (i in 0..timestep) {
            val beta = start + (end - start) * i / (schedule.trainSteps - 1)
            product *= 1.0 - beta * beta
        }
        return product
    }

    /** Ruido gaussiano reproducible: la misma semilla da la misma imagen. */
    fun noise(size: Int, seed: Long): FloatArray {
        val random = Random(seed)
        return FloatArray(size) { random.nextGaussian().toFloat() }
    }

    /** Latente limpio a partir del ruido inicial y la predicción de ruido de la UNet. */
    fun predictOriginal(noise: FloatArray, predictedNoise: FloatArray, alphaBar: Double): FloatArray {
        require(noise.size == predictedNoise.size) { "Tamaños distintos: ${noise.size} y ${predictedNoise.size}" }
        val signal = sqrt(alphaBar).toFloat()
        val noiseScale = sqrt(1.0 - alphaBar).toFloat()
        return FloatArray(noise.size) { i -> (noise[i] - noiseScale * predictedNoise[i]) / signal }
    }

    /**
     * Convierte la salida del decodificador (planar RGB, [3, H, W], valores 0..1) a píxeles ARGB
     * opacos, listos para `Bitmap.setPixels`.
     */
    fun planarToArgb(planar: FloatArray, width: Int, height: Int): IntArray {
        val plane = width * height
        require(planar.size == 3 * plane) { "Se esperaban ${3 * plane} valores y llegaron ${planar.size}" }
        return IntArray(plane) { i ->
            val r = toByte(planar[i])
            val g = toByte(planar[plane + i])
            val b = toByte(planar[2 * plane + i])
            OPAQUE or (r shl 16) or (g shl 8) or b
        }
    }

    private fun toByte(value: Float): Int = (value.coerceIn(0f, 1f) * MAX_CHANNEL + 0.5f).toInt()

    private const val MAX_CHANNEL = 255f
    private const val OPAQUE = 0xFF shl 24
}
