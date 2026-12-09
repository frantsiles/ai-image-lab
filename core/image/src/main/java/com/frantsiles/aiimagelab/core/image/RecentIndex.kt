package com.frantsiles.aiimagelab.core.image

/** Una foto reciente: [id] es el hash de su contenido, así la misma foto no se repite. */
data class RecentEntry(val id: String, val openedAtMillis: Long)

/**
 * Orden de las fotos recientes, sin dependencias de Android para probarlo en JVM.
 * La más reciente va primero.
 */
object RecentIndex {

    /** Resultado de registrar una apertura: la lista nueva y las entradas que salieron por el límite. */
    data class Update(val entries: List<RecentEntry>, val evicted: List<RecentEntry>)

    /** Pone [id] al frente (o lo agrega) y recorta la lista a [limit] entradas. */
    fun touch(entries: List<RecentEntry>, id: String, nowMillis: Long, limit: Int): Update {
        require(limit > 0) { "El límite de recientes debe ser positivo" }
        val reordered = listOf(RecentEntry(id, nowMillis)) + entries.filter { it.id != id }
        return Update(reordered.take(limit), reordered.drop(limit))
    }

    fun remove(entries: List<RecentEntry>, id: String): List<RecentEntry> = entries.filter { it.id != id }

    /** Una línea por entrada: `id<TAB>milisegundos`. */
    fun serialize(entries: List<RecentEntry>): String =
        entries.joinToString(separator = "\n") { "${it.id}$SEPARATOR${it.openedAtMillis}" }

    /** Ignora líneas dañadas y repetidas en vez de fallar: perder un reciente no es grave. */
    fun parse(text: String): List<RecentEntry> =
        text.lineSequence()
            .mapNotNull { line ->
                val parts = line.trim().split(SEPARATOR)
                val id = parts.getOrNull(0)?.takeIf { ID_PATTERN.matches(it) }
                val openedAt = parts.getOrNull(1)?.toLongOrNull()
                if (parts.size == 2 && id != null && openedAt != null) RecentEntry(id, openedAt) else null
            }
            .distinctBy { it.id }
            .toList()

    private const val SEPARATOR = '\t'

    /** Hash hexadecimal en minúsculas: evita que una línea dañada apunte fuera de la carpeta. */
    private val ID_PATTERN = Regex("[0-9a-f]{16,64}")
}
