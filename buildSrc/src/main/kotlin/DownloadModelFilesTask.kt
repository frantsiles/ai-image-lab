import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.net.URI
import java.security.MessageDigest

/**
 * Descarga los archivos de un modelo de varias piezas desde una revisión fija de un repositorio
 * de Hugging Face y verifica el SHA-256 de cada uno. Los archivos que ya están y coinciden no se
 * vuelven a bajar. Para modelos que no van dentro del APK (ver [PushModelTask]).
 */
abstract class DownloadModelFilesTask : DefaultTask() {

    /** p. ej. "https://huggingface.co/<usuario>/<repo>/resolve/<commit>" */
    @get:Input
    abstract val baseUrl: Property<String>

    /** Nombre de archivo → SHA-256 esperado. */
    @get:Input
    abstract val files: MapProperty<String, String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun download() {
        val dir = outputDir.get().asFile
        for ((name, expected) in files.get()) {
            val target = File(dir, name)
            if (target.exists() && sha256(target) == expected) continue
            val partial = File(dir, "$name.part")
            logger.lifecycle("Descargando $name")
            URI("${baseUrl.get()}/$name").toURL().openStream().use { input ->
                partial.outputStream().use { input.copyTo(it) }
            }
            val actual = sha256(partial)
            if (actual != expected) {
                partial.delete()
                error("SHA-256 de $name no coincide: se esperaba $expected y llegó $actual")
            }
            check(partial.renameTo(target) || (target.delete() && partial.renameTo(target))) {
                "No se pudo guardar $name"
            }
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
