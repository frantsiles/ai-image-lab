package com.frantsiles.aiimagelab.core.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Recientes en `files/<recentDirName>/`: `<id>.img` (bytes originales), `<id>.thumb` (miniatura WebP)
 * e `index.tsv` con el orden. El id es el SHA-256 del contenido.
 */
internal class FileRecentImagesRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val config: ImageConfig,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : RecentImagesRepository {

    private val dir by lazy { File(context.filesDir, config.recentDirName) }
    private val indexFile get() = File(dir, INDEX_FILE)

    /** Serializa el acceso a la carpeta: agregar y quitar a la vez dejaría el índice desfasado. */
    private val mutex = Mutex()
    private var entries: List<RecentEntry> = emptyList()

    private val _recents = MutableStateFlow<List<RecentImage>>(emptyList())
    override val recents: StateFlow<List<RecentImage>> = _recents.asStateFlow()

    // Vive lo mismo que la app (singleton): no necesita cancelarse
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    init {
        scope.launch { mutex.withLock { loadIndex() } }
    }

    override suspend fun add(source: Uri): ImageResult<RecentImage> = withContext(ioDispatcher) {
        mutex.withLock {
            try {
                val id = copyToStore(source)
                if (!thumbFile(id).exists()) writeThumbnail(id)
                ImageResult.Success(touchLocked(id))
            } catch (e: OutOfMemoryError) {
                ImageResult.Failure(ImageError.OutOfMemory)
            } catch (e: Exception) {
                ImageResult.Failure(ImageError.StorageFailed(e))
            }
        }
    }

    override suspend fun touch(id: String): RecentImage? = withContext(ioDispatcher) {
        mutex.withLock {
            if (entries.none { it.id == id } || !imageFile(id).exists()) null else touchLocked(id)
        }
    }

    override suspend fun thumbnail(id: String): ImageResult<Bitmap> = withContext(ioDispatcher) {
        try {
            val file = thumbFile(id)
            if (!file.exists()) mutex.withLock { writeThumbnail(id) }
            ImageResult.Success(ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)))
        } catch (e: Exception) {
            ImageResult.Failure(ImageError.DecodeFailed(e))
        }
    }

    override suspend fun remove(id: String) = withContext(ioDispatcher) {
        mutex.withLock {
            deleteFiles(id)
            entries = RecentIndex.remove(entries, id)
            saveIndex()
        }
    }

    override suspend fun clear() = withContext(ioDispatcher) {
        mutex.withLock {
            dir.deleteRecursively()
            entries = emptyList()
            publish()
        }
    }

    /** Lee el índice, descarta entradas sin archivo y borra lo que quedó fuera (p. ej. copias a medias). */
    private fun loadIndex() {
        val stored = runCatching { RecentIndex.parse(indexFile.readText()) }.getOrDefault(emptyList())
        entries = stored.filter { imageFile(it.id).exists() }.take(config.recentLimit)
        val keep = entries.flatMap { listOf(imageFile(it.id).name, thumbFile(it.id).name) }.toSet() + INDEX_FILE
        dir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
        if (entries != stored) saveIndex() else publish()
    }

    /** Copia los bytes tal cual (sin recomprimir) y devuelve el hash, que pasa a ser el id. */
    private fun copyToStore(source: Uri): String {
        dir.mkdirs()
        val temp = File.createTempFile(TEMP_PREFIX, null, dir)
        try {
            val digest = MessageDigest.getInstance(HASH_ALGORITHM)
            val input = checkNotNull(context.contentResolver.openInputStream(source)) { "No se pudo leer $source" }
            DigestInputStream(input, digest).use { stream ->
                temp.outputStream().use { stream.copyTo(it) }
            }
            val id = digest.digest().joinToString("") { "%02x".format(it) }
            val target = imageFile(id)
            if (target.exists()) temp.delete() else check(temp.renameTo(target)) { "No se pudo guardar la copia" }
            return id
        } finally {
            temp.delete()
        }
    }

    /** Si la copia no se puede decodificar no es una imagen: se borra para no dejarla en recientes. */
    private fun writeThumbnail(id: String) {
        val thumb = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(imageFile(id))) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val scale = config.recentThumbnailSize.toFloat() / max(info.size.width, info.size.height)
                if (scale < 1f) {
                    decoder.setTargetSize(
                        (info.size.width * scale).roundToInt().coerceAtLeast(1),
                        (info.size.height * scale).roundToInt().coerceAtLeast(1),
                    )
                }
            }
        } catch (e: Exception) {
            deleteFiles(id)
            throw e
        }
        try {
            thumbFile(id).outputStream().use { out ->
                check(thumb.compress(Bitmap.CompressFormat.WEBP_LOSSY, config.recentThumbnailQuality, out)) {
                    "Falló la compresión de la miniatura"
                }
            }
        } finally {
            thumb.recycle()
        }
    }

    private fun touchLocked(id: String): RecentImage {
        val update = RecentIndex.touch(entries, id, System.currentTimeMillis(), config.recentLimit)
        update.evicted.forEach { deleteFiles(it.id) }
        entries = update.entries
        saveIndex()
        return toRecent(entries.first())
    }

    /** Escribe a un temporal y renombra: un corte a mitad no deja el índice truncado. */
    private fun saveIndex() {
        dir.mkdirs()
        val temp = File(dir, "$INDEX_FILE.tmp")
        temp.writeText(RecentIndex.serialize(entries))
        if (!temp.renameTo(indexFile)) temp.delete()
        publish()
    }

    private fun publish() {
        _recents.value = entries.map(::toRecent)
    }

    private fun deleteFiles(id: String) {
        imageFile(id).delete()
        thumbFile(id).delete()
    }

    private fun toRecent(entry: RecentEntry) =
        RecentImage(entry.id, Uri.fromFile(imageFile(entry.id)), entry.openedAtMillis)

    private fun imageFile(id: String) = File(dir, "$id$IMAGE_SUFFIX")
    private fun thumbFile(id: String) = File(dir, "$id$THUMB_SUFFIX")

    private companion object {
        const val INDEX_FILE = "index.tsv"
        const val IMAGE_SUFFIX = ".img"
        const val THUMB_SUFFIX = ".thumb"
        const val TEMP_PREFIX = "copy-"
        const val HASH_ALGORITHM = "SHA-256"
    }
}
