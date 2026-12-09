import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import javax.inject.Inject

/**
 * Descarga el código de MNN en una etiqueta fija, verifica su commit y lo compila para Android
 * con el NDK y CMake del SDK. Deja `libMNN.so` en [libDir]`/<abi>/` y los encabezados en [includeDir].
 *
 * MNN no publica binarios para Android con el motor de difusión, por eso se compila aquí.
 * El trabajo queda en [workDir] (fuera de `build/`), así `clean` no obliga a recompilar MNN.
 */
abstract class BuildMnnTask @Inject constructor(private val exec: ExecOperations) : DefaultTask() {

    @get:Input
    abstract val repository: Property<String>

    @get:Input
    abstract val tag: Property<String>

    /** Commit esperado para [tag]: si la etiqueta se mueve, la tarea falla. */
    @get:Input
    abstract val commit: Property<String>

    @get:Input
    abstract val abi: Property<String>

    @get:Input
    abstract val androidPlatform: Property<String>

    @get:Input
    abstract val cmakeOptions: ListProperty<String>

    @get:Internal
    abstract val ndkDir: DirectoryProperty

    @get:Internal
    abstract val cmakeBinDir: DirectoryProperty

    @get:Internal
    abstract val workDir: DirectoryProperty

    @get:OutputDirectory
    abstract val libDir: DirectoryProperty

    @get:OutputDirectory
    abstract val includeDir: DirectoryProperty

    @TaskAction
    fun build() {
        val work = workDir.get().asFile
        val source = File(work, "src-${tag.get()}")
        if (!File(source, ".git").exists()) {
            source.deleteRecursively()
            run(work, "git", "clone", "--quiet", "--depth", "1", "--branch", tag.get(), repository.get(), source.path)
        }
        val head = capture(source, "git", "rev-parse", "HEAD")
        check(head == commit.get()) { "MNN ${tag.get()} apunta a $head y se esperaba ${commit.get()}" }

        val buildDir = File(work, "build-${tag.get()}-${abi.get()}")
        buildDir.mkdirs()
        val cmakeBin = cmakeBinDir.get().asFile
        val cmake = File(cmakeBin, "cmake").path
        run(
            buildDir, cmake, source.path, "-G", "Ninja",
            "-DCMAKE_MAKE_PROGRAM=${File(cmakeBin, "ninja").path}",
            "-DCMAKE_TOOLCHAIN_FILE=${ndkDir.get().asFile}/build/cmake/android.toolchain.cmake",
            "-DCMAKE_BUILD_TYPE=Release",
            "-DANDROID_ABI=${abi.get()}",
            "-DANDROID_PLATFORM=${androidPlatform.get()}",
            "-DANDROID_STL=c++_shared",
            *cmakeOptions.get().toTypedArray(),
        )
        run(buildDir, cmake, "--build", ".", "--target", "MNN", "--parallel")

        val libOut = libDir.get().asFile
        libOut.deleteRecursively()
        File(buildDir, "libMNN.so").copyTo(File(libOut, "${abi.get()}/libMNN.so"), overwrite = true)
        val includeOut = includeDir.get().asFile
        includeOut.deleteRecursively()
        File(source, "include").copyRecursively(includeOut, overwrite = true)
    }

    private fun run(dir: File, vararg command: String) {
        exec.exec {
            workingDir = dir.also { it.mkdirs() }
            commandLine(*command)
        }
    }

    private fun capture(dir: File, vararg command: String): String {
        val output = java.io.ByteArrayOutputStream()
        exec.exec {
            workingDir = dir
            commandLine(*command)
            standardOutput = output
        }
        return output.toString().trim()
    }
}
