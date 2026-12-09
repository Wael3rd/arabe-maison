package io.github.wael3rd.arabemaison.di.stub

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.wael3rd.arabemaison.data.InMemoryProgressRepository
import io.github.wael3rd.arabemaison.data.ProgressRepository
import io.github.wael3rd.arabemaison.data.DiagnosticsLog
import io.github.wael3rd.arabemaison.data.LogEntry
import io.github.wael3rd.arabemaison.domain.AppClock
import javax.inject.Singleton

/** PROVISOIRE : remplacé par le dépôt Room (worker données supprime ce fichier). */
@Module
@InstallIn(SingletonComponent::class)
object StubDataModule {
    @Provides @Singleton
    fun repo(clock: AppClock): ProgressRepository = InMemoryProgressRepository(clock, "dstub")

    @Provides @Singleton
    fun log(): DiagnosticsLog = object : DiagnosticsLog {
        private val list = kotlinx.coroutines.flow.MutableStateFlow<List<LogEntry>>(emptyList())
        override fun add(level: String, message: String) { list.value = (listOf(LogEntry(System.currentTimeMillis(), level, message)) + list.value).take(200) }
        override fun recent() = list
        override suspend fun exportText() = list.value.joinToString("\n") { "${it.at} ${it.level} ${it.message}" }
    }
}
