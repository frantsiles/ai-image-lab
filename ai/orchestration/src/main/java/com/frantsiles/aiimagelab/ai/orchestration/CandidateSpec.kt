package com.frantsiles.aiimagelab.ai.orchestration

import java.util.Locale

/**
 * Receta de un candidato de borrado. Los modelos de inpainting son deterministas (misma entrada,
 * mismo resultado), así que las variantes salen de cambiar lo que reciben, no de una semilla.
 *
 * @property model nombre corto del modelo ([com.frantsiles.aiimagelab.core.ai.ImageTool.modelName]).
 * @property contextScale cuánto contexto alrededor de la marca (2 = el doble de su tamaño).
 * @property mirrored si se rellena la imagen espejada y luego se devuelve a su orientación.
 *   Cambia lo que el modelo ve a izquierda y derecha y da otro relleno igual de válido.
 */
data class CandidateSpec(
    val model: String,
    val contextScale: Float,
    val mirrored: Boolean = false,
) {
    /** Etiqueta corta para la interfaz y el registro, p. ej. "LaMa · ×2 · espejo". */
    val label: String
        get() = buildList {
            add(model)
            add("×" + String.format(Locale.ROOT, "%.1f", contextScale).removeSuffix(".0"))
            if (mirrored) add("espejo")
        }.joinToString(" · ")
}
