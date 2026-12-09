package com.frantsiles.aiimagelab.core.ai.di

import com.frantsiles.aiimagelab.core.ai.ImageEmbedder
import com.frantsiles.aiimagelab.core.ai.ImageGenerator
import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.MaskRefiner
import com.frantsiles.aiimagelab.core.ai.benchmark.BenchmarkRunner
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds

@Module
@InstallIn(SingletonComponent::class)
abstract class AiModule {

    /** Declara el conjunto para que exista aunque ningún módulo registre herramientas todavía. */
    @Multibinds
    abstract fun imageTools(): Set<ImageTool>

    @Multibinds
    abstract fun maskRefiners(): Set<MaskRefiner>

    @Multibinds
    abstract fun imageEmbedders(): Set<ImageEmbedder>

    @Multibinds
    abstract fun imageGenerators(): Set<ImageGenerator>

    companion object {
        @Provides
        fun provideBenchmarkRunner(): BenchmarkRunner = BenchmarkRunner()
    }
}
