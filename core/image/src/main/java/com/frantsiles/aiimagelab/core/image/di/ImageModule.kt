package com.frantsiles.aiimagelab.core.image.di

import com.frantsiles.aiimagelab.core.image.ImageConfig
import com.frantsiles.aiimagelab.core.image.ImageRepository
import com.frantsiles.aiimagelab.core.image.DefaultDispatcher
import com.frantsiles.aiimagelab.core.image.FileRecentImagesRepository
import com.frantsiles.aiimagelab.core.image.IoDispatcher
import com.frantsiles.aiimagelab.core.image.MediaStoreImageRepository
import com.frantsiles.aiimagelab.core.image.RecentImagesRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ImageModule {

    @Binds
    @Singleton
    abstract fun bindImageRepository(impl: MediaStoreImageRepository): ImageRepository

    @Binds
    @Singleton
    abstract fun bindRecentImagesRepository(impl: FileRecentImagesRepository): RecentImagesRepository

    companion object {
        @Provides
        @Singleton
        fun provideImageConfig(): ImageConfig = ImageConfig()

        @Provides
        @IoDispatcher
        fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

        @Provides
        @DefaultDispatcher
        fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default
    }
}
