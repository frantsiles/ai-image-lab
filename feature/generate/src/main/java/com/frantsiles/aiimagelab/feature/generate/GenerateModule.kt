package com.frantsiles.aiimagelab.feature.generate

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal object GenerateModule {
    @Provides
    fun provideGenerateConfig(): GenerateConfig = GenerateConfig()
}
