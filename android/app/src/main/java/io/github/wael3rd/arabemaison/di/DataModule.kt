package io.github.wael3rd.arabemaison.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.wael3rd.arabemaison.data.DiagnosticsLog
import io.github.wael3rd.arabemaison.data.FileInstallMarker
import io.github.wael3rd.arabemaison.data.ProgressRepository
import io.github.wael3rd.arabemaison.data.RoomDiagnosticsLog
import io.github.wael3rd.arabemaison.data.RoomProgressRepository
import io.github.wael3rd.arabemaison.data.db.AppDatabase
import io.github.wael3rd.arabemaison.domain.AppClock
import java.io.File
import javax.inject.Singleton

/**
 * Stockage local : base `arabe-maison.db`, jamais de migration destructive (migrations écrites : AppDatabase.MIGRATIONS).
 * Marqueur d'installation dans noBackupFilesDir : ni sauvegardé ni transféré vers un autre téléphone.
 */
@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "arabe-maison.db").addMigrations(*AppDatabase.MIGRATIONS).build()

    @Provides @Singleton
    fun diagnosticsLog(db: AppDatabase, clock: AppClock): DiagnosticsLog = RoomDiagnosticsLog(db.dao(), clock)

    @Provides @Singleton
    fun progressRepository(@ApplicationContext context: Context, db: AppDatabase, clock: AppClock, log: DiagnosticsLog): ProgressRepository =
        RoomProgressRepository(db, clock, log, marker = FileInstallMarker(File(context.noBackupFilesDir, "installation")))
}
