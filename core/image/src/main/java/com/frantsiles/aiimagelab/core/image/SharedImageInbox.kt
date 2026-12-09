package com.frantsiles.aiimagelab.core.image

import android.net.Uri
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fotos que llegan desde otra app (Compartir en la galería). La Activity las deja aquí y el editor
 * las recoge: así el editor no depende de Intents y el envío no se pierde si el editor aún no existe.
 */
@Singleton
class SharedImageInbox @Inject constructor() {

    private val channel = Channel<List<Uri>>(Channel.BUFFERED)

    /** Cada envío se entrega una sola vez, al primer colector. */
    val arrivals: Flow<List<Uri>> = channel.receiveAsFlow()

    fun offer(uris: List<Uri>) {
        if (uris.isNotEmpty()) channel.trySend(uris)
    }
}
