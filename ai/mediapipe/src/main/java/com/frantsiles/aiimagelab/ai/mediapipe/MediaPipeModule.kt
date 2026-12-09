package com.frantsiles.aiimagelab.ai.mediapipe

import android.content.Context
import com.frantsiles.aiimagelab.core.ai.ImageTool
import com.frantsiles.aiimagelab.core.ai.ImageEmbedder
import com.frantsiles.aiimagelab.core.ai.InferenceBackend
import com.frantsiles.aiimagelab.core.ai.MaskRefiner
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
internal object MediaPipeModule {

    /**
     * Backends que se registran. NPU queda fuera por ahora: ninguno de los equipos de prueba
     * tiene un NPU usable desde MediaPipe y un fallo nativo cerraría la app.
     */
    private val BACKENDS = listOf(InferenceBackend.GPU, InferenceBackend.CPU)

    @Provides
    @Singleton
    fun provideBackgroundRemovalConfig(): BackgroundRemovalConfig = BackgroundRemovalConfig()

    @Provides
    @Singleton
    fun provideSmartMaskConfig(): SmartMaskConfig = SmartMaskConfig()

    @Provides
    @Singleton
    @ElementsIntoSet
    fun provideMaskRefiners(
        @ApplicationContext context: Context,
        config: SmartMaskConfig,
    ): Set<MaskRefiner> = BACKENDS.mapTo(LinkedHashSet()) { backend -> MagicTouchMaskRefiner(context, config, backend) }

    /** El generador de embeddings es liviano (4 MB): CPU basta y evita competir por la GPU con el borrado. */
    @Provides
    @Singleton
    @ElementsIntoSet
    fun provideImageEmbedders(@ApplicationContext context: Context): Set<ImageEmbedder> =
        setOf(MediaPipeImageEmbedder(context, EMBEDDER_ASSET, InferenceBackend.CPU))

    private const val EMBEDDER_ASSET = "models/mobilenet_v3_small.tflite"

    @Provides
    @Singleton
    @ElementsIntoSet
    fun provideBackgroundRemovalTools(
        @ApplicationContext context: Context,
        processor: ImageProcessor,
        config: BackgroundRemovalConfig,
    ): Set<ImageTool> = BACKENDS.mapTo(LinkedHashSet()) { backend ->
        MediaPipeBackgroundRemovalTool(context, processor, config, backend)
    }
}
