package com.frantsiles.aiimagelab.ai.litert

/**
 * Lo que distingue a un modelo de inpainting de otro: dónde está, cómo se le pasan la imagen
 * y la máscara y cómo se lee su salida. El resto del proceso (recorte de contexto, escalado,
 * composición) es común y vive en [InpaintingTool].
 */
internal interface InpaintingModel {
    val key: String
    val shortName: String
    val displayName: String
    val description: String
    val assetPath: String

    /** Lado de la entrada y salida del modelo. */
    val size: Int

    /**
     * Tensores de entrada en el orden de la firma del modelo.
     *
     * @param pixels ARGB de la zona escalada a [size].
     * @param erase 1 donde hay que rellenar, 0 donde se conserva.
     */
    fun inputs(pixels: IntArray, erase: FloatArray): Array<FloatArray>

    /** Píxel ARGB opaco del resultado en [index], leído de la salida NCHW. */
    fun outputPixel(output: FloatArray, index: Int): Int
}

private const val CHANNEL_MASK = 0xFF
private const val OPAQUE = 0xFF shl 24

private fun argb(r: Int, g: Int, b: Int) = OPAQUE or (r shl 16) or (g shl 8) or b
private fun Int.red() = (this shr 16) and CHANNEL_MASK
private fun Int.green() = (this shr 8) and CHANNEL_MASK
private fun Int.blue() = this and CHANNEL_MASK

/**
 * MI-GAN 512 Places2 (Picsart AI Research, MIT). Rápido y liviano (16 MB); con huecos grandes
 * tiende a inventar piezas sueltas.
 * Entrada NCHW [1,4,512,512] = concat(conservar − 0,5, rgb · conservar), rgb en [−1, 1].
 * Salida NCHW [1,3,512,512] en [−1, 1].
 */
internal object MiGanModel : InpaintingModel {
    override val key = "migan"
    override val shortName = "MI-GAN"
    override val displayName = "Borrar objetos (MI-GAN)"
    override val description = "MI-GAN (Places2, 16 MB). Rápido; con huecos grandes puede inventar piezas sueltas."
    override val assetPath = "models/migan_fp16.tflite"
    override val size = 512

    private const val HALF_RANGE = 127.5f
    private const val MASK_OFFSET = 0.5f

    override fun inputs(pixels: IntArray, erase: FloatArray): Array<FloatArray> {
        val plane = size * size
        val tensor = FloatArray(4 * plane)
        for (i in 0 until plane) {
            val keep = 1f - erase[i]
            val p = pixels[i]
            tensor[i] = keep - MASK_OFFSET
            tensor[plane + i] = (p.red() / HALF_RANGE - 1f) * keep
            tensor[2 * plane + i] = (p.green() / HALF_RANGE - 1f) * keep
            tensor[3 * plane + i] = (p.blue() / HALF_RANGE - 1f) * keep
        }
        return arrayOf(tensor)
    }

    override fun outputPixel(output: FloatArray, index: Int): Int {
        val plane = size * size
        fun channel(v: Float) = ((v + 1f) * HALF_RANGE).toInt().coerceIn(0, CHANNEL_MASK)
        return argb(channel(output[index]), channel(output[plane + index]), channel(output[2 * plane + index]))
    }
}

/**
 * big-LaMa 512 Places2 (Suvorov et al., Apache-2.0), grafo reescrito para GPU. Más lento y pesado
 * (104 MB) pero hecho para huecos grandes: sus convoluciones de Fourier ven toda la zona a la vez.
 * Entradas NCHW: imagen [1,3,512,512] RGB en [0, 1] y máscara [1,1,512,512] (1 = rellenar).
 * Salida NCHW [1,3,512,512] en [0, 255].
 */
internal object BigLamaModel : InpaintingModel {
    override val key = "big-lama"
    override val shortName = "LaMa"
    override val displayName = "Borrar objetos (LaMa)"
    override val description = "big-LaMa (Places2, 104 MB). Más lento, pero hecho para huecos grandes."
    override val assetPath = "models/big_lama_gpu_fp16.tflite"
    override val size = 512

    private const val CHANNEL_MAX = 255f

    override fun inputs(pixels: IntArray, erase: FloatArray): Array<FloatArray> {
        val plane = size * size
        val image = FloatArray(3 * plane)
        for (i in 0 until plane) {
            // La zona a rellenar va en negro: así el modelo no puede copiar lo que se quiere borrar
            val keep = 1f - erase[i]
            val p = pixels[i]
            image[i] = p.red() / CHANNEL_MAX * keep
            image[plane + i] = p.green() / CHANNEL_MAX * keep
            image[2 * plane + i] = p.blue() / CHANNEL_MAX * keep
        }
        return arrayOf(image, erase)
    }

    override fun outputPixel(output: FloatArray, index: Int): Int {
        val plane = size * size
        fun channel(v: Float) = v.toInt().coerceIn(0, CHANNEL_MASK)
        return argb(channel(output[index]), channel(output[plane + index]), channel(output[2 * plane + index]))
    }
}
