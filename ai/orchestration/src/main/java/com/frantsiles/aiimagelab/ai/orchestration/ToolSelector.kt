package com.frantsiles.aiimagelab.ai.orchestration

import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.ToolTask

/** Elige qué herramientas probar para un candidato. Kotlin puro para poder probarlo. */
object ToolSelector {

    /**
     * Herramientas de [task] y [model], ordenadas según [backends]. Las de backends que no están en la
     * lista se descartan: así "forzar GPU" no termina corriendo en CPU sin avisar.
     */
    fun select(
        tools: List<ImageTool>,
        task: ToolTask,
        model: String,
        backends: List<InferenceBackend>,
    ): List<ImageTool> = tools
        .filter { it.task == task && it.modelName == model && it.backend in backends }
        .sortedBy { backends.indexOf(it.backend) }
}
