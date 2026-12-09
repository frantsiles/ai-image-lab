package com.frantsiles.aiimagelab.core.image

/**
 * Medidas sobre máscaras en píxeles ARGB (solo importa el alfa). Kotlin puro para poder probarlo.
 * Se usan con máscaras reducidas (p. ej. 256 px), así que recorrer todos los píxeles es barato.
 */
object MaskGeometry {

    private const val ALPHA_SHIFT = 24
    private const val HALF_ALPHA = 128

    private fun IntArray.isOn(i: Int) = (this[i] ushr ALPHA_SHIFT) >= HALF_ALPHA

    /**
     * Intersección sobre unión (IoU) de dos máscaras del mismo tamaño: 1 = idénticas, 0 = sin solape.
     * Se usa para elegir el ajuste que más coincide con lo que pintó el usuario.
     */
    fun iou(a: IntArray, b: IntArray): Float {
        require(a.size == b.size) { "Las máscaras deben tener el mismo tamaño" }
        var intersection = 0
        var union = 0
        for (i in a.indices) {
            val inA = a.isOn(i)
            val inB = b.isOn(i)
            if (inA && inB) intersection++
            if (inA || inB) union++
        }
        return if (union == 0) 0f else intersection.toFloat() / union
    }

    /** Centro de masa de lo marcado, normalizado a [0, 1], o null si la máscara está vacía. */
    fun centroid(pixels: IntArray, width: Int, height: Int): NormalizedPoint? {
        require(pixels.size == width * height) { "La máscara no coincide con sus dimensiones" }
        var sumX = 0L
        var sumY = 0L
        var count = 0L
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (pixels.isOn(y * width + x)) {
                    sumX += x
                    sumY += y
                    count++
                }
            }
        }
        if (count == 0L) return null
        return NormalizedPoint((sumX.toFloat() / count + 0.5f) / width, (sumY.toFloat() / count + 0.5f) / height)
    }

    /**
     * Puntos sobre el contorno de un rectángulo que rodea [bounds] con [margin] de holgura, en
     * coordenadas normalizadas. Sirven como indicación "esto no es el objeto": lo que queda fuera
     * de la marca. Los puntos que caerían fuera de la imagen se descartan.
     *
     * @param margin holgura como fracción del tamaño de la imagen.
     * @param perSide puntos por lado.
     */
    fun ring(bounds: PixelRect, width: Int, height: Int, margin: Float, perSide: Int): List<NormalizedPoint> {
        require(perSide >= 2) { "Se necesitan al menos 2 puntos por lado" }
        val left = bounds.left.toFloat() / width - margin
        val top = bounds.top.toFloat() / height - margin
        val right = bounds.right.toFloat() / width + margin
        val bottom = bounds.bottom.toFloat() / height + margin
        val last = perSide - 1
        fun lerp(a: Float, b: Float, i: Int) = a + (b - a) * i / last
        val points = buildList {
            for (i in 0 until last) add(NormalizedPoint(lerp(left, right, i), top))
            for (i in 0 until last) add(NormalizedPoint(right, lerp(top, bottom, i)))
            for (i in 0 until last) add(NormalizedPoint(lerp(right, left, i), bottom))
            for (i in 0 until last) add(NormalizedPoint(left, lerp(bottom, top, i)))
        }
        return points.filter { it.x in 0f..1f && it.y in 0f..1f }
    }

    /** Máscara booleana (true = marcado) a partir de píxeles ARGB. */
    fun toBooleans(pixels: IntArray): BooleanArray = BooleanArray(pixels.size) { pixels.isOn(it) }

    /** Píxeles ARGB (alfa 255 o 0) a partir de una máscara booleana. */
    fun toPixels(mask: BooleanArray): IntArray = IntArray(mask.size) { if (mask[it]) OPAQUE else 0 }

    /**
     * Agranda la zona marcada [radius] píxeles (vecindad cuadrada). Se hace en dos pasadas, horizontal
     * y vertical, con ventana deslizante: el costo no crece con el cuadrado del radio.
     */
    fun dilate(mask: BooleanArray, width: Int, height: Int, radius: Int): BooleanArray {
        if (radius <= 0) return mask.copyOf()
        val horizontal = BooleanArray(mask.size)
        for (y in 0 until height) slidingMax(width, radius, { mask[y * width + it] }) { x, v -> horizontal[y * width + x] = v }
        val result = BooleanArray(mask.size)
        for (x in 0 until width) slidingMax(height, radius, { horizontal[it * width + x] }) { y, v -> result[y * width + x] = v }
        return result
    }

    /**
     * Achica la zona marcada [radius] píxeles. Lo que está fuera de la imagen cuenta como no marcado,
     * así un objeto pegado al borde también se achica por ese lado (y el cierre no lo estira hasta el borde).
     */
    fun erode(mask: BooleanArray, width: Int, height: Int, radius: Int): BooleanArray {
        if (radius <= 0) return mask.copyOf()
        // Se agrega un marco de "no marcado" de ancho radius, se dilata el complemento y se recorta
        val pw = width + 2 * radius
        val ph = height + 2 * radius
        val inverted = BooleanArray(pw * ph) { i ->
            val x = i % pw - radius
            val y = i / pw - radius
            x !in 0 until width || y !in 0 until height || !mask[y * width + x]
        }
        val grown = dilate(inverted, pw, ph, radius)
        return BooleanArray(mask.size) { i -> !grown[(i / width + radius) * pw + (i % width + radius)] }
    }

    /**
     * Cierre morfológico: agranda y vuelve a achicar. Une partes separadas por franjas angostas
     * (p. ej. los chorreados oscuros de un pastel que el segmentador dejó fuera) sin agrandar el contorno.
     */
    fun close(mask: BooleanArray, width: Int, height: Int, radius: Int): BooleanArray =
        erode(dilate(mask, width, height, radius), width, height, radius)

    /** Marca los huecos: zonas sin marcar que no tocan el borde de la imagen. */
    fun fillHoles(mask: BooleanArray, width: Int, height: Int): BooleanArray {
        val outside = BooleanArray(mask.size)
        val queue = ArrayDeque<Int>()
        fun visit(i: Int) {
            if (!mask[i] && !outside[i]) {
                outside[i] = true
                queue.addLast(i)
            }
        }
        for (x in 0 until width) { visit(x); visit((height - 1) * width + x) }
        for (y in 0 until height) { visit(y * width); visit(y * width + width - 1) }
        while (queue.isNotEmpty()) {
            val i = queue.removeFirst()
            val x = i % width
            val y = i / width
            if (x > 0) visit(i - 1)
            if (x < width - 1) visit(i + 1)
            if (y > 0) visit(i - width)
            if (y < height - 1) visit(i + width)
        }
        return BooleanArray(mask.size) { mask[it] || !outside[it] }
    }

    /** Máximo (OR) en una ventana de ±[radius] a lo largo de una línea de [length] valores. */
    private inline fun slidingMax(length: Int, radius: Int, get: (Int) -> Boolean, set: (Int, Boolean) -> Unit) {
        var count = 0
        for (i in 0..minOf(radius, length - 1)) if (get(i)) count++
        for (i in 0 until length) {
            set(i, count > 0)
            val leaving = i - radius
            val entering = i + radius + 1
            if (leaving >= 0 && get(leaving)) count--
            if (entering < length && get(entering)) count++
        }
    }

    private const val OPAQUE = 0xFF shl ALPHA_SHIFT
}
