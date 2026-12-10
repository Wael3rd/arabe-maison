package io.github.wael3rd.arabemaison.reminders

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.wael3rd.arabemaison.data.ProgressRepository
import io.github.wael3rd.arabemaison.domain.AppClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/** À chaque changement des réglages de rappel (une fois l'état chargé), reprogramme ou annule l'alarme. */
class RemindersStarter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: ProgressRepository,
    private val clock: AppClock,
) {
    fun start(scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)) {
        val reminders = Reminders(context, repo, clock)
        scope.launch {
            repo.state.filter { it.loaded }
                .map { it.settings.run { listOf(reminders, reminderHour, reminderMinute, seanceReminders) } }
                .distinctUntilChanged()
                .collect { reminders.reschedule(repo.state.value.settings) }
        }
    }
}
