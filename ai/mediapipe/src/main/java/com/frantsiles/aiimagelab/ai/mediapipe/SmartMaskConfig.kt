package com.frantsiles.aiimagelab.ai.mediapipe

/**
 * @property modelAssetPath ruta del modelo dentro de assets (lo descarga Gradle, ver build.gradle.kts).
 * @property maxInputDimension lado máximo de la copia que se le pasa al modelo. MagicTouch v2 trabaja a
 *   768 px, así que no tiene sentido mandarle la foto completa; la máscara se escala al final.
 * @property maxPointsPerStroke puntos que se toman de cada trazo como indicación (muestreados a lo largo).
 * @property lowConfidence confianza por debajo de la cual el píxel no es objeto (si el modelo da confianzas).
 * @property highConfidence confianza por encima de la cual el píxel es objeto.
 */
data class SmartMaskConfig(
    val modelAssetPath: String = "models/interactive_segmentation.task",
    val maxInputDimension: Int = 1024,
    val maxPointsPerStroke: Int = 32,
    val lowConfidence: Float = 0.4f,
    val highConfidence: Float = 0.6f,
)
