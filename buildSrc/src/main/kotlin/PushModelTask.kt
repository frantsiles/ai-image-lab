import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import javax.inject.Inject

/**
 * Copia archivos de modelo al teléfono con `adb push`, en la carpeta de archivos externos de la app
 * (`/sdcard/Android/data/<paquete>/files/<deviceDir>`), que la app lee sin permisos.
 * Para modelos demasiado grandes para ir dentro del APK. Con varios equipos conectados se elige
 * con la variable `ANDROID_SERIAL`.
 */
abstract class PushModelTask @Inject constructor(private val exec: ExecOperations) : DefaultTask() {

    @get:InputFiles
    abstract val files: ConfigurableFileCollection

    @get:Input
    abstract val applicationId: Property<String>

    /** Carpeta relativa dentro de los archivos externos de la app, p. ej. "models/sdxs". */
    @get:Input
    abstract val deviceDir: Property<String>

    @get:Internal
    abstract val adb: RegularFileProperty

    init {
        // Siempre copia: el estado del teléfono no es algo que Gradle pueda comparar
        outputs.upToDateWhen { false }
    }

    @TaskAction
    fun push() {
        val adbPath = adb.get().asFile.path
        val target = "/sdcard/Android/data/${applicationId.get()}/files/${deviceDir.get()}"
        exec.exec { commandLine(adbPath, "shell", "mkdir", "-p", target) }
        exec.exec { commandLine(listOf(adbPath, "push") + files.files.map { it.path } + target) }
        logger.lifecycle("Modelos copiados a $target")
    }
}
