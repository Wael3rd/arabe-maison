package io.github.wael3rd.arabemaison.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

/** Base locale. Version 1 : toute évolution future passe par une Migration écrite (jamais de fallbackToDestructiveMigration). */
@Database(
    entities = [ProfileRow::class, KvRow::class, BackupRow::class, QuarantineRow::class, LogRow::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao
}
