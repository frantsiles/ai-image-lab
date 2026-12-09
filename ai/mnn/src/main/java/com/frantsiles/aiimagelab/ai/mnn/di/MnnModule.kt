package com.frantsiles.aiimagelab.ai.mnn.di

import android.content.Context
import com.frantsiles.aiimagelab.ai.mnn.SdxsConfig
import com.frantsiles.aiimagelab.ai.mnn.SdxsGenerator
import com.frantsiles.aiimagelab.core.ai.ImageGenerator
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
internal object MnnModule {

    @Provides
    @Singleton
    fun provideSdxsConfig(): SdxsConfig = SdxsConfig()

    /** El mismo modelo en CPU y en GPU (OpenCL), para compararlos. */
    @Provides
    @Singleton
    @ElementsIntoSet
    fun provideGenerators(@ApplicationContext context: Context, config: SdxsConfig): Set<ImageGenerator> =
        setOf(
            SdxsGenerator(context, config, InferenceBackend.CPU),
            SdxsGenerator(context, config, InferenceBackend.GPU),
        )
}
