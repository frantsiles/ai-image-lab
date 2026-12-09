import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import javax.inject.Inject

/**
 * Cuantiza los pesos de modelos MNN con `MNNConvert -f MNN --weightQuantBits` (las activaciones
 * siguen en float) y copia sin cambios el resto de archivos del modelo.
 */
abstract class QuantizeModelTask @Inject constructor(private val exec: ExecOperations) : DefaultTask() {

    /** Salida de [BuildMnnConverterTask]: `MNNConvert` y sus bibliotecas. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val converterDir: DirectoryProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceDir: DirectoryProperty

    /** Modelos `.mnn` de [sourceDir] que se cuantizan. */
    @get:Input
    abstract val quantize: ListProperty<String>

    /** Archivos de [sourceDir] que se copian tal cual (p. ej. el decodificador pequeño o la licencia). */
    @get:Input
    abstract val copy: ListProperty<String>

    @get:Input
    abstract val weightQuantBits: Property<Int>

    /** Etiqueta que MNN guarda en el modelo. */
    @get:Input
    abstract val bizCode: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun quantizeModels() {
        val converter = converterDir.get().asFile
        val source = sourceDir.get().asFile
        val out = outputDir.get().asFile.also { it.mkdirs() }
        quantize.get().forEach { name ->
            exec.exec {
                environment("LD_LIBRARY_PATH", converter.path)
                commandLine(
                    File(converter, "MNNConvert").path,
                    "-f", "MNN",
                    "--modelFile", File(source, name).path,
                    "--MNNModel", File(out, name).path,
                    "--weightQuantBits", weightQuantBits.get().toString(),
                    "--bizCode", bizCode.get(),
                )
            }
            val before = File(source, name).length()
            val after = File(out, name).length()
            logger.lifecycle("$name: ${before / MB} MB → ${after / MB} MB")
        }
        copy.get().forEach { name -> File(source, name).copyTo(File(out, name), overwrite = true) }
    }

    private companion object {
        const val MB = 1024 * 1024
    }
}
