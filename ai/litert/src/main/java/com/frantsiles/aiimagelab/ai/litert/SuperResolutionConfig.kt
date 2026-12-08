package com.frantsiles.aiimagelab.ai.litert

/**
 * @property modelAssetPath ruta del modelo dentro de assets (lo descarga Gradle, ver build.gradle.kts).
 * @property tileSize lado de la entrada del modelo; Real-ESRGAN x4v3 exportado por AI Hub es fijo a 128.
 * @property scale factor de aumento del modelo.
 * @property tileOverlap solapamiento entre teselas, en píxeles de entrada. Evita costuras visibles.
 * @property maxInputDimension lado máximo de entrada. Con ×4, 1024 px dan una salida de 4096 px
 *   (~64 MB como ARGB_8888); más que eso arriesga quedarse sin memoria.
 * @property benchmarkInputSize lado de la imagen de prueba del laboratorio (9 teselas a 256 px).
 */
data class SuperResolutionConfig(
    val modelAssetPath: String = "models/real_esrgan_general_x4v3.tflite",
    val tileSize: Int = 128,
    val scale: Int = 4,
    val tileOverlap: Int = 16,
    val maxInputDimension: Int = 1024,
    val benchmarkInputSize: Int = 256,
)
