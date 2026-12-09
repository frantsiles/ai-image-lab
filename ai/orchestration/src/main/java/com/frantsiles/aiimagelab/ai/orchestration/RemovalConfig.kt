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
 * @property morphologySize lado de la máscara reducida en la que se cierran y rellenan huecos.
 * @property closeFraction radio del cierre morfológico, como fracción de ese lado. Une partes del objeto
 *   que el segmentador separó por franjas angostas (chorreados oscuros, sombras internas).
 * @property scoreWeights peso de cada métrica en el puntaje de candidatos (ver ADR 0007). La coherencia
 *   local pesa más: es la que distingue entre candidatos de la misma foto (detecta manchas e inventos).
 * @property contextTileFraction ancho de las franjas vecinas para el embedding de entorno, como fracción
 *   del tamaño de la marca.
 * @property duplicateThreshold diferencia media por canal (0 a 255) por debajo de la cual dos candidatos se
 *   consideran iguales. Pasa con objetos grandes: contexto ×2 y ×3 terminan usando la foto entera.
 * @property minScoreGap diferencia mínima (0 a 1) entre el primero y el segundo para recomendar uno; por
 *   debajo, se considera empate y no se recomienda ninguno.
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
    val morphologySize: Int = 512,
    val closeFraction: Float = 0.015f,
    val scoreWeights: Map<ScoreMetric, Float> = DEFAULT_WEIGHTS,
    val contextTileFraction: Float = 0.25f,
    val minScoreGap: Float = 0.03f,
    val duplicateThreshold: Float = 1f,
) {
    companion object {
        val DEFAULT_WEIGHTS = mapOf(
            ScoreMetric.LOCAL to 0.45f,
            ScoreMetric.REAPPEARANCE to 0.20f,
            ScoreMetric.CONTEXT to 0.15f,
            ScoreMetric.TEXTURE to 0.15f,
            ScoreMetric.SEAM to 0.05f,
        )

        val DEFAULT_PLAN = listOf(
            CandidateSpec("LaMa", contextScale = 2f),
            CandidateSpec("LaMa", contextScale = 3f),
            CandidateSpec("LaMa", contextScale = 1.5f),
            CandidateSpec("LaMa", contextScale = 2f, mirrored = true),
            CandidateSpec("MI-GAN", contextScale = 2f),
        )
    }
}
