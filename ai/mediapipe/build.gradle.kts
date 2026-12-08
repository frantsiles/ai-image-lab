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
