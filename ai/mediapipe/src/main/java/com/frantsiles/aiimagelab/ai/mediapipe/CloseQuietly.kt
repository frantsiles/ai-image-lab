package com.frantsiles.aiimagelab.ai.mediapipe

import android.util.Log

private const val TAG = "MediaPipeTools"

/**
 * Cierra una tarea de MediaPipe sin propagar errores. `close()` espera a que el grafo termine y
 * relanza cualquier error que el grafo haya acumulado (visto en el Honor 90: un desfase de
 * timestamps). Liberar memoria no debe tumbar la app: el error se registra y la tarea se descarta.
 */
internal fun AutoCloseable.closeQuietly(owner: String) {
    try {
        close()
    } catch (e: Exception) {
        Log.e(TAG, "Error al cerrar $owner; se descarta", e)
    }
}
