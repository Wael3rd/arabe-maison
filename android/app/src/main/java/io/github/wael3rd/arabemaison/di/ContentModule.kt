package io.github.wael3rd.arabemaison.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.wael3rd.arabemaison.content.ContentRepository
import io.github.wael3rd.arabemaison.content.ContentRepositoryImpl
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ContentModule {
    @Binds @Singleton
    abstract fun content(impl: ContentRepositoryImpl): ContentRepository
}
