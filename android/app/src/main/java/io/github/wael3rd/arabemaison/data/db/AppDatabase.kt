package io.github.wael3rd.arabemaison.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Base locale. Toute évolution passe par une Migration écrite et non destructive (jamais de
 * fallbackToDestructiveMigration) :
 * - version 2 : colonne `backups.keep` (copie protégée de la rotation), ajoutée à 0 pour les copies existantes.
 */
@Database(
    entities = [ProfileRow::class, KvRow::class, BackupRow::class, QuarantineRow::class, LogRow::class],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        /** 1 -> 2 : ajoute une colonne, ne touche à aucune ligne. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `backups` ADD COLUMN `keep` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Toutes les migrations, à donner à chaque ouverture de la base. */
        val MIGRATIONS = arrayOf(MIGRATION_1_2)
    }
}
