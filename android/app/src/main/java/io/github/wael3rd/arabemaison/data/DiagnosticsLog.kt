package io.github.wael3rd.arabemaison.data

import kotlinx.coroutines.flow.Flow

/** Journal d'erreurs local avec plafond, visible et exportable depuis l'espace parent. CONTRAT : interface figée. */
interface DiagnosticsLog {
    fun add(level: String, message: String)
    fun recent(): Flow<List<LogEntry>>
    suspend fun exportText(): String
}

data class LogEntry(val at: Long, val level: String, val message: String)
