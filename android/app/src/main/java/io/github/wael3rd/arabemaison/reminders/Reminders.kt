package io.github.wael3rd.arabemaison.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.wael3rd.arabemaison.MainActivity
import io.github.wael3rd.arabemaison.R
import io.github.wael3rd.arabemaison.data.ProgressRepository
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.Dates
import io.github.wael3rd.arabemaison.domain.model.AppState
import io.github.wael3rd.arabemaison.domain.model.Settings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Rappels doux : une notification locale par jour à l'heure choisie par le parent, seulement si aucun profil
 * de l'appareil n'a encore gagné d'XP aujourd'hui. Alarme inexacte (setAndAllowWhileIdle), jamais exacte.
 */
class Reminders(
    private val context: Context,
    private val repo: ProgressRepository,
    private val clock: AppClock,
) {
    private val app = context.applicationContext
    private val alarms get() = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** Reprogramme (ou annule) l'alarme selon les réglages. */
    fun reschedule(s: Settings) {
        if (s.reminders) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTrigger(clock.now(), clock.zone(), s.reminderHour, s.reminderMinute), alarmIntent())
        } else {
            alarms.cancel(alarmIntent())
        }
    }

    /** Démarrage du téléphone, changement d'heure, mise à jour : relit les réglages et reprogramme. */
    suspend fun rescheduleFromRepo() {
        repo.load()
        reschedule(repo.state.value.settings)
    }

    /** L'alarme a sonné : notifie si personne n'a encore gagné d'XP aujourd'hui, puis programme le lendemain. */
    suspend fun onAlarm() {
        repo.load()
        val st = repo.state.value
        if (st.settings.reminders && !hasXpToday(st)) notify(textFor(st.settings))
        reschedule(st.settings)
    }

    fun hasXpToday(st: AppState): Boolean {
        val key = Dates.key(clock.today())
        return st.profiles.any { (it.days[key] ?: 0) > 0 }
    }

    fun textFor(s: Settings): String = ReminderTexts.forDay(clock.today(), s.seanceReminders)

    fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Bouton « Tester la notification » : affiche tout de suite le texte du jour. Faux si la permission manque. */
    fun sendTest(s: Settings): Boolean = notify(textFor(s))

    private fun notify(text: String): Boolean {
        if (!canNotify()) return false
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            // Importance basse : pas de son ni de vibration, rien d'alarmant.
            val ch = NotificationChannel(CHANNEL, app.getString(R.string.reminder_channel_name), NotificationManager.IMPORTANCE_LOW)
            ch.description = app.getString(R.string.reminder_channel_description)
            nm.createNotificationChannel(ch)
        }
        val open = PendingIntent.getActivity(
            app, 0, Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(ReminderTexts.TITLE)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setSilent(true)
            .build()
        nm.notify(NOTIFICATION_ID, n)
        return true
    }

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        app, 1, Intent(app, ReminderReceiver::class.java).setAction(ACTION_FIRE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val CHANNEL = "rappels-doux"
        const val NOTIFICATION_ID = 4201
        const val ACTION_FIRE = "io.github.wael3rd.arabemaison.REMINDER_FIRE"

        /** Prochain passage : aujourd'hui à l'heure choisie si elle n'est pas passée, sinon demain. */
        fun nextTrigger(now: Long, zone: ZoneId, hour: Int, minute: Int): Long {
            val nowLocal = java.time.Instant.ofEpochMilli(now).atZone(zone)
            val h = hour.coerceIn(0, 23)
            val m = minute.coerceIn(0, 59)
            var day: LocalDate = nowLocal.toLocalDate()
            var at = LocalDateTime.of(day, java.time.LocalTime.of(h, m)).atZone(zone)
            if (!at.toInstant().isAfter(nowLocal.toInstant())) {
                day = day.plusDays(1)
                at = LocalDateTime.of(day, java.time.LocalTime.of(h, m)).atZone(zone)
            }
            return at.toInstant().toEpochMilli()
        }

        /** Remplacé par les tests ; sinon Hilt fournit le dépôt (voir di/RemindersModule.kt). */
        /** Remplacé par les tests (Unconfined) pour attendre la fin du travail du récepteur. */
        @Volatile var receiverDispatcher: kotlinx.coroutines.CoroutineDispatcher = kotlinx.coroutines.Dispatchers.Default

        @Volatile var factoryOverride: ((Context) -> Reminders)? = null

        fun from(context: Context): Reminders = factoryOverride?.invoke(context) ?: run {
            val e = dagger.hilt.android.EntryPointAccessors.fromApplication(context.applicationContext, io.github.wael3rd.arabemaison.di.RemindersEntryPoint::class.java)
            Reminders(context, e.repo(), e.clock())
        }
    }
}
