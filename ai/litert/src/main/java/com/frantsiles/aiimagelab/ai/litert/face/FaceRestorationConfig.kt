package com.frantsiles.aiimagelab.ai.litert.face

/**
 * @property modelDir carpeta dentro de los archivos externos de la app (la llena `./gradlew :ai:litert:pushGfpgan`).
 * @property faceSize lado del recorte alineado que recibe y devuelve GFPGAN.
 * @property detectorInput nombre de la entrada de YuNet en su firma.
 * @property detectorOutputs nombres de las 12 salidas de YuNet en su firma, en este orden: clase,
 *   objeto, caja y puntos, cada una en las escalas 8, 16 y 32.
 * @property minFaceSize lado mínimo de la caja de una cara, en píxeles de la imagen; más chicas no se tocan.
 * @property featherFraction parte del recorte que se usa para difuminar el borde al pegar.
 * @property strength 1 = el rostro restaurado tal cual; menos mezcla con el original.
 * @property minSamplingScale si alinear exige reducir la cara más que esto, antes se reduce a la mitad
 *   las veces necesarias: el filtrado bilineal solo, al reducir mucho, deja bordes dentados.
 * @property eyePass segunda pasada que vuelve a dibujar los ojos (ver [EyeRefinement]); cuesta otra
 *   ejecución de GFPGAN por cara.
 * @property eyeRadiusX semieje horizontal de la zona de cada ojo, como fracción de la distancia entre ojos.
 * @property eyeRadiusY semieje vertical, en la misma unidad.
 * @property eyeFeather ancho del borde difuminado de esa zona, en la misma unidad.
 * @property eyeBlurRadius radio del desenfoque de la cara antes de la segunda pasada, en la misma unidad.
 *   Más radio, más se apoya el modelo en lo aprendido y menos en la forma original.
 */
internal data class FaceRestorationConfig(
    val modelDir: String = "models/gfpgan-v1.4",
    val restorerFile: String = "gfpgan_fp16.tflite",
    val detectorFile: String = "yunet_fp16.tflite",
    val faceSize: Int = 512,
    val detector: YuNetDecoder.Config = YuNetDecoder.Config(),
    val detectorInput: String = "args_0",
    val detectorOutputs: List<String> = List(12) { "output_$it" },
    val minFaceSize: Int = 12,
    val featherFraction: Float = 0.1f,
    val strength: Float = 1f,
    val minSamplingScale: Float = 0.5f,
    val eyePass: Boolean = true,
    val eyeRadiusX: Float = 0.35f,
    val eyeRadiusY: Float = 0.22f,
    val eyeFeather: Float = 0.12f,
    val eyeBlurRadius: Float = 0.08f,
)
