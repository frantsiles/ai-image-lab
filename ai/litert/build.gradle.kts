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

// MI-GAN 512 Places2 (Picsart AI Research, MIT) convertido a LiteRT por litert-community. Ver models/README.md
val downloadMiGan = tasks.register<DownloadModelTask>("downloadMiGan") {
    url = "https://huggingface.co/litert-community/MI-GAN-512-Places2-LiteRT/resolve/main/migan_fp16.tflite"
    fileName = "migan_fp16.tflite"
    outputDir = layout.buildDirectory.dir("generated/models/migan")
}

// big-LaMa (Places2, Apache-2.0) con el grafo reescrito para GPU, publicado por un tercero:
// por eso se verifica el SHA-256 que declara su ficha. Ver models/README.md y ADR 0005
val downloadBigLama = tasks.register<DownloadModelTask>("downloadBigLama") {
    url = "https://huggingface.co/AtlasPilotPuppy1/big-lama-gpu-litert/resolve/main/big_lama_gpu_fp16.tflite"
    fileName = "big_lama_gpu_fp16.tflite"
    sha256 = "0c53e57d59e983ac496e2e88dcecb6eaec089ef9399906c0e5e4a7f7d38f0c77"
    outputDir = layout.buildDirectory.dir("generated/models/big_lama")
}

// GFPGAN v1.4 (TencentARC, Apache-2.0) convertido a LiteRT por litert-community, con el detector de
// caras YuNet. Pesa 431 MB: no va en el APK, se baja a models/ y se copia al teléfono con pushGfpgan.
// Ver models/README.md y ADR 0011
val gfpganDir = rootProject.layout.projectDirectory.dir("models/gfpgan-v1.4")
val downloadGfpgan = tasks.register<DownloadModelFilesTask>("downloadGfpgan") {
    baseUrl = "https://huggingface.co/litert-community/GFPGAN-v1.4-LiteRT/resolve/c741afa3b8a38e932ba17974035400ba6a582252"
    files = mapOf(
        "gfpgan_fp16.tflite" to "6b792e1c33eb93b8115c57086042a440adf4072c60349d85beb266821d2b3dfe",
        "yunet_fp16.tflite" to "ced5f52bef6e76ad4a66d1055b2b404336ceafbae8eeac8fed6aa9c7b2e4d776",
    )
    outputDir = gfpganDir
}

tasks.register<PushModelTask>("pushGfpgan") {
    dependsOn(downloadGfpgan)
    files.from(downloadGfpgan.map { task -> task.files.get().keys.map { task.outputDir.file(it) } })
    applicationId = "com.frantsiles.aiimagelab"
    deviceDir = "models/gfpgan-v1.4"
    adb = androidComponents.sdkComponents.adb
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(downloadRealEsrgan, DownloadModelTask::outputDir)
        variant.sources.assets?.addGeneratedSourceDirectory(downloadMiGan, DownloadModelTask::outputDir)
        variant.sources.assets?.addGeneratedSourceDirectory(downloadBigLama, DownloadModelTask::outputDir)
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
