package com.frantsiles.aiimagelab.ai.mnn

/**
 * Tokenizador BPE de CLIP (el de Stable Diffusion 1.x), sin dependencias de Android.
 *
 * Arma el vocabulario como el original de OpenAI: los 256 caracteres de bytes, los mismos con `</w>`,
 * una entrada por cada fusión de [merges] y los dos especiales. Así basta con `merges.txt`.
 * Omite `ftfy` y el des-escapado HTML del original: para prompts escritos a mano no cambian nada.
 */
class ClipTokenizer(merges: List<String>, private val config: Config = Config()) {

    /**
     * @property maxLength largo fijo de la secuencia (77 en CLIP).
     * @property mergeCount fusiones que usa CLIP del archivo (49152 − 256 − 2).
     */
    data class Config(
        val maxLength: Int = 77,
        val mergeCount: Int = 48_894,
        val startToken: String = "<|startoftext|>",
        val endToken: String = "<|endoftext|>",
    )

    private val byteEncoder: Map<Int, Char> = bytesToUnicode()
    private val ranks: Map<Pair<String, String>, Int>
    private val encoder: Map<String, Int>

    val startId: Int
    val endId: Int

    init {
        val pairs = merges
            .asSequence()
            .filterNot { it.startsWith(VERSION_PREFIX) || it.isBlank() }
            .take(config.mergeCount)
            .map { line ->
                val parts = line.trim().split(' ')
                require(parts.size == 2) { "Línea de merges inválida: '$line'" }
                parts[0] to parts[1]
            }
            .toList()
        require(pairs.size == config.mergeCount) {
            "merges.txt trae ${pairs.size} fusiones; se esperaban ${config.mergeCount}"
        }
        ranks = pairs.withIndex().associate { (index, pair) -> pair to index }
        val vocab = buildList {
            val base = byteEncoder.values.map(Char::toString)
            addAll(base)
            addAll(base.map { it + WORD_END })
            addAll(pairs.map { it.first + it.second })
            add(config.startToken)
            add(config.endToken)
        }
        encoder = vocab.withIndex().associate { (index, token) -> token to index }
        startId = encoder.getValue(config.startToken)
        endId = encoder.getValue(config.endToken)
    }

    /**
     * Devuelve exactamente [Config.maxLength] ids: inicio, el texto, fin y relleno con el id de fin
     * (como hace el pipeline de SD 1.x). Si el texto es más largo, se corta.
     */
    fun encode(text: String): IntArray {
        val clean = WHITESPACE.replace(text, " ").trim().lowercase()
        val ids = ArrayList<Int>(config.maxLength)
        ids += startId
        for (match in PATTERN.findAll(clean)) {
            val unicode = match.value.toByteArray(Charsets.UTF_8)
                .joinToString("") { byteEncoder.getValue(it.toInt() and 0xFF).toString() }
            bpe(unicode).mapTo(ids) { encoder.getValue(it) }
        }
        val body = ids.take(config.maxLength - 1)
        return IntArray(config.maxLength) { i -> if (i < body.size) body[i] else endId }
    }

    /** Fusiona los pares de menor rango hasta que no quede ninguno conocido. */
    private fun bpe(token: String): List<String> {
        var word = token.dropLast(1).map(Char::toString) + (token.last() + WORD_END)
        while (word.size > 1) {
            val best = word.zipWithNext().minByOrNull { ranks[it] ?: Int.MAX_VALUE } ?: break
            if (best !in ranks) break
            val merged = ArrayList<String>(word.size)
            var i = 0
            while (i < word.size) {
                if (i < word.size - 1 && word[i] == best.first && word[i + 1] == best.second) {
                    merged += best.first + best.second
                    i += 2
                } else {
                    merged += word[i]
                    i += 1
                }
            }
            word = merged
        }
        return word
    }

    private companion object {
        const val VERSION_PREFIX = "#version"
        const val WORD_END = "</w>"
        val WHITESPACE = Regex("\\s+")

        /** Patrón de CLIP: especiales, contracciones, letras, dígitos sueltos y signos. */
        val PATTERN = Regex(
            """<\|startoftext\|>|<\|endoftext\|>|'s|'t|'re|'ve|'m|'ll|'d|\p{L}+|\p{N}|[^\s\p{L}\p{N}]+""",
            RegexOption.IGNORE_CASE,
        )

        /** Mapa reversible de bytes a caracteres imprimibles (el de GPT-2 y CLIP). */
        fun bytesToUnicode(): Map<Int, Char> {
            val printable = ('!'.code..'~'.code) + ('¡'.code..'¬'.code) + ('®'.code..'ÿ'.code)
            val result = LinkedHashMap<Int, Char>()
            printable.forEach { result[it] = it.toChar() }
            var extra = 0
            for (b in 0 until 256) {
                if (b !in result) {
                    result[b] = (256 + extra).toChar()
                    extra++
                }
            }
            // El orden del vocabulario es el de los bytes imprimibles primero y luego el resto
            return result
        }
    }
}
