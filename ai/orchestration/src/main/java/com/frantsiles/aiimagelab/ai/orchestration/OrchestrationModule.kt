package com.frantsiles.aiimagelab.ai.orchestration

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class OrchestrationModule {

    @Binds
    abstract fun bindChoiceLog(impl: FileChoiceLog): ChoiceLog

    companion object {
        @Provides
        fun provideRemovalConfig(): RemovalConfig = RemovalConfig()
    }
}
