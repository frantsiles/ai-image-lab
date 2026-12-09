import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Descarga un modelo a `outputDir/models/<fileName>` para empaquetarlo como asset.
 * Los modelos no se versionan en git (ver models/README.md). Si la URL no cambia y el archivo
 * ya existe, Gradle da la tarea por actualizada y no vuelve a descargar.
 *
 * Si [zipEntry] está definido, la URL apunta a un .zip y se extrae solo esa entrada.
 * Si [sha256] está definido, se verifica el archivo final y la tarea falla si no coincide
 * (recomendado para modelos publicados por terceros, que pueden cambiar sin aviso).
 */
abstract class DownloadModelTask : DefaultTask() {
    @get:Input
    abstract val url: Property<String>

    @get:Input
    abstract val fileName: Property<String>

    @get:Input
    @get:Optional
    abstract val zipEntry: Property<String>

    @get:Input
    @get:Optional
    abstract val sha256: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun download() {
        val target = outputDir.file("models/${fileName.get()}").get().asFile
        target.parentFile.mkdirs()
        URI(url.get()).toURL().openStream().use { input ->
            if (!zipEntry.isPresent) {
                target.outputStream().use { input.copyTo(it) }
            } else {
                val wanted = zipEntry.get()
                ZipInputStream(input).use { zip ->
                    generateSequence { zip.nextEntry }
                        .firstOrNull { it.name == wanted }
                        ?: error("No se encontró '$wanted' dentro de ${url.get()}")
                    target.outputStream().use { zip.copyTo(it) }
                }
            }
        }
        if (sha256.isPresent) verify(target)
    }

    private fun verify(file: java.io.File) {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (!actual.equals(sha256.get(), ignoreCase = true)) {
            file.delete()
            error("SHA-256 de ${fileName.get()} no coincide: esperado ${sha256.get()}, obtenido $actual")
        }
    }

    private companion object {
        const val BUFFER_SIZE = 1 shl 16
    }
}
