package io.github.wael3rd.arabemaison.reminders

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.data.FakeClock
import io.github.wael3rd.arabemaison.data.InMemoryProgressRepository
import io.github.wael3rd.arabemaison.domain.Dates
import io.github.wael3rd.arabemaison.domain.model.Settings
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RemindersTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val alarms get() = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
    private val notifs get() = shadowOf(app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
    private val clock = FakeClock()
    private lateinit var repo: InMemoryProgressRepository
    private lateinit var reminders: Reminders

    private fun at(date: String, h: Int, m: Int = 0) =
        LocalDateTime.of(LocalDate.parse(date), java.time.LocalTime.of(h, m)).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun on(on: Boolean = true, h: Int = 18, m: Int = 0, seance: Boolean = true) = runBlocking {
        repo.updateSettings { it.copy(reminders = on, reminderHour = h, reminderMinute = m, seanceReminders = seance) }
    }

    @Before fun setUp() {
        shadowOf(app).grantPermissions("android.permission.POST_NOTIFICATIONS")
        repo = InMemoryProgressRepository(clock)
        reminders = Reminders(app, repo, clock)
        Reminders.factoryOverride = { reminders }
        Reminders.receiverDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        clock.ms = at("2025-03-03", 10, 0) // lundi
    }

    @After fun tearDown() { Reminders.factoryOverride = null; Reminders.receiverDispatcher = kotlinx.coroutines.Dispatchers.Default }

    @Test fun `defaut - rien n'est active`() {
        assertThat(Settings().reminders).isFalse()
        assertThat(alarms.nextScheduledAlarm).isNull()
    }

    @Test fun `programme aujourd'hui si l'heure n'est pas passee`() {
        on(h = 18, m = 30)
        reminders.reschedule(repo.state.value.settings)
        assertThat(alarms.nextScheduledAlarm!!.triggerAtMs).isEqualTo(at("2025-03-03", 18, 30))
    }

    @Test fun `programme demain si l'heure est passee`() {
        on(h = 9, m = 0)
        reminders.reschedule(repo.state.value.settings)
        assertThat(alarms.nextScheduledAlarm!!.triggerAtMs).isEqualTo(at("2025-03-04", 9, 0))
    }

    @Test fun `pas de notification si un profil a deja de l'XP aujourd'hui`() = runBlocking {
        on()
        val p = repo.addProfile("Lina", "🦊", "blue")
        repo.addProfile("Yanis", "🐪", "green")
        repo.updateProfile(p.id) { it.copy(days = mapOf(Dates.key(clock.today()) to 10)) }
        clock.ms = at("2025-03-03", 18, 0)
        reminders.onAlarm()
        assertThat(notifs.allNotifications).isEmpty()
        assertThat(alarms.nextScheduledAlarm!!.triggerAtMs).isEqualTo(at("2025-03-04", 18, 0)) // le lendemain quand même
    }

    @Test fun `notification douce quand personne n'a appris`() = runBlocking {
        on()
        repo.addProfile("Lina", "🦊", "blue")
        clock.ms = at("2025-03-03", 18, 0)
        reminders.onAlarm()
        val n = notifs.allNotifications.single()
        assertThat(n.extras.getString("android.title")).isEqualTo(ReminderTexts.TITLE)
        assertThat(ReminderTexts.all).contains(n.extras.getCharSequence("android.text").toString())
        assertThat(n.contentIntent).isNotNull()
    }

    @Test fun `le texte annonce la seance du jour`() {
        assertThat(ReminderTexts.forDay(LocalDate.parse("2025-03-04"), true)).isEqualTo("Mardi : nouveaux mots avec papa")
        assertThat(ReminderTexts.forDay(LocalDate.parse("2025-03-06"), true)).startsWith("Jeudi")
        assertThat(ReminderTexts.forDay(LocalDate.parse("2025-03-08"), true)).startsWith("Samedi")
        // Lundi ou séances désactivées : texte général.
        assertThat(ReminderTexts.forDay(LocalDate.parse("2025-03-03"), true)).isIn(ReminderTexts.all)
        assertThat(ReminderTexts.forDay(LocalDate.parse("2025-03-04"), false)).isIn(ReminderTexts.all)
        assertThat(DayOfWeek.TUESDAY).isEqualTo(LocalDate.parse("2025-03-04").dayOfWeek)
    }

    @Test fun `la notification du mardi annonce la seance`() = runBlocking {
        on()
        repo.addProfile("Lina", "🦊", "blue")
        clock.ms = at("2025-03-04", 18, 0)
        reminders.onAlarm()
        assertThat(notifs.allNotifications.single().extras.getCharSequence("android.text").toString()).isEqualTo("Mardi : nouveaux mots avec papa")
    }

    @Test fun `la desactivation annule l'alarme`() {
        on()
        reminders.reschedule(repo.state.value.settings)
        assertThat(alarms.nextScheduledAlarm).isNotNull()
        on(on = false)
        reminders.reschedule(repo.state.value.settings)
        assertThat(alarms.nextScheduledAlarm).isNull()
    }

    @Test fun `reprogrammation au demarrage du telephone`() {
        on(h = 20, m = 15)
        assertThat(alarms.nextScheduledAlarm).isNull() // l'alarme a disparu avec le redémarrage
        val boot = Intent(Intent.ACTION_BOOT_COMPLETED).setPackage(app.packageName)
        // Le manifeste déclare bien le récepteur de démarrage, et il reprogramme l'alarme.
        assertThat(app.packageManager.queryBroadcastReceivers(boot, 0).map { it.activityInfo.name }).contains(ReminderRescheduleReceiver::class.java.name)
        ReminderRescheduleReceiver().onReceive(app, boot)
        assertThat(alarms.nextScheduledAlarm!!.triggerAtMs).isEqualTo(at("2025-03-03", 20, 15))
    }

    @Test fun `reprogrammation directe depuis les reglages`() = runBlocking {
        on(h = 20, m = 15)
        reminders.rescheduleFromRepo()
        assertThat(alarms.nextScheduledAlarm!!.triggerAtMs).isEqualTo(at("2025-03-03", 20, 15))
    }
}
