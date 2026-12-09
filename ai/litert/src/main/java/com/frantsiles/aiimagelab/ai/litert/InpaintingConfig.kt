package com.frantsiles.aiimagelab.ai.litert

/**
 * Parámetros comunes del borrado de objetos.
 *
 * @property contextScale cuánto contexto se toma alrededor de lo marcado (2 = el doble del tamaño de la marca).
 *   Más contexto ayuda a que el relleno combine con el entorno, pero reduce el detalle por píxel.
 * @property minContextSide lado mínimo de la zona recortada, en píxeles de la imagen.
 * @property maskThreshold alfa a partir del cual un píxel de la máscara se considera "borrar" para el modelo.
 * @property featherFraction radio del borde suave al pegar el relleno, como fracción del lado de la zona.
 * @property minFeatherRadius radio mínimo del borde suave, en píxeles.
 * @property slowModelBenchmarkRuns corridas medidas en el laboratorio para modelos lentos (big-LaMa).
 */
data class InpaintingConfig(
    val contextScale: Float = 2f,
    val minContextSide: Int = 512,
    val maskThreshold: Int = 128,
    val featherFraction: Float = 0.01f,
    val minFeatherRadius: Float = 2f,
    val slowModelBenchmarkRuns: Int = 3,
)
