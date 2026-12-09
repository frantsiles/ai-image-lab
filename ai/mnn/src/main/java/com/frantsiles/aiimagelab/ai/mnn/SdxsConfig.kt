package com.frantsiles.aiimagelab.ai.mnn

/**
 * SDXS-512 DreamShaper convertido a MNN (se ejecuta en fp32). Un paso en t = 999, sin guía, con el
 * decodificador TAESD. Valores de `sdxs-ds-wmimage.json` del repositorio del modelo.
 *
 * @property variants versiones de los pesos; se registra un generador por versión y backend.
 * @property sizes lados que acepta la UNet (múltiplos de [latentScale]).
 */
data class SdxsConfig(
    val variants: List<SdxsVariant> = listOf(
        // Texto y UNet cuantizados por `./gradlew :ai:mnn:quantizeSdxs`. Ver ADR 0010
        SdxsVariant(name = "int8", modelDir = "models/sdxs-512-dreamshaper-int8"),
        SdxsVariant(name = "fp16", modelDir = "models/sdxs-512-dreamshaper"),
    ),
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
    /** Caché del ajuste de kernels OpenCL, dentro de la caché de la app; una por variante. */
    val openClCacheDir: String = "mnn",
) {
    val requiredFiles: List<String> get() = listOf(textEncoderFile, unetFile, decoderFile, mergesFile)

    fun openClCacheFile(variant: SdxsVariant): String = "$openClCacheDir/sdxs-${variant.name}-opencl.cache"
}

/**
 * Una versión de los pesos de SDXS, con los mismos nombres de archivo que la original.
 *
 * @property modelDir carpeta dentro de los archivos externos de la app (la llenan `pushSdxs` y `pushSdxsInt8`).
 */
data class SdxsVariant(val name: String, val modelDir: String)
