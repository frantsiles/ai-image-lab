package com.frantsiles.aiimagelab.feature.lab

import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.benchmark.BenchmarkConfig
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal abstract class LabModule {

    @Binds
    @IntoSet
    abstract fun bindBaselineTool(tool: BaselineColorTool): ImageTool

    companion object {
        @Provides
        fun provideBenchmarkConfig(): BenchmarkConfig = BenchmarkConfig()
    }
}
