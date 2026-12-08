plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.frantsiles.aiimagelab.ai.litert"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        buildConfigField("String", "LITERT_VERSION", "\"${libs.versions.litert.get()}\"")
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

// Real-ESRGAN General x4v3 exportado por Qualcomm AI Hub (BSD-3). Ver models/README.md
val downloadRealEsrgan = tasks.register<DownloadModelTask>("downloadRealEsrgan") {
    url = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/" +
        "real_esrgan_general_x4v3/releases/v0.68.0/real_esrgan_general_x4v3-tflite-float.zip"
    zipEntry = "real_esrgan_general_x4v3-tflite-float/real_esrgan_general_x4v3.tflite"
    fileName = "real_esrgan_general_x4v3.tflite"
    outputDir = layout.buildDirectory.dir("generated/models/real_esrgan")
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(downloadRealEsrgan, DownloadModelTask::outputDir)
    }
}

dependencies {
    implementation(project(":core:ai"))
    implementation(project(":core:image"))
    implementation(libs.litert)
    // Acelerador GPU (OpenCL/OpenGL) para CompiledModel
    implementation(libs.litert.gpu)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
}
