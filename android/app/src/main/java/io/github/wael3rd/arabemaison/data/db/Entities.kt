package io.github.wael3rd.arabemaison.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Un profil : [json] = ProfileCodec.encodeLocalString (format de la PWA, champs inconnus compris). */
@Entity(tableName = "profiles")
data class ProfileRow(
    @PrimaryKey val id: String,
    val json: String,
    /** Rang d'affichage. */
    val position: Int,
    /** Modifié ici et pas encore confirmé dans le compte. */
    val dirty: Boolean,
)

/** Clé-valeur : deviceId, currentId, pinHash, pinAt, gone, settings, syncedOnce, accountUid, goneDirty, lastDailyBackup, lastExportAt. */
@Entity(tableName = "kv")
data class KvRow(@PrimaryKey val key: String, val value: String)

/**
 * Copie de sauvegarde : [json] = ProfileCodec.encodeExport (avec le compte des profils au moment de la copie).
 * [keep] (version 2 de la base) : la copie contient des progrès pas encore envoyés au compte (déconnexion forcée,
 * profils mis de côté). La rotation ne la supprime jamais ; elle redevient ordinaire une fois restaurée, et seul
 * le parent peut la supprimer.
 */
@Entity(tableName = "backups")
data class BackupRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val reason: String,
    val json: String,
    val profileCount: Int,
    val summary: String,
    @ColumnInfo(defaultValue = "0") val keep: Boolean = false,
)

/** Donnée illisible mise de côté, jamais supprimée automatiquement. */
@Entity(tableName = "quarantine")
data class QuarantineRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val source: String,
    val raw: String,
    val error: String,
)

/** Journal de diagnostic (plafond 300 lignes). */
@Entity(tableName = "journal")
data class LogRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val level: String,
    val message: String,
)
