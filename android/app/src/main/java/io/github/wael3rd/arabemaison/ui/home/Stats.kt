package io.github.wael3rd.arabemaison.ui.home

import io.github.wael3rd.arabemaison.domain.Dates
import io.github.wael3rd.arabemaison.domain.alphabet.Alphabet
import io.github.wael3rd.arabemaison.domain.model.Profile
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** Calculs de l'écran Profil et de la Ligue (purs, testables). */
object Stats {
    /** Mots bien connus : force ≥ 3 (les lettres de l'alphabet, ab:…, sont comptées à part). */
    fun knownWords(p: Profile): Int = p.words.count { (id, w) -> !Alphabet.isAbc(id) && w.s >= 3 }

    /** Étapes réussies du parcours (les étapes de l'alphabet, ab:…, sont comptées à part). */
    fun lessonsDone(p: Profile): Int = p.done.keys.count { !Alphabet.isAbc(it) }

    /** Jours restants dans la semaine de la ligue (lundi : 7 ... dimanche : 1). */
    fun leagueDaysLeft(today: LocalDate): Int = 8 - today.dayOfWeek.value

    /** Les jours du mois, en semaines commençant le lundi ; null = case vide avant le 1er. */
    fun monthCells(m: YearMonth): List<LocalDate?> {
        val first = m.atDay(1)
        val lead = first.dayOfWeek.value - DayOfWeek.MONDAY.value
        return List(lead) { null } + (1..m.lengthOfMonth()).map { m.atDay(it) }
    }

    enum class DayMark { PLAYED, FROZEN, NONE }

    fun mark(p: Profile, d: LocalDate): DayMark {
        val k = Dates.key(d)
        return when {
            (p.days[k] ?: 0) > 0 -> DayMark.PLAYED
            p.frozen[k] == true -> DayMark.FROZEN
            else -> DayMark.NONE
        }
    }

    /** Plus longue série de jours consécutifs (un jour de gel ne casse pas la série, il ne compte pas). */
    fun bestStreak(p: Profile): Int {
        val played = p.days.filter { it.value > 0 }.keys.mapNotNull(Dates::parse).sorted()
        if (played.isEmpty()) return 0
        val frozen = p.frozen.filter { it.value }.keys.mapNotNull(Dates::parse).toSet()
        var best = 1
        var run = 1
        for (i in 1 until played.size) {
            var gap = played[i - 1].plusDays(1)
            var bridged = true
            while (gap.isBefore(played[i])) { if (gap !in frozen) { bridged = false; break }; gap = gap.plusDays(1) }
            run = if (bridged) run + 1 else 1
            if (run > best) best = run
        }
        return best
    }

    /** Jalons de série (doux : on célèbre ce qui est atteint, on ne gronde jamais). */
    val MILESTONES = listOf(7 to "🌱", 30 to "🌳", 100 to "🏔️")
}
