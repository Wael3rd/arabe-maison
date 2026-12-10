package io.github.wael3rd.arabemaison.data

import io.github.wael3rd.arabemaison.data.db.AppDao
import io.github.wael3rd.arabemaison.data.db.LogRow
import io.github.wael3rd.arabemaison.domain.AppClock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Instant

/** Journal local dans Room, plafonné à [MAX_LINES] lignes. [add] ne bloque jamais et n'échoue jamais. */
@OptIn(ExperimentalCoroutinesApi::class)
class RoomDiagnosticsLog(
    private val dao: AppDao,
    private val clock: AppClock,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DiagnosticsLog {
    // Un seul fil : les lignes arrivent dans l'ordre.
    private val scope = CoroutineScope(SupervisorJob() + dispatcher.limitedParallelism(1))
    @Volatile private var last: Job? = null

    override fun add(level: String, message: String) {
        val row = LogRow(at = clock.now(), level = level, message = message.take(2000))
        last = scope.launch {
            runCatching {
                dao.insertLog(row)
                dao.trimLog(MAX_LINES)
            }
        }
    }

    override fun recent(): Flow<List<LogEntry>> = dao.observeLog().map { l -> l.map { LogEntry(it.at, it.level, it.message) } }

    override suspend fun exportText(): String {
        last?.join()
        return dao.allLog().joinToString("\n") { "${Instant.ofEpochMilli(it.at)} [${it.level}] ${it.message}" }
    }

    /** Attend que les lignes en cours d'écriture soient sur le disque (tests, export). */
    suspend fun drain() { last?.join() }

    companion object { const val MAX_LINES = 300 }
}
