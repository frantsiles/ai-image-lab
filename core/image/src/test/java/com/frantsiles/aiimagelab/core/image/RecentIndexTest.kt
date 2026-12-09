package com.frantsiles.aiimagelab.core.image

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentIndexTest {

    private val a = "a".repeat(64)
    private val b = "b".repeat(64)
    private val c = "c".repeat(64)

    @Test
    fun `touch pone la foto al frente sin repetirla`() {
        val entries = listOf(RecentEntry(a, 1), RecentEntry(b, 2), RecentEntry(c, 3))
        val update = RecentIndex.touch(entries, b, nowMillis = 10, limit = 5)
        assertEquals(listOf(b, a, c), update.entries.map { it.id })
        assertEquals(10L, update.entries.first().openedAtMillis)
        assertEquals(emptyList<RecentEntry>(), update.evicted)
    }

    @Test
    fun `touch descarta las mas viejas al pasar el limite`() {
        val entries = listOf(RecentEntry(a, 2), RecentEntry(b, 1))
        val update = RecentIndex.touch(entries, c, nowMillis = 3, limit = 2)
        assertEquals(listOf(c, a), update.entries.map { it.id })
        assertEquals(listOf(b), update.evicted.map { it.id })
    }

    @Test
    fun `serialize y parse son inversos`() {
        val entries = listOf(RecentEntry(a, 1_700_000_000_000), RecentEntry(b, 42))
        assertEquals(entries, RecentIndex.parse(RecentIndex.serialize(entries)))
    }

    @Test
    fun `parse ignora lineas danadas, repetidas e ids que no son hash`() {
        val text = listOf(
            "$a\t5",
            "basura",
            "$b\tno-es-numero",
            "../../etc/passwd\t1",
            "$a\t9",
            "",
            "$c\t7",
        ).joinToString("\n")
        assertEquals(listOf(RecentEntry(a, 5), RecentEntry(c, 7)), RecentIndex.parse(text))
    }

    @Test
    fun `remove quita solo esa foto`() {
        val entries = listOf(RecentEntry(a, 1), RecentEntry(b, 2))
        assertEquals(listOf(RecentEntry(b, 2)), RecentIndex.remove(entries, a))
    }
}
