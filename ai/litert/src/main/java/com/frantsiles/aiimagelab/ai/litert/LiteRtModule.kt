package com.frantsiles.aiimagelab.ai.litert

import android.content.Context
import com.frantsiles.aiimagelab.ai.litert.face.FaceRestorationConfig
import com.frantsiles.aiimagelab.ai.litert.face.FaceRestorationTool
import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.image.ImageProcessor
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

    /** Backends que se registran. NPU queda fuera: ver ADR 0002 a 0005. */
    private val BACKENDS = listOf(InferenceBackend.GPU, InferenceBackend.CPU)

    @Provides
    @Singleton
    fun provideSuperResolutionConfig(): SuperResolutionConfig = SuperResolutionConfig()

    @Provides
    @Singleton
    fun provideInpaintingConfig(): InpaintingConfig = InpaintingConfig()

    @Provides
    @Singleton
    @ElementsIntoSet
    fun provideInpaintingTools(
        @ApplicationContext context: Context,
        processor: ImageProcessor,
        config: InpaintingConfig,
    ): Set<ImageTool> = BACKENDS.flatMapTo(LinkedHashSet()) { backend ->
        listOf(
            InpaintingTool(context, processor, config, MiGanModel, backend),
            InpaintingTool(context, processor, config, BigLamaModel, backend, slow = true),
        )
    }

    @Provides
    @Singleton
    fun provideFaceRestorationConfig(): FaceRestorationConfig = FaceRestorationConfig()

    @Provides
    @Singleton
    @ElementsIntoSet
    fun provideFaceRestorationTools(
        @ApplicationContext context: Context,
        config: FaceRestorationConfig,
    ): Set<ImageTool> = BACKENDS.mapTo(LinkedHashSet()) { backend ->
        FaceRestorationTool(context, config, backend)
    }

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
