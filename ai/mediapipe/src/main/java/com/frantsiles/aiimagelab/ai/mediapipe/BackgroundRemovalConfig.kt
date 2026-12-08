package com.frantsiles.aiimagelab.ai.mediapipe

/**
 * @property modelAssetPath ruta del modelo dentro de assets (lo descarga Gradle, ver build.gradle.kts).
 * @property lowConfidence confianza por debajo de la cual el píxel es fondo.
 * @property highConfidence confianza por encima de la cual el píxel es persona.
 * @property maxMaskDimension lado máximo de la imagen que se pasa al modelo (y de la máscara que devuelve).
 *   El modelo trabaja a 256x256, así que una máscara de 4096 px solo gasta memoria; se escala al componer.
 */
data class BackgroundRemovalConfig(
    val modelAssetPath: String = "models/selfie_segmenter.tflite",
    val lowConfidence: Float = 0.3f,
    val highConfidence: Float = 0.7f,
    val maxMaskDimension: Int = 1024,
)
