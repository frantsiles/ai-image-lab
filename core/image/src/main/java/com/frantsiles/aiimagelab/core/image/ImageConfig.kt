package com.frantsiles.aiimagelab.core.image

/**
 * Parámetros del manejo de imágenes. Se inyecta con Hilt para poder cambiarlos sin tocar el código.
 *
 * @property maxDecodeDimension lado máximo al abrir una imagen; las más grandes se reducen
 *   para no agotar la memoria (una foto de 108 MP pesa ~430 MB como ARGB_8888).
 * @property jpegQuality calidad de exportación JPEG [0, 100].
 * @property albumName carpeta dentro de Pictures donde se guardan las exportaciones.
 */
data class ImageConfig(
    val maxDecodeDimension: Int = 4096,
    val jpegQuality: Int = 95,
    val albumName: String = "AIImageLab",
)
