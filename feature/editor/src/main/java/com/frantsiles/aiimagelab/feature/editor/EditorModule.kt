package com.frantsiles.aiimagelab.feature.editor

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal object EditorModule {
    @Provides
    fun provideEditorConfig(): EditorConfig = EditorConfig()
}
