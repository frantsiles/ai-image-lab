import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import javax.inject.Inject

/**
 * Compila `MNNConvert` para la computadora (Linux, con el compilador del sistema y el CMake del SDK),
 * a partir del mismo código de MNN que usa la app y con [patches] aplicados en orden.
 *
 * Deja en [outputDir] el ejecutable y sus bibliotecas compartidas; se ejecuta con
 * `LD_LIBRARY_PATH=<outputDir>`. El código y la compilación quedan en [workDir] (fuera de `build/`).
 */
abstract class BuildMnnConverterTask @Inject constructor(private val exec: ExecOperations) : DefaultTask() {

    @get:Input
    abstract val repository: Property<String>

    @get:Input
    abstract val tag: Property<String>

    @get:Input
    abstract val commit: Property<String>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val patches: ConfigurableFileCollection

    @get:Input
    abstract val cmakeOptions: ListProperty<String>

    @get:Internal
    abstract val cmakeBinDir: DirectoryProperty

    @get:Internal
    abstract val workDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun build() {
        val work = workDir.get().asFile
        val mnn = MnnSource(exec, repository.get(), tag.get(), commit.get())
        val source = mnn.checkout(File(work, "src-${tag.get()}-converter"))
        mnn.applyPatches(source, patches.files.sortedBy { it.name })

        val buildDir = File(work, "build-${tag.get()}-converter")
        val cmakeBin = cmakeBinDir.get().asFile
        val cmake = File(cmakeBin, "cmake").path
        mnn.run(
            buildDir, cmake, source.path, "-G", "Ninja",
            "-DCMAKE_MAKE_PROGRAM=${File(cmakeBin, "ninja").path}",
            "-DCMAKE_BUILD_TYPE=Release",
            *cmakeOptions.get().toTypedArray(),
        )
        mnn.run(buildDir, cmake, "--build", ".", "--target", CONVERTER, "--parallel")

        val out = outputDir.get().asFile
        out.deleteRecursively()
        File(buildDir, CONVERTER).copyTo(File(out, CONVERTER)).setExecutable(true)
        listOf("libMNN.so", "tools/converter/libMNNConvertDeps.so").forEach { lib ->
            File(buildDir, lib).copyTo(File(out, File(lib).name))
        }
    }

    private companion object {
        const val CONVERTER = "MNNConvert"
    }
}
