plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

/** ABI para la que se compila MNN: los dos equipos de prueba son arm64. */
val mnnAbi = "arm64-v8a"
val mnnVersion = libs.versions.mnn.get()
val mnnWork = rootProject.layout.projectDirectory.dir(".mnn")
val mnnDist = mnnWork.dir("dist-$mnnVersion")

android {
    namespace = "com.frantsiles.aiimagelab.ai.mnn"
    compileSdk = libs.versions.compileSdk.get().toInt()
    ndkVersion = libs.versions.ndk.get()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        buildConfigField("String", "MNN_VERSION", "\"$mnnVersion\"")
        ndk { abiFilters += mnnAbi }
        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DANDROID_STL=c++_shared",
                    "-DMNN_INCLUDE_DIR=${mnnDist.dir("include").asFile}",
                    "-DMNN_LIB_DIR=${mnnDist.dir("lib").asFile}",
                )
            }
        }
    }
    buildFeatures {
        buildConfig = true
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = libs.versions.cmake.get()
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// MNN con CPU (fp16 ARMv8.2) y OpenCL en una sola biblioteca. Ver ADR 0009
val buildMnn = tasks.register<BuildMnnTask>("buildMnn") {
    repository = "https://github.com/alibaba/MNN.git"
    tag = mnnVersion
    commit = "7e3c6fb5225d3ccf22807ee641332669df34650d"
    abi = mnnAbi
    androidPlatform = "android-${libs.versions.minSdk.get()}"
    cmakeOptions = listOf(
        "-DMNN_BUILD_SHARED_LIBS=ON",
        "-DMNN_SEP_BUILD=OFF",
        "-DMNN_OPENCL=ON",
        "-DMNN_ARM82=ON",
        "-DMNN_LOW_MEMORY=ON",
        "-DMNN_SUPPORT_TRANSFORMER_FUSE=ON",
        "-DMNN_USE_LOGCAT=ON",
        "-DMNN_BUILD_FOR_ANDROID_COMMAND=true",
    )
    ndkDir = androidComponents.sdkComponents.ndkDirectory
    cmakeBinDir = androidComponents.sdkComponents.sdkDirectory.map { it.dir("cmake/${libs.versions.cmake.get()}/bin") }
    workDir = mnnWork
    libDir = mnnDist.dir("lib")
    includeDir = mnnDist.dir("include")
}

// CMake necesita los encabezados y libMNN.so antes de configurar
tasks.configureEach {
    if (name.startsWith("configureCMake") || name.startsWith("buildCMake")) dependsOn(buildMnn)
}

androidComponents {
    onVariants { variant ->
        // libMNN.so va en el APK junto a libmnn_jni.so
        variant.sources.jniLibs?.addGeneratedSourceDirectory(buildMnn, BuildMnnTask::libDir)
    }
}

// SDXS-512 DreamShaper convertido a MNN (OpenRAIL++-M). Pesa 880 MB: no va en el APK,
// se baja a models/ y se copia al teléfono con pushSdxs. Ver models/README.md
val sdxsDir = rootProject.layout.projectDirectory.dir("models/sdxs-512-dreamshaper")
val downloadSdxs = tasks.register<DownloadModelFilesTask>("downloadSdxs") {
    baseUrl = "https://huggingface.co/wasi-master/sdxs-512-dreamshaper-mnn/resolve/682f938ba801d53874d6223a277b7920e1465107"
    files = mapOf(
        "sdxs-ds-merges.txt" to "9fd691f7c8039210e0fced15865466c65820d09b63988b0174bfe25de299051a",
        "sdxs-ds-text_encoder.mnn" to "2c317b828bfe12f22b3a8dc51190b2e0a172ce1bcc412297399654543b3e5acb",
        "sdxs-ds-unet.mnn" to "ebf37f1404d4114b07939863f222f191b6ff75ba5c6e042c5c3c9e7e21c25d3e",
        "sdxs-ds-vae_decoder.mnn" to "06bb91f53739c42062559c726912d54aefde3ce14bf9fdfe6b901d37e11ed6a2",
        "LICENSE" to "19b6998b569b53ac1fc2158a8a3202c8699a9a4605b47075715d9c96be7fb6d0",
    )
    outputDir = sdxsDir
}

tasks.register<PushModelTask>("pushSdxs") {
    dependsOn(downloadSdxs)
    // La licencia queda en models/; al teléfono solo van los archivos que usa la app
    files.from(downloadSdxs.map { task -> task.files.get().keys.filter { it.startsWith("sdxs-") }.map { task.outputDir.file(it) } })
    applicationId = "com.frantsiles.aiimagelab"
    deviceDir = "models/sdxs-512-dreamshaper"
    adb = androidComponents.sdkComponents.adb
}

// Variante con pesos int8: no está publicada, así que se genera con MNNConvert compilado aquí (con dos
// parches: ver patches/). La mitad de memoria y más del doble de rápida en CPU. Ver ADR 0010
val buildMnnConverter = tasks.register<BuildMnnConverterTask>("buildMnnConverter") {
    repository = buildMnn.flatMap { it.repository }
    tag = buildMnn.flatMap { it.tag }
    commit = buildMnn.flatMap { it.commit }
    patches.from(fileTree("patches") { include("*.patch") })
    cmakeOptions = listOf(
        "-DMNN_BUILD_CONVERTER=ON",
        "-DMNN_BUILD_SHARED_LIBS=ON",
        "-DMNN_SEP_BUILD=OFF",
        "-DMNN_LOW_MEMORY=ON",
    )
    cmakeBinDir = buildMnn.flatMap { it.cmakeBinDir }
    workDir = mnnWork
    outputDir = mnnWork.dir("converter-$mnnVersion")
}

val sdxsInt8Dir = rootProject.layout.projectDirectory.dir("models/sdxs-512-dreamshaper-int8")
val quantizeSdxs = tasks.register<QuantizeModelTask>("quantizeSdxs") {
    dependsOn(downloadSdxs)
    converterDir = buildMnnConverter.flatMap { it.outputDir }
    sourceDir = sdxsDir
    quantize = listOf("sdxs-ds-text_encoder.mnn", "sdxs-ds-unet.mnn")
    // El decodificador TAESD pesa 2,4 MB: no vale la pena cuantizarlo
    copy = listOf("sdxs-ds-vae_decoder.mnn", "sdxs-ds-merges.txt", "LICENSE")
    weightQuantBits = 8
    bizCode = "ai-image-lab"
    outputDir = sdxsInt8Dir
}

tasks.register<PushModelTask>("pushSdxsInt8") {
    dependsOn(quantizeSdxs)
    files.from(quantizeSdxs.map { task -> task.quantize.get().plus(task.copy.get()).filter { it.startsWith("sdxs-") }.map { task.outputDir.file(it) } })
    applicationId = "com.frantsiles.aiimagelab"
    deviceDir = "models/sdxs-512-dreamshaper-int8"
    adb = androidComponents.sdkComponents.adb
}

dependencies {
    implementation(project(":core:ai"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
}
