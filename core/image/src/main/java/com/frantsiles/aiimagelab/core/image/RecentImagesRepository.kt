package com.frantsiles.aiimagelab.core.image

import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.flow.StateFlow

/** Una foto abierta hace poco, guardada como copia local de la app. */
data class RecentImage(
    val id: String,
    /** Uri de la copia local; se abre con [ImageRepository.load] como cualquier otra. */
    val uri: Uri,
    val openedAtMillis: Long,
)

/**
 * Fotos abiertas hace poco, para volver a probar sin pasar por el selector.
 *
 * Guarda una copia de cada foto en el almacenamiento privado de la app: los Uri del selector
 * y los que llegan al compartir desde la galería solo dan permiso temporal de lectura.
 */
interface RecentImagesRepository {
    /** La más reciente primero, como máximo [ImageConfig.recentLimit]. */
    val recents: StateFlow<List<RecentImage>>

    /** Copia la foto (si no estaba ya) y la pone al frente. */
    suspend fun add(source: Uri): ImageResult<RecentImage>

    /** Pone al frente una foto que ya está en recientes; null si ya no existe. */
    suspend fun touch(id: String): RecentImage?

    /** Miniatura de [ImageConfig.recentThumbnailSize] de lado; se genera al agregar la foto. */
    suspend fun thumbnail(id: String): ImageResult<Bitmap>

    suspend fun remove(id: String)

    suspend fun clear()
}
