package com.frantsiles.aiimagelab

import android.content.Intent
import android.net.Uri

/** Tipo MIME que acepta la app al compartir (también declarado en el manifest). */
private const val IMAGE_MIME_PREFIX = "image/"

/**
 * Fotos que trae un Intent de Compartir (una o varias); vacío si no es un envío de imágenes.
 * Lee EXTRA_STREAM y, si falta, el ClipData, donde Android también deja los Uri con su permiso.
 */
internal fun Intent.sharedImageUris(): List<Uri> {
    if (type?.startsWith(IMAGE_MIME_PREFIX) != true) return emptyList()
    val fromExtras = when (action) {
        Intent.ACTION_SEND -> listOfNotNull(getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE ->
            getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty().filterNotNull()
        else -> return emptyList()
    }
    if (fromExtras.isNotEmpty()) return fromExtras.distinct()
    val clip = clipData ?: return emptyList()
    return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }.distinct()
}
