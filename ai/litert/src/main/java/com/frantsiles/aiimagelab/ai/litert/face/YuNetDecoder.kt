package com.frantsiles.aiimagelab.ai.litert.face

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Rostro detectado, en píxeles de la imagen de entrada del detector.
 *
 * @property landmarks 5 puntos (x, y) intercalados: ojo izquierdo de la imagen, ojo derecho, punta de la
 *   nariz, comisura izquierda y comisura derecha (el orden de YuNet y de la plantilla FFHQ).
 */
internal data class DetectedFace(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val score: Float,
    val landmarks: FloatArray,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    /** La misma cara en otra escala (p. ej. de los 640 px del detector a la imagen original). */
    fun scaled(factor: Float) = copy(
        left = left * factor,
        top = top * factor,
        right = right * factor,
        bottom = bottom * factor,
        landmarks = FloatArray(landmarks.size) { landmarks[it] * factor },
    )

    override fun equals(other: Any?) = other is DetectedFace && left == other.left && top == other.top &&
        right == other.right && bottom == other.bottom && score == other.score && landmarks.contentEquals(other.landmarks)

    override fun hashCode() = 31 * listOf(left, top, right, bottom, score).hashCode() + landmarks.contentHashCode()
}

/**
 * Decodifica las salidas de YuNet (el detector de libfacedetection, el que usa OpenCV `FaceDetectorYN`).
 *
 * Por cada escala (stride) hay una rejilla de celdas y, por celda: probabilidad de clase y de objeto
 * (ya con sigmoide), caja (dx, dy, log w, log h) y 5 puntos (dx, dy) en unidades de stride.
 * El puntaje es √(clase·objeto). Igual que `FaceDetectorYN::postProcess` de OpenCV.
 */
internal class YuNetDecoder(private val config: Config = Config()) {

    /**
     * @property inputSize lado de la entrada cuadrada del modelo.
     * @property strides escalas de la red, de la más fina a la más gruesa.
     * @property scoreThreshold puntaje mínimo. OpenCV usa 0,9; con imágenes generadas los rostros
     *   suelen puntuar menos.
     * @property nmsThreshold IoU a partir del cual dos cajas se consideran la misma cara.
     * @property maxFaces cuántas caras devolver como máximo, las de mayor puntaje.
     */
    data class Config(
        val inputSize: Int = 640,
        val strides: List<Int> = listOf(8, 16, 32),
        val scoreThreshold: Float = 0.6f,
        val nmsThreshold: Float = 0.3f,
        val maxFaces: Int = 16,
    )

    /** Tensores de una escala, aplanados por celda (fila por fila). */
    class Level(val cls: FloatArray, val obj: FloatArray, val bbox: FloatArray, val kps: FloatArray)

    fun decode(levels: List<Level>): List<DetectedFace> {
        require(levels.size == config.strides.size) { "Se esperaban ${config.strides.size} escalas y llegaron ${levels.size}" }
        val candidates = ArrayList<DetectedFace>()
        levels.forEachIndexed { level, out ->
            val stride = config.strides[level]
            val cols = config.inputSize / stride
            val cells = cols * cols
            require(out.cls.size == cells && out.obj.size == cells && out.bbox.size == cells * BOX && out.kps.size == cells * KPS) {
                "Tamaños inesperados en la escala $stride"
            }
            for (idx in 0 until cells) {
                val score = sqrt(out.cls[idx].coerceIn(0f, 1f) * out.obj[idx].coerceIn(0f, 1f))
                if (score < config.scoreThreshold) continue
                val row = idx / cols
                val col = idx % cols
                val cx = (col + out.bbox[idx * BOX]) * stride
                val cy = (row + out.bbox[idx * BOX + 1]) * stride
                val w = exp(out.bbox[idx * BOX + 2]) * stride
                val h = exp(out.bbox[idx * BOX + 3]) * stride
                val landmarks = FloatArray(KPS) { k ->
                    val cell = if (k % 2 == 0) col else row
                    (out.kps[idx * KPS + k] + cell) * stride
                }
                candidates += DetectedFace(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, score, landmarks)
            }
        }
        return nonMaxSuppression(candidates)
    }

    /** Se queda con la caja de mayor puntaje y descarta las que se le superponen. */
    private fun nonMaxSuppression(faces: List<DetectedFace>): List<DetectedFace> {
        val kept = ArrayList<DetectedFace>()
        for (face in faces.sortedByDescending { it.score }) {
            if (kept.size == config.maxFaces) break
            if (kept.none { iou(it, face) > config.nmsThreshold }) kept += face
        }
        return kept
    }

    private companion object {
        const val BOX = 4
        const val KPS = 10

        fun iou(a: DetectedFace, b: DetectedFace): Float {
            val w = min(a.right, b.right) - max(a.left, b.left)
            val h = min(a.bottom, b.bottom) - max(a.top, b.top)
            if (w <= 0f || h <= 0f) return 0f
            val inter = w * h
            return inter / (a.width * a.height + b.width * b.height - inter)
        }
    }
}
