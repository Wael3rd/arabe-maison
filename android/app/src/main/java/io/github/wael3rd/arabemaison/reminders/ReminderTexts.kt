package io.github.wael3rd.arabemaison.reminders

import java.time.DayOfWeek
import java.time.LocalDate

/** Textes des rappels : positifs, courts, sans urgence ni culpabilité. */
object ReminderTexts {
    const val TITLE = "Arabe à la maison"

    private val general = listOf(
        "Le fennec a une nouvelle leçon pour toi 🦊",
        "Un petit moment d'arabe, quand tu veux.",
        "Quelques mots t'attendent, à ton rythme.",
        "Le fennec t'a gardé une place pour aujourd'hui.",
        "Envie d'une petite leçon ? Le fennec est là.",
        "Une minute d'arabe pour sourire un peu.",
    )

    /** Texte de la séance du jour, ou null si [day] n'est pas un jour de séance. */
    fun seance(day: DayOfWeek): String? = when (day) {
        DayOfWeek.TUESDAY -> "Mardi : nouveaux mots avec papa"
        DayOfWeek.THURSDAY -> "Jeudi : le cahier avec papa"
        DayOfWeek.SATURDAY -> "Samedi : on parle tunisien avec papa"
        else -> null
    }

    fun forDay(date: LocalDate, announceSeances: Boolean): String =
        (if (announceSeances) seance(date.dayOfWeek) else null)
            ?: general[Math.floorMod(date.toEpochDay(), general.size.toLong()).toInt()]

    val all: List<String> get() = general
}
