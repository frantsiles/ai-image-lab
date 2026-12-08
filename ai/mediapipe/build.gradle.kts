import java.net.URI

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.frantsiles.aiimagelab.ai.mediapipe"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        buildConfigField("String", "MEDIAPIPE_VERSION", "\"${libs.versions.mediapipe.get()}\"")
    }
    buildFeatures {
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    androidResources {
        // Los .tflite se leen con mmap: no deben ir comprimidos en el APK
        noCompress += "tflite"
    }
}

/**
 * Descarga los modelos a build/ en vez de versionarlos. Se ejecuta una vez:
 * si el archivo ya existe y la URL no cambió, Gradle la da por actualizada.
 */
abstract class DownloadModelTask : DefaultTask() {
    @get:Input
    abstract val url: Property<String>

    @get:Input
    abstract val fileName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun download() {
        val target = outputDir.file("models/${fileName.get()}").get().asFile
        target.parentFile.mkdirs()
        URI(url.get()).toURL().openStream().use { input ->
            target.outputStream().use { input.copyTo(it) }
        }
    }
}

// Modelo de segmentación de personas (MediaPipe, Apache 2.0). Ver models/README.md
val downloadSelfieSegmenter = tasks.register<DownloadModelTask>("downloadSelfieSegmenter") {
    url = "https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/latest/selfie_segmenter.tflite"
    fileName = "selfie_segmenter.tflite"
    outputDir = layout.buildDirectory.dir("generated/models/selfie_segmenter")
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(downloadSelfieSegmenter, DownloadModelTask::outputDir)
    }
}

dependencies {
    implementation(project(":core:ai"))
    implementation(project(":core:image"))
    implementation(libs.mediapipe.tasks.vision)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
}
