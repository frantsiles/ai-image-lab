package com.frantsiles.aiimagelab.core.image

import android.graphics.Bitmap
import android.net.Uri

/** Entrada y salida de imágenes del dispositivo. */
interface ImageRepository {
    /** Decodifica la imagen como Bitmap ARGB_8888 mutable, reducida a [ImageConfig.maxDecodeDimension]. */
    suspend fun load(uri: Uri): ImageResult<Bitmap>

    /** Guarda en la galería (Pictures/[ImageConfig.albumName]) y devuelve el Uri creado. */
    suspend fun saveToGallery(bitmap: Bitmap, displayName: String, format: ExportFormat): ImageResult<Uri>

    /**
     * Guarda una copia temporal (PNG, sin pérdida) en la caché de la app y devuelve su Uri.
     * Sirve para pasar una imagen de una pantalla a otra (p. ej. de generar al editor).
     */
    suspend fun saveTemporary(bitmap: Bitmap, name: String): ImageResult<Uri>
}

/** JPEG para fotos; PNG cuando hay transparencia (JPEG no tiene canal alfa). */
enum class ExportFormat(val extension: String, val mimeType: String, val compressFormat: Bitmap.CompressFormat) {
    JPEG("jpg", "image/jpeg", Bitmap.CompressFormat.JPEG),
    PNG("png", "image/png", Bitmap.CompressFormat.PNG),
}
