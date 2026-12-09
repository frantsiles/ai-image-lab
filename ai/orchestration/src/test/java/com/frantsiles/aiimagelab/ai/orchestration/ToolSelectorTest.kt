package com.frantsiles.aiimagelab.ai.orchestration

import android.graphics.Bitmap
import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.ToolParams
import com.frantsiles.aiimagelab.core.ai.ToolResult
import com.frantsiles.aiimagelab.core.ai.ToolTask
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolSelectorTest {

    /** Doble de prueba: solo importan sus metadatos, nunca se ejecuta. */
    private class FakeTool(
        override val modelName: String,
        override val backend: InferenceBackend,
        override val task: ToolTask = ToolTask.INPAINTING,
    ) : ImageTool {
        override val id = "$modelName.$backend"
        override val displayName = modelName
        override val description = ""
        override val runtime = "fake"
        override suspend fun prepare(): ToolResult<Unit> = ToolResult.Success(Unit)
        override suspend fun process(input: Bitmap, mask: Bitmap?, params: ToolParams): ToolResult<Bitmap> =
            error("no se ejecuta")
        override suspend fun release() = Unit
    }

    private val tools = listOf(
        FakeTool("MI-GAN", InferenceBackend.GPU),
        FakeTool("LaMa", InferenceBackend.CPU),
        FakeTool("LaMa", InferenceBackend.GPU),
        FakeTool("LaMa", InferenceBackend.GPU, ToolTask.SUPER_RESOLUTION),
    )

    @Test
    fun `filtra por tarea y modelo y ordena por preferencia de backend`() {
        val selected = ToolSelector.select(tools, ToolTask.INPAINTING, "LaMa", listOf(InferenceBackend.GPU, InferenceBackend.CPU))
        assertEquals(listOf("LaMa.GPU", "LaMa.CPU"), selected.map { it.id })
    }

    @Test
    fun `un backend forzado descarta los demas`() {
        val selected = ToolSelector.select(tools, ToolTask.INPAINTING, "LaMa", listOf(InferenceBackend.CPU))
        assertEquals(listOf("LaMa.CPU"), selected.map { it.id })
    }

    @Test
    fun `un modelo inexistente no devuelve nada`() {
        assertEquals(emptyList<ImageTool>(), ToolSelector.select(tools, ToolTask.INPAINTING, "SD", InferenceBackend.entries))
    }
}
