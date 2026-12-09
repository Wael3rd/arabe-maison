package io.github.wael3rd.arabemaison.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.wael3rd.arabemaison.data.AppDatabase
import io.github.wael3rd.arabemaison.data.PingDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "arabe-maison.db").build()

    @Provides
    fun providePingDao(db: AppDatabase): PingDao = db.pingDao()
}
