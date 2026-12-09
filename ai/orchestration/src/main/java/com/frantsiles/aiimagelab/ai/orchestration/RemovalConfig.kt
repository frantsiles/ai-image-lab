package com.frantsiles.aiimagelab.ai.orchestration

/**
 * @property plan candidatos a generar, en orden. Con LaMa en GPU (~0,9 s) el plan por defecto tarda ~4 s.
 * @property dilationFraction cuánto se agranda la máscara inteligente, como fracción del lado mayor de la
 *   foto, para incluir el borde y la sombra del objeto.
 * @property minDilation dilatación mínima en píxeles.
 * @property patchMarginFraction margen alrededor de la marca que se guarda de cada candidato (para el
 *   borde suave del relleno), como fracción del lado mayor de la foto.
 * @property metricSize lado de las máscaras reducidas con que se comparan los intentos de ajuste.
 * @property ringMargin holgura del anillo de puntos "esto no" alrededor de la marca, como fracción de la foto.
 * @property ringPointsPerSide puntos por lado de ese anillo.
 * @property minIou coincidencia mínima entre el ajuste y lo pintado; por debajo, el ajuste se rechaza.
 * @property limitFraction cuánto puede salirse el ajuste de lo pintado, como fracción del lado mayor.
 */
data class RemovalConfig(
    val plan: List<CandidateSpec> = DEFAULT_PLAN,
    val dilationFraction: Float = 0.004f,
    val minDilation: Float = 3f,
    val patchMarginFraction: Float = 0.03f,
    val metricSize: Int = 256,
    val ringMargin: Float = 0.03f,
    val ringPointsPerSide: Int = 6,
    val minIou: Float = 0.15f,
    val limitFraction: Float = 0.01f,
) {
    companion object {
        val DEFAULT_PLAN = listOf(
            CandidateSpec("LaMa", contextScale = 2f),
            CandidateSpec("LaMa", contextScale = 3f),
            CandidateSpec("LaMa", contextScale = 1.5f),
            CandidateSpec("LaMa", contextScale = 2f, mirrored = true),
            CandidateSpec("MI-GAN", contextScale = 2f),
        )
    }
}
