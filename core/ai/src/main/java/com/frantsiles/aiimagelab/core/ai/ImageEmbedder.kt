package com.frantsiles.aiimagelab.core.ai

import android.graphics.Bitmap

/**
 * Convierte una imagen en un vector que resume su contenido visual. Dos imágenes parecidas dan
 * vectores con similitud coseno alta. Se usa para juzgar candidatos de borrado: si el relleno se
 * parece al objeto borrado, o si combina con lo que lo rodea.
 */
interface ImageEmbedder {
    val id: String
    val displayName: String
    val backend: InferenceBackend
    val runtime: String

    suspend fun prepare(): ToolResult<Unit>

    /** Vector normalizado (norma L2 = 1) de [image]. No modifica ni recicla [image]. */
    suspend fun embed(image: Bitmap): ToolResult<FloatArray>

    suspend fun release()
}
