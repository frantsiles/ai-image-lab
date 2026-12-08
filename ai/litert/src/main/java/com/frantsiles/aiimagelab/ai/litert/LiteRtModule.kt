package com.frantsiles.aiimagelab.ai.litert

import android.content.Context
import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.ElementsIntoSet
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object LiteRtModule {

    /** Backends que se registran. NPU queda fuera: ver ADR 0002 y 0003. */
    private val BACKENDS = listOf(InferenceBackend.GPU, InferenceBackend.CPU)

    @Provides
    @Singleton
    fun provideSuperResolutionConfig(): SuperResolutionConfig = SuperResolutionConfig()

    @Provides
    @Singleton
    @ElementsIntoSet
    fun provideSuperResolutionTools(
        @ApplicationContext context: Context,
        config: SuperResolutionConfig,
    ): Set<ImageTool> = BACKENDS.mapTo(LinkedHashSet()) { backend ->
        LiteRtSuperResolutionTool(context, config, backend)
    }
}
