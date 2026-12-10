package io.github.wael3rd.arabemaison.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.wael3rd.arabemaison.domain.model.BackupInfo
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    // ---- profils ----
    @Query("SELECT * FROM profiles ORDER BY position, id")
    suspend fun allProfiles(): List<ProfileRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfiles(rows: List<ProfileRow>)

    @Query("DELETE FROM profiles WHERE id IN (:ids)")
    suspend fun deleteProfiles(ids: List<String>)

    // ---- clé-valeur ----
    @Query("SELECT * FROM kv")
    suspend fun allKv(): List<KvRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKv(rows: List<KvRow>)

    @Query("DELETE FROM kv WHERE `key` IN (:keys)")
    suspend fun deleteKv(keys: List<String>)

    // ---- copies ----
    @Insert
    suspend fun insertBackup(row: BackupRow): Long

    @Query("DELETE FROM backups WHERE id NOT IN (SELECT id FROM backups ORDER BY id DESC LIMIT :keep)")
    suspend fun trimBackups(keep: Int)

    @Query("SELECT id, `at`, reason, profileCount, summary FROM backups ORDER BY `at` DESC, id DESC")
    fun observeBackups(): Flow<List<BackupInfo>>

    @Query("SELECT json FROM backups WHERE id = :id")
    suspend fun backupJson(id: Long): String?

    @Query("SELECT COUNT(*) FROM backups")
    suspend fun backupCount(): Int

    // ---- quarantaine ----
    @Insert
    suspend fun insertQuarantine(row: QuarantineRow)

    @Query("SELECT COUNT(*) FROM quarantine WHERE source = :source AND raw = :raw")
    suspend fun quarantineCount(source: String, raw: String): Int

    @Query("SELECT * FROM quarantine ORDER BY id")
    suspend fun allQuarantine(): List<QuarantineRow>

    // ---- journal ----
    @Insert
    suspend fun insertLog(row: LogRow)

    @Query("DELETE FROM journal WHERE id NOT IN (SELECT id FROM journal ORDER BY id DESC LIMIT :keep)")
    suspend fun trimLog(keep: Int)

    @Query("SELECT * FROM journal ORDER BY id DESC")
    fun observeLog(): Flow<List<LogRow>>

    @Query("SELECT * FROM journal ORDER BY id")
    suspend fun allLog(): List<LogRow>
}
