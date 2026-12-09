package com.frantsiles.aiimagelab.core.image

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

/** Implementación con ImageDecoder y MediaStore (no requiere permisos de almacenamiento en API 29+). */
internal class MediaStoreImageRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val config: ImageConfig,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ImageRepository {

    override suspend fun load(uri: Uri): ImageResult<Bitmap> = withContext(ioDispatcher) {
        runCatchingImage(ImageError::DecodeFailed) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                // Software + mutable: necesario para editar y para pasar píxeles a los modelos
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = true
                val longest = max(info.size.width, info.size.height)
                if (longest > config.maxDecodeDimension) {
                    val scale = config.maxDecodeDimension.toFloat() / longest
                    decoder.setTargetSize(
                        (info.size.width * scale).roundToInt(),
                        (info.size.height * scale).roundToInt(),
                    )
                }
            }
        }
    }

    override suspend fun saveToGallery(
        bitmap: Bitmap,
        displayName: String,
        format: ExportFormat,
    ): ImageResult<Uri> =
        withContext(ioDispatcher) {
            runCatchingImage(ImageError::SaveFailed) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "$displayName.${format.extension}")
                    put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/${config.albumName}",
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val uri = checkNotNull(resolver.insert(collection, values)) { "MediaStore no creó el registro" }
                try {
                    resolver.openOutputStream(uri).use { out ->
                        checkNotNull(out) { "No se pudo abrir el archivo de salida" }
                        // PNG ignora la calidad: siempre es sin pérdida
                        check(bitmap.compress(format.compressFormat, config.jpegQuality, out)) {
                            "Falló la compresión ${format.name}"
                        }
                    }
                    // Publica el archivo en la galería una vez escrito por completo
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    uri
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }
            }
        }

    override suspend fun saveTemporary(bitmap: Bitmap, name: String): ImageResult<Uri> =
        withContext(ioDispatcher) {
            runCatchingImage(ImageError::SaveFailed) {
                val dir = File(context.cacheDir, config.temporaryDirName).apply { mkdirs() }
                val file = File(dir, "$name.${ExportFormat.PNG.extension}")
                file.outputStream().use { out ->
                    check(bitmap.compress(ExportFormat.PNG.compressFormat, config.jpegQuality, out)) {
                        "Falló la compresión PNG"
                    }
                }
                Uri.fromFile(file)
            }
        }

    private inline fun <T> runCatchingImage(
        toError: (Throwable) -> ImageError,
        block: () -> T,
    ): ImageResult<T> = try {
        ImageResult.Success(block())
    } catch (e: OutOfMemoryError) {
        ImageResult.Failure(ImageError.OutOfMemory)
    } catch (e: Exception) {
        ImageResult.Failure(toError(e))
    }

}
