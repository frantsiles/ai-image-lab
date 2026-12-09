package com.frantsiles.aiimagelab.core.ai

import android.graphics.Bitmap
import com.frantsiles.aiimagelab.core.image.MaskStroke

/**
 * Convierte las marcas aproximadas del usuario (trazos sobre el objeto) en la máscara exacta del
 * objeto. Es la "máscara inteligente": el usuario raya a grandes rasgos y el modelo encuentra el contorno.
 */
interface MaskRefiner {
    val id: String
    val displayName: String
    val backend: InferenceBackend
    val runtime: String

    suspend fun prepare(): ToolResult<Unit>

    /**
     * @param positive trazos sobre el objeto ("esto sí"), en coordenadas normalizadas de [image].
     * @param negative trazos sobre lo que no es el objeto ("esto no"); pueden ir vacíos.
     * @return máscara ARGB del tamaño de [image]: alfa 255 en el objeto, 0 fuera.
     */
    suspend fun refine(
        image: Bitmap,
        positive: List<MaskStroke>,
        negative: List<MaskStroke> = emptyList(),
    ): ToolResult<Bitmap>

    suspend fun release()
}
