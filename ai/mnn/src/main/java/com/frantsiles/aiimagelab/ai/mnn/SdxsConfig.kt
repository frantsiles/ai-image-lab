package com.frantsiles.aiimagelab.ai.mnn

/**
 * SDXS-512 DreamShaper convertido a MNN (pesos fp16, se ejecuta en fp32). Un paso en t = 999,
 * sin guía, con el decodificador TAESD. Valores de `sdxs-ds-wmimage.json` del repositorio del modelo.
 *
 * @property modelDir carpeta dentro de los archivos externos de la app (la llena `./gradlew :ai:mnn:pushSdxs`).
 * @property sizes lados que acepta la UNet (múltiplos de [latentScale]).
 */
data class SdxsConfig(
    val modelDir: String = "models/sdxs-512-dreamshaper",
    val textEncoderFile: String = "sdxs-ds-text_encoder.mnn",
    val unetFile: String = "sdxs-ds-unet.mnn",
    val decoderFile: String = "sdxs-ds-vae_decoder.mnn",
    val mergesFile: String = "sdxs-ds-merges.txt",
    val timestep: Int = 999,
    val schedule: OneStepDiffusion.Schedule = OneStepDiffusion.Schedule(),
    val sizes: List<Int> = listOf(384, 512),
    val latentChannels: Int = 4,
    val latentScale: Int = 8,
    val textLength: Int = 77,
    val textDim: Int = 768,
    val runtime: MnnRuntimeConfig = MnnRuntimeConfig(),
    /** Caché del ajuste de kernels OpenCL, dentro de la caché de la app. */
    val openClCacheFile: String = "mnn/sdxs-opencl.cache",
) {
    val requiredFiles: List<String> get() = listOf(textEncoderFile, unetFile, decoderFile, mergesFile)
}
