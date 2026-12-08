package com.frantsiles.aiimagelab.core.ai

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Catálogo de herramientas disponibles. Cada módulo registra las suyas con
 * `@Binds @IntoSet` sobre [ImageTool]; agregar un runtime no requiere tocar este archivo.
 */
@Singleton
class ToolRegistry @Inject constructor(
    tools: Set<@JvmSuppressWildcards ImageTool>,
) {
    val tools: List<ImageTool> = tools.sortedWith(compareBy({ it.displayName }, { it.backend }))

    fun find(id: String): ImageTool? = tools.firstOrNull { it.id == id }
}
