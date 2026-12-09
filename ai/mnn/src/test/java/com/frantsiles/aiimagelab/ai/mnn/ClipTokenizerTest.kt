package com.frantsiles.aiimagelab.ai.mnn

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class ClipTokenizerTest {

    /** Dos fusiones: "c"+"a" y "ca"+"t</w>". Ids: 512 = "ca", 513 = "cat</w>", 514 inicio, 515 fin. */
    private val tiny = ClipTokenizer(
        merges = listOf("#version: 0.2", "c a", "ca t</w>"),
        config = ClipTokenizer.Config(maxLength = 6, mergeCount = 2),
    )

    @Test
    fun `fusiona hasta formar la palabra y rellena con el id de fin`() {
        assertArrayEquals(intArrayOf(514, 513, 515, 515, 515, 515), tiny.encode("cat"))
    }

    @Test
    fun `pasa a minusculas y normaliza espacios`() {
        assertArrayEquals(tiny.encode("cat"), tiny.encode("   CAT  "))
    }

    @Test
    fun `sin fusiones usa los caracteres sueltos`() {
        // "a" (byte 97) es el carácter 64 del vocabulario base; con fin de palabra suma 256
        assertEquals(64 + 256, tiny.encode("a")[1])
    }

    @Test
    fun `corta los textos largos y conserva el id de fin`() {
        val ids = tiny.encode("cat cat cat cat cat cat")
        assertEquals(6, ids.size)
        assertEquals(515, ids.last())
    }

    @Test
    fun `con el merges real de CLIP da los ids conocidos`() {
        val merges = File(REAL_MERGES)
        assumeTrue("Falta $REAL_MERGES (se descarga con ./gradlew :ai:mnn:downloadSdxs)", merges.exists())
        val ids = ClipTokenizer(merges.readLines()).encode("a cute cat sitting on a wooden table, photo, high quality")
        val expected = intArrayOf(49406, 320, 2242, 2368, 4919, 525, 320, 9057, 2175, 267, 1125, 267, 1400, 3027, 49407)
        assertArrayEquals(expected, ids.copyOf(expected.size))
        assertEquals(77, ids.size)
    }

    private companion object {
        const val REAL_MERGES = "../../models/sdxs-512-dreamshaper/sdxs-ds-merges.txt"
    }
}
