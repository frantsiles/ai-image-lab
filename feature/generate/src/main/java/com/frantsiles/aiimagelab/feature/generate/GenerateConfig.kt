package com.frantsiles.aiimagelab.feature.generate

import com.frantsiles.aiimagelab.core.ai.InferenceBackend

/**
 * @property variantPreference orden para elegir la versión de los pesos inicial. int8 es más del doble
 *   de rápida en CPU y usa la mitad de memoria que fp16; ver ADR 0010.
 * @property backendPreference orden para elegir el backend inicial. En el Note 20, SDXS en CPU
 *   (16 s) le gana a OpenCL (72 s); ver ADR 0009.
 * @property preferLargestSize empezar con el tamaño mayor que acepte el modelo.
 * @property exportNamePrefix prefijo de las imágenes guardadas en la galería.
 */
data class GenerateConfig(
    val variantPreference: List<String> = listOf("int8", "fp16"),
    val backendPreference: List<InferenceBackend> = listOf(InferenceBackend.CPU, InferenceBackend.GPU, InferenceBackend.NPU),
    val preferLargestSize: Boolean = true,
    val exportNamePrefix: String = "AIImageLab_gen_",
)
