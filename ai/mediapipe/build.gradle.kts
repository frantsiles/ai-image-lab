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
        noCompress += listOf("tflite", "task")
    }
}

// Modelo de segmentación de personas (MediaPipe, Apache 2.0). Ver models/README.md
val downloadSelfieSegmenter = tasks.register<DownloadModelTask>("downloadSelfieSegmenter") {
    url = "https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/latest/selfie_segmenter.tflite"
    fileName = "selfie_segmenter.tflite"
    outputDir = layout.buildDirectory.dir("generated/models/selfie_segmenter")
}

// MagicTouch v2 (segmentación interactiva de objetos, Apache 2.0). Ver models/README.md y ADR 0006
val downloadMagicTouch = tasks.register<DownloadModelTask>("downloadMagicTouch") {
    url = "https://storage.googleapis.com/mediapipe-models/interactive_segmenter_v2/magic_touch/int8/latest/" +
        "interactive_segmentation.task"
    fileName = "interactive_segmentation.task"
    outputDir = layout.buildDirectory.dir("generated/models/magic_touch")
}

// MobileNet-V3 Small como generador de embeddings (Apache 2.0). Ver models/README.md y ADR 0007
val downloadImageEmbedder = tasks.register<DownloadModelTask>("downloadImageEmbedder") {
    url = "https://storage.googleapis.com/mediapipe-models/image_embedder/mobilenet_v3_small/float32/latest/" +
        "mobilenet_v3_small.tflite"
    fileName = "mobilenet_v3_small.tflite"
    outputDir = layout.buildDirectory.dir("generated/models/image_embedder")
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(downloadSelfieSegmenter, DownloadModelTask::outputDir)
        variant.sources.assets?.addGeneratedSourceDirectory(downloadMagicTouch, DownloadModelTask::outputDir)
        variant.sources.assets?.addGeneratedSourceDirectory(downloadImageEmbedder, DownloadModelTask::outputDir)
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
