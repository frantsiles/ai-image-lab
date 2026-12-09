package com.frantsiles.aiimagelab.feature.generate

import com.frantsiles.aiimagelab.core.ai.ImageGenerator
import com.frantsiles.aiimagelab.core.ai.InferenceBackend

/**
 * Generadores disponibles, ordenados por las preferencias de [GenerateConfig]: primero la variante de
 * pesos y después el backend. Lo que no aparece en las preferencias va al final, en el orden recibido.
 */
internal class GeneratorCatalog(generators: Collection<ImageGenerator>, config: GenerateConfig) {

    val all: List<ImageGenerator> = generators.sortedWith(
        compareBy(
            { rank(config.variantPreference, it.variant) },
            { rank(config.backendPreference, it.backend) },
        ),
    )

    /** El preferido: la primera variante en su primer backend. */
    val default: ImageGenerator? get() = all.firstOrNull()

    val variants: List<String> = all.map { it.variant }.distinct()

    fun backends(variant: String?): List<InferenceBackend> =
        all.filter { it.variant == variant }.map { it.backend }.distinct()

    fun find(variant: String?, backend: InferenceBackend?): ImageGenerator? =
        all.firstOrNull { it.variant == variant && it.backend == backend }

    /** Al cambiar de variante se conserva el backend si la nueva lo tiene; si no, el preferido. */
    fun backendFor(variant: String, current: InferenceBackend?): InferenceBackend? =
        backends(variant).let { available -> current?.takeIf { it in available } ?: available.firstOrNull() }

    private fun <T> rank(preference: List<T>, value: T): Int =
        preference.indexOf(value).takeIf { it >= 0 } ?: Int.MAX_VALUE
}
