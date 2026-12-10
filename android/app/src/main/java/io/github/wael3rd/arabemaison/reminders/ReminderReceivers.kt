package io.github.wael3rd.arabemaison.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private fun BroadcastReceiver.async(context: Context, block: suspend (Reminders) -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Reminders.receiverDispatcher).launch {
        try { block(Reminders.from(context)) } catch (_: Exception) { } finally { pending?.finish() }
    }
}

/** L'alarme du jour a sonné. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Reminders.ACTION_FIRE) async(context) { it.onAlarm() }
    }
}

/** Démarrage du téléphone, changement d'heure ou de fuseau, mise à jour de l'appli : on reprogramme. */
class ReminderRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED ->
                async(context) { it.rescheduleFromRepo() }
        }
    }
}
