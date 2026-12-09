package com.frantsiles.aiimagelab.ai.litert.face

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import com.frantsiles.aiimagelab.ai.litert.BuildConfig
import com.frantsiles.aiimagelab.ai.litert.LiteRtModelRunner
import com.frantsiles.aiimagelab.ai.litert.ModelSource
import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.ToolError
import com.frantsiles.aiimagelab.core.ai.ToolParams
import com.frantsiles.aiimagelab.core.ai.ToolResult
import com.frantsiles.aiimagelab.core.ai.ToolTask
import java.io.File
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Corrige rostros con GFPGAN v1.4 sobre LiteRT: YuNet encuentra cada cara y sus 5 puntos, la cara se
 * alinea a la plantilla FFHQ en un recorte de 512 px, GFPGAN la rehace y se pega de vuelta en su lugar
 * con el borde difuminado. El resto de la imagen no cambia.
 *
 * El detector corre siempre en CPU (es chico); GFPGAN en el backend de la herramienta.
 */
internal class FaceRestorationTool(
    private val context: Context,
    private val config: FaceRestorationConfig,
    override val backend: InferenceBackend,
) : ImageTool {

    override val id = "face-restoration.gfpgan.litert.${backend.name.lowercase()}"
    override val displayName = "Corregir rostros"
    override val modelName = "GFPGAN v1.4"
    override val description = "GFPGAN v1.4 con el detector YuNet. Encuentra los rostros, los rehace " +
        "con más detalle y los vuelve a poner en su lugar."
    override val runtime = "LiteRT ${BuildConfig.LITERT_VERSION}"
    override val task = ToolTask.FACE_RESTORATION

    private val modelDir: File? get() = context.getExternalFilesDir(null)?.let { File(it, config.modelDir) }

    private var detector: LiteRtModelRunner? = null
    private var restorer: LiteRtModelRunner? = null
    private val decoder = YuNetDecoder(config.detector)

    override suspend fun prepare(): ToolResult<Unit> {
        val dir = modelDir
        if (dir == null || listOf(config.detectorFile, config.restorerFile).any { !File(dir, it).isFile }) {
            return ToolResult.Failure(ToolError.ModelNotFound("$modelName (cópialo con ./gradlew :ai:litert:pushGfpgan)"))
        }
        val det = detector ?: LiteRtModelRunner(
            context, ModelSource.File(File(dir, config.detectorFile)), InferenceBackend.CPU, "yunet-$id",
        ).also { detector = it }
        val res = restorer ?: LiteRtModelRunner(
            context, ModelSource.File(File(dir, config.restorerFile)), backend, "gfpgan-$id",
        ).also { restorer = it }
        val detectorReady = det.prepare()
        if (detectorReady is ToolResult.Failure) return detectorReady
        return res.prepare()
    }

    override suspend fun process(input: Bitmap, mask: Bitmap?, params: ToolParams): ToolResult<Bitmap> {
        val det = detector
        val res = restorer
        if (det == null || res == null) {
            return ToolResult.Failure(ToolError.Failed(IllegalStateException("Falta llamar a prepare()")))
        }
        val faces = when (val found = detect(det, input)) {
            is ToolResult.Success -> found.value
            is ToolResult.Failure -> return found
        }
        if (faces.isEmpty()) return ToolResult.Failure(ToolError.NothingDetected("rostros"))
        return res.withSession { session ->
            val output = input.copy(Bitmap.Config.ARGB_8888, true)
            val pasteMask = featherMask(config.faceSize, (config.faceSize * config.featherFraction).roundToInt())
            faces.forEach { face -> restoreFace(session, input, output, face, pasteMask) }
            if (input.hasAlpha()) keepOriginalAlpha(input, output)
            ToolResult.Success(output)
        }
    }

    override suspend fun release() {
        detector?.release()
        restorer?.release()
    }

    // ---------- Detección ----------

    /** Escala la imagen para que entre en la entrada cuadrada de YuNet (arriba a la izquierda, con relleno). */
    private suspend fun detect(det: LiteRtModelRunner, input: Bitmap): ToolResult<List<DetectedFace>> {
        val size = config.detector.inputSize
        val scale = size.toFloat() / max(input.width, input.height)
        val letterbox = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        Canvas(letterbox).drawBitmap(input, Matrix().apply { setScale(scale, scale) }, Paint(Paint.FILTER_BITMAP_FLAG))
        val pixels = IntArray(size * size).also { letterbox.getPixels(it, 0, size, 0, 0, size, size) }
        letterbox.recycle()
        // YuNet espera BGR en 0..255, NCHW
        val plane = size * size
        val chw = FloatArray(CHANNELS * plane)
        for (i in 0 until plane) {
            val p = pixels[i]
            chw[i] = (p and CHANNEL_MASK).toFloat()
            chw[plane + i] = ((p shr 8) and CHANNEL_MASK).toFloat()
            chw[2 * plane + i] = ((p shr 16) and CHANNEL_MASK).toFloat()
        }
        return det.withSession { session ->
            val out = session.runNamed(mapOf(config.detectorInput to chw), config.detectorOutputs)
            val names = config.detectorOutputs
            val levelCount = config.detector.strides.size
            val levels = List(levelCount) { level ->
                YuNetDecoder.Level(
                    cls = out.getValue(names[level]),
                    obj = out.getValue(names[levelCount + level]),
                    bbox = out.getValue(names[2 * levelCount + level]),
                    kps = out.getValue(names[3 * levelCount + level]),
                )
            }
            val faces = decoder.decode(levels)
                .map { it.scaled(1f / scale) }
                .filter { min(it.width, it.height) >= config.minFaceSize }
            ToolResult.Success(faces)
        }
    }

    // ---------- Restauración ----------

    private fun restoreFace(
        session: LiteRtModelRunner.Session,
        input: Bitmap,
        output: Bitmap,
        face: DetectedFace,
        pasteMask: FloatArray,
    ) {
        val size = config.faceSize
        val toAligned = Similarity.estimate(face.landmarks, FaceTemplate.ffhq(size))
        val aligned = alignedCrop(input, toAligned)
        val plane = size * size
        val pixels = IntArray(plane).also { aligned.getPixels(it, 0, size, 0, 0, size, size) }

        // GFPGAN: RGB NCHW en [-1, 1]
        val chw = FloatArray(CHANNELS * plane)
        for (i in 0 until plane) {
            val p = pixels[i]
            chw[i] = ((p shr 16) and CHANNEL_MASK) / HALF_RANGE - 1f
            chw[plane + i] = ((p shr 8) and CHANNEL_MASK) / HALF_RANGE - 1f
            chw[2 * plane + i] = (p and CHANNEL_MASK) / HALF_RANGE - 1f
        }
        var restored = session.run(chw)
        if (config.eyePass) restored = refineEyes(session, restored, toAligned, face)
        for (i in 0 until plane) {
            val alpha = (pasteMask[i] * config.strength * CHANNEL_MASK).roundToInt().coerceIn(0, CHANNEL_MASK)
            pixels[i] = (alpha shl ALPHA_SHIFT) or
                (toChannel(restored[i]) shl 16) or
                (toChannel(restored[plane + i]) shl 8) or
                toChannel(restored[2 * plane + i])
        }
        aligned.setPixels(pixels, 0, size, 0, 0, size, size)

        // De vuelta a la imagen con la transformación inversa; el alfa difumina el borde
        val back = Matrix().apply { setValues(toAligned.inverse().toMatrixValues()) }
        Canvas(output).drawBitmap(aligned, back, Paint(Paint.FILTER_BITMAP_FLAG))
        aligned.recycle()
    }

    /**
     * Segunda pasada: desenfoca la cara ya restaurada y la pasa otra vez por GFPGAN, que la rearma y dibuja
     * los ojos de nuevo. De esa pasada solo se toma la zona de los ojos. Ver [EyeRefinement].
     */
    private fun refineEyes(
        session: LiteRtModelRunner.Session,
        first: FloatArray,
        toAligned: Similarity,
        face: DetectedFace,
    ): FloatArray {
        val size = config.faceSize
        val template = FaceTemplate.ffhq(size)
        val eyeDistance = template[2] - template[0]
        // Los ojos donde quedaron tras alinear (en una cara deforme no caen justo en la plantilla)
        val eyes = FloatArray(4) { i ->
            val x = face.landmarks[i - i % 2]
            val y = face.landmarks[i - i % 2 + 1]
            if (i % 2 == 0) toAligned.mapX(x, y) else toAligned.mapY(x, y)
        }
        val mask = EyeRefinement.eyeMask(
            size, eyes,
            radiusX = config.eyeRadiusX * eyeDistance,
            radiusY = config.eyeRadiusY * eyeDistance,
            feather = config.eyeFeather * eyeDistance,
        )
        val blurred = EyeRefinement.blur(first, size, (config.eyeBlurRadius * eyeDistance).roundToInt().coerceAtLeast(1))
        val second = session.run(blurred)
        return EyeRefinement.blend(first, second, mask)
    }

    /**
     * Recorte alineado de la cara. Fuera de la imagen se repite el borde (mejor que negro para GFPGAN).
     * Si la cara es mucho más grande que el recorte, primero se reduce la zona a la mitad las veces necesarias.
     */
    private fun alignedCrop(input: Bitmap, toAligned: Similarity): Bitmap {
        val size = config.faceSize
        var source = input
        var transform = toAligned
        if (toAligned.scale < config.minSamplingScale) {
            val (region, x0, y0) = sourceRegion(input, toAligned.inverse())
            var reduced = region
            var factor = 1f
            while (toAligned.scale * factor < config.minSamplingScale && reduced.width > 1 && reduced.height > 1) {
                val next = Bitmap.createScaledBitmap(reduced, reduced.width / 2, reduced.height / 2, true)
                factor *= reduced.width.toFloat() / next.width
                if (reduced !== input) reduced.recycle()
                reduced = next
            }
            // Coordenadas de la reducción → imagen original: o = q·factor + (x0, y0)
            source = reduced
            transform = Similarity(
                a = toAligned.a * factor,
                b = toAligned.b * factor,
                tx = toAligned.mapX(x0.toFloat(), y0.toFloat()),
                ty = toAligned.mapY(x0.toFloat(), y0.toFloat()),
            )
        }
        val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setValues(transform.toMatrixValues()) })
        }
        val aligned = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        Canvas(aligned).drawRect(0f, 0f, size.toFloat(), size.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader })
        if (source !== input) source.recycle()
        return aligned
    }

    /** Zona de la imagen que cubre el recorte alineado, con un margen, y su esquina superior izquierda. */
    private fun sourceRegion(input: Bitmap, fromAligned: Similarity): Triple<Bitmap, Int, Int> {
        val size = config.faceSize.toFloat()
        val corners = listOf(0f to 0f, size to 0f, 0f to size, size to size)
        val xs = corners.map { (x, y) -> fromAligned.mapX(x, y) }
        val ys = corners.map { (x, y) -> fromAligned.mapY(x, y) }
        val left = floor(xs.min()).toInt().coerceIn(0, input.width - 1)
        val top = floor(ys.min()).toInt().coerceIn(0, input.height - 1)
        val right = ceil(xs.max()).toInt().coerceIn(left + 1, input.width)
        val bottom = ceil(ys.max()).toInt().coerceIn(top + 1, input.height)
        return Triple(Bitmap.createBitmap(input, left, top, right - left, bottom - top), left, top)
    }

    /** Con transparencia (p. ej. tras quitar el fondo), el borde difuminado no debe pintar el fondo vacío. */
    private fun keepOriginalAlpha(input: Bitmap, output: Bitmap) {
        val paint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        Canvas(output).drawBitmap(input, 0f, 0f, paint)
    }

    private fun toChannel(value: Float): Int = ((value + 1f) * HALF_RANGE).roundToInt().coerceIn(0, CHANNEL_MASK)

    private companion object {
        const val CHANNELS = 3
        const val CHANNEL_MASK = 0xFF
        const val HALF_RANGE = 127.5f
        const val ALPHA_SHIFT = 24
    }
}
