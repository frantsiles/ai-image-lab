import org.gradle.process.ExecOperations
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Código de MNN en una etiqueta fija. Lo comparten [BuildMnnTask] (Android) y [BuildMnnConverterTask]
 * (conversor para la computadora), cada uno en su propia carpeta para que los parches del conversor no
 * toquen la biblioteca del teléfono.
 */
internal class MnnSource(
    private val exec: ExecOperations,
    private val repository: String,
    private val tag: String,
    private val commit: String,
) {
    /** Clona [tag] en [dir] si hace falta y verifica que apunte a [commit]. */
    fun checkout(dir: File): File {
        if (!File(dir, ".git").exists()) {
            dir.deleteRecursively()
            dir.parentFile.mkdirs()
            run(dir.parentFile, "git", "clone", "--quiet", "--depth", "1", "--branch", tag, repository, dir.path)
        }
        val head = capture(dir, "git", "rev-parse", "HEAD")
        check(head == commit) { "MNN $tag apunta a $head y se esperaba $commit" }
        return dir
    }

    /** Vuelve los archivos versionados a la etiqueta y aplica [patches] en orden. */
    fun applyPatches(dir: File, patches: List<File>) {
        run(dir, "git", "checkout", "--quiet", "--", ".")
        patches.forEach { run(dir, "git", "apply", it.path) }
    }

    fun run(dir: File, vararg command: String) {
        exec.exec {
            workingDir = dir.also { it.mkdirs() }
            commandLine(*command)
        }
    }

    private fun capture(dir: File, vararg command: String): String {
        val output = ByteArrayOutputStream()
        exec.exec {
            workingDir = dir
            commandLine(*command)
            standardOutput = output
        }
        return output.toString().trim()
    }
}
