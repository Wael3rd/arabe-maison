package io.github.wael3rd.arabemaison.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.SystemClock

@Module
@InstallIn(SingletonComponent::class)
abstract class ClockModule {
    @Binds abstract fun clock(c: SystemClock): AppClock
}
