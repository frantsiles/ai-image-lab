package com.frantsiles.aiimagelab.feature.generate

import com.frantsiles.aiimagelab.core.ai.GeneratedImage
import com.frantsiles.aiimagelab.core.ai.GenerationRequest
import com.frantsiles.aiimagelab.core.ai.GenerationStage
import com.frantsiles.aiimagelab.core.ai.ImageGenerator
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.InferenceBackend.CPU
import com.frantsiles.aiimagelab.core.ai.InferenceBackend.GPU
import com.frantsiles.aiimagelab.core.ai.InferenceBackend.NPU
import com.frantsiles.aiimagelab.core.ai.ToolResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class GeneratorCatalogTest {

    private val config = GenerateConfig(variantPreference = listOf("int8", "fp16"), backendPreference = listOf(CPU, GPU))

    @Test
    fun `ordena por variante y luego por backend`() {
        val catalog = GeneratorCatalog(
            listOf(fake("fp16", GPU), fake("int8", GPU), fake("fp16", CPU), fake("int8", CPU)),
            config,
        )
        assertEquals(
            listOf("int8" to CPU, "int8" to GPU, "fp16" to CPU, "fp16" to GPU),
            catalog.all.map { it.variant to it.backend },
        )
        assertEquals(listOf("int8", "fp16"), catalog.variants)
        assertSame(catalog.find("int8", CPU), catalog.default)
    }

    @Test
    fun `lo que no está en las preferencias va al final`() {
        val catalog = GeneratorCatalog(listOf(fake("int4", CPU), fake("fp16", NPU), fake("fp16", CPU)), config)
        assertEquals(listOf("fp16" to CPU, "fp16" to NPU, "int4" to CPU), catalog.all.map { it.variant to it.backend })
    }

    @Test
    fun `al cambiar de variante conserva el backend si existe`() {
        val catalog = GeneratorCatalog(listOf(fake("int8", CPU), fake("int8", GPU), fake("fp16", CPU)), config)
        assertEquals(GPU, catalog.backendFor("int8", GPU))
        assertEquals(CPU, catalog.backendFor("fp16", GPU))
        assertEquals(listOf(CPU), catalog.backends("fp16"))
        assertNull(catalog.backendFor("int4", GPU))
        assertNull(catalog.find("fp16", GPU))
    }

    private fun fake(variant: String, backend: InferenceBackend): ImageGenerator = object : ImageGenerator {
        override val id = "fake.$variant.$backend"
        override val displayName = id
        override val modelName = "Fake"
        override val variant = variant
        override val backend = backend
        override val runtime = "test"
        override val sizes = listOf(512)
        override suspend fun prepare(): ToolResult<Unit> = ToolResult.Success(Unit)
        override suspend fun generate(
            request: GenerationRequest,
            onStage: (GenerationStage) -> Unit,
        ): ToolResult<GeneratedImage> = error("no se usa")
        override suspend fun release() = Unit
    }
}
