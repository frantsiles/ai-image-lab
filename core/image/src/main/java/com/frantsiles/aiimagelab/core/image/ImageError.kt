package com.frantsiles.aiimagelab.core.image

/** Errores de imagen traducidos a tipos propios: las excepciones no salen de esta capa. */
sealed interface ImageError {
    data class DecodeFailed(val cause: Throwable) : ImageError
    data class SaveFailed(val cause: Throwable) : ImageError
    /** No se pudo copiar la foto al almacenamiento de la app (recientes). */
    data class StorageFailed(val cause: Throwable) : ImageError
    data object OutOfMemory : ImageError
}

sealed interface ImageResult<out T> {
    data class Success<T>(val value: T) : ImageResult<T>
    data class Failure(val error: ImageError) : ImageResult<Nothing>
}
