package com.frantsiles.aiimagelab.core.image

import android.graphics.Bitmap
import android.net.Uri

/** Entrada y salida de imágenes del dispositivo. */
interface ImageRepository {
    /** Decodifica la imagen como Bitmap ARGB_8888 mutable, reducida a [ImageConfig.maxDecodeDimension]. */
    suspend fun load(uri: Uri): ImageResult<Bitmap>

    /** Guarda en la galería (Pictures/[ImageConfig.albumName]) y devuelve el Uri creado. */
    suspend fun saveToGallery(bitmap: Bitmap, displayName: String): ImageResult<Uri>
}
