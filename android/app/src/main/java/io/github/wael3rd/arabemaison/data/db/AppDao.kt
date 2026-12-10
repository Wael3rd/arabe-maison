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

    /** Rotation : garde les [keep] copies ordinaires les plus récentes ; une copie protégée (keep = 1) n'est jamais supprimée ici. */
    @Query("DELETE FROM backups WHERE keep = 0 AND id NOT IN (SELECT id FROM backups WHERE keep = 0 ORDER BY id DESC LIMIT :keep)")
    suspend fun trimBackups(keep: Int)

    @Query("SELECT id, `at`, reason, profileCount, summary FROM backups ORDER BY `at` DESC, id DESC")
    fun observeBackups(): Flow<List<BackupInfo>>

    @Query("SELECT id FROM backups WHERE keep = 1")
    fun observeKeptBackups(): Flow<List<Long>>

    @Query("SELECT json FROM backups WHERE id = :id")
    suspend fun backupJson(id: Long): String?

    @Query("SELECT COUNT(*) FROM backups")
    suspend fun backupCount(): Int

    /** La copie a été restaurée : elle redevient ordinaire (la rotation pourra la retirer). */
    @Query("UPDATE backups SET keep = 0 WHERE id = :id")
    suspend fun releaseBackup(id: Long)

    /** Suppression demandée explicitement par le parent. */
    @Query("DELETE FROM backups WHERE id = :id")
    suspend fun deleteBackup(id: Long)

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
