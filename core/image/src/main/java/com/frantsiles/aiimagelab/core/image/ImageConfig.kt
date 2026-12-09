package com.frantsiles.aiimagelab.core.image

/**
 * Parámetros del manejo de imágenes. Se inyecta con Hilt para poder cambiarlos sin tocar el código.
 *
 * @property maxDecodeDimension lado máximo al abrir una imagen; las más grandes se reducen
 *   para no agotar la memoria (una foto de 108 MP pesa ~430 MB como ARGB_8888).
 * @property jpegQuality calidad de exportación JPEG [0, 100].
 * @property albumName carpeta dentro de Pictures donde se guardan las exportaciones.
 * @property recentLimit cuántas fotos recientes se guardan; las más viejas se borran.
 * @property recentDirName carpeta dentro de los archivos privados de la app para las recientes.
 * @property recentThumbnailSize lado mayor de las miniaturas de recientes, en píxeles.
 * @property recentThumbnailQuality calidad WebP de las miniaturas [0, 100].
 * @property temporaryDirName carpeta dentro de la caché para las copias temporales entre pantallas.
 */
data class ImageConfig(
    val maxDecodeDimension: Int = 4096,
    val jpegQuality: Int = 95,
    val albumName: String = "AIImageLab",
    val recentLimit: Int = 12,
    val recentDirName: String = "recent",
    val recentThumbnailSize: Int = 256,
    val recentThumbnailQuality: Int = 80,
    val temporaryDirName: String = "handoff",
)
