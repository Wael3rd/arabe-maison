package io.github.wael3rd.arabemaison.domain.rewards

import io.github.wael3rd.arabemaison.content.Content
import io.github.wael3rd.arabemaison.domain.Dates
import io.github.wael3rd.arabemaison.domain.engine.NodeType
import io.github.wael3rd.arabemaison.domain.engine.PathEngine
import io.github.wael3rd.arabemaison.domain.engine.SessionDay
import io.github.wael3rd.arabemaison.domain.model.Profile
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Random
import io.github.wael3rd.arabemaison.domain.alphabet.Alphabet

/** Une quête du jour : texte court, progression x/y, faite ou non. */
data class Quest(
    val id: String,
    val emoji: String,
    val title: String,
    val progress: Int,
    val target: Int,
) {
    val done: Boolean get() = progress >= target
    /** Avancement affiché, jamais au-dessus de la cible. */
    val shown: Int get() = progress.coerceAtMost(target)
}

/**
 * Quêtes du jour. Tout se calcule depuis le profil (XP du jour, dates des étapes et des mots) :
 * aucun champ ajouté. Les quêtes se renouvellent chaque jour et ne punissent jamais.
 *
 * Non calculable sans nouveau champ, donc absent du catalogue : « réussir des mots faibles »
 * (la force passée n'est pas gardée) et « leçon sans faute » (les fautes d'une leçon ne sont pas gardées).
 */
object Quests {
    const val PER_DAY = 3

    private enum class Kind(val family: String) {
        GOAL("xp"), XP50("xp"),
        PLAYED("play"),
        STEP1("step"), STEP2("step"), LEARN("step"), DIALOGUE("step"),
        WORDS8("words"), WORDS15("words"), STRONG5("words"),
        SEANCE("seance"),
    }

    /** Les quêtes du jour (3), les mêmes toute la journée pour un même jour et un même type de séance. */
    fun forDay(p: Profile, content: Content, today: LocalDate, zone: ZoneId, dailyGoal: Int): List<Quest> {
        val ctx = Ctx(p, content, today, zone, dailyGoal)
        val session = sessionDay(today)
        val pool = Kind.values().filter { it != Kind.SEANCE }.toMutableList()
        val rnd = Random(today.toEpochDay() * 31 + (session?.ordinal ?: -1))
        pool.shuffle(rnd)
        val picked = mutableListOf<Kind>()
        if (session != null) picked += Kind.SEANCE
        val families = picked.map { it.family }.toMutableSet()
        for (k in pool) {
            if (picked.size >= PER_DAY) break
            if (families.add(k.family)) picked += k
        }
        return picked.map { build(it, ctx, session) }
    }

    /** Tout le catalogue pour un jour donné (utile aux tests). */
    internal fun catalog(p: Profile, content: Content, today: LocalDate, zone: ZoneId, dailyGoal: Int): List<Quest> {
        val ctx = Ctx(p, content, today, zone, dailyGoal)
        return Kind.values().map { build(it, ctx, sessionDay(today) ?: SessionDay.MARDI) }
    }

    fun sessionDay(d: LocalDate): SessionDay? = when (d.dayOfWeek) {
        DayOfWeek.TUESDAY -> SessionDay.MARDI
        DayOfWeek.THURSDAY -> SessionDay.JEUDI
        DayOfWeek.SATURDAY -> SessionDay.SAMEDI
        else -> null
    }

    private class Ctx(val p: Profile, val content: Content, val today: LocalDate, val zone: ZoneId, val goal: Int) {
        val key = Dates.key(today)
        fun isToday(ms: Long): Boolean = ms > 0 && Instant.ofEpochMilli(ms).atZone(zone).toLocalDate() == today
        val xp = p.days[key] ?: 0
        // L'alphabet (ab:…) a sa propre progression : il ne compte pas dans les quêtes d'étapes et de mots.
        val doneToday = p.done.filter { !Alphabet.isAbc(it.key) && isToday(it.value.at) }.keys
        val nodes by lazy { PathEngine.allNodes(content).associateBy { it.id } }
        val wordsToday = p.words.filter { !Alphabet.isAbc(it.key) && isToday(it.value.t) }
    }

    private fun build(k: Kind, c: Ctx, session: SessionDay?): Quest = when (k) {
        Kind.GOAL -> Quest("goal", "🎯", "Gagne ton objectif du jour", c.xp, c.goal.coerceAtLeast(1))
        Kind.XP50 -> Quest("xp50", "⚡", "Gagne 50 XP", c.xp, 50)
        Kind.PLAYED -> Quest("played", "🔥", "Joue un peu aujourd'hui", if (c.xp > 0) 1 else 0, 1)
        Kind.STEP1 -> Quest("step1", "⭐", "Réussis une étape", c.doneToday.size, 1)
        Kind.STEP2 -> Quest("step2", "⭐", "Réussis 2 étapes", c.doneToday.size, 2)
        Kind.LEARN -> Quest("learn", "📖", "Apprends de nouveaux mots", c.doneToday.count { c.nodes[it]?.type == NodeType.LEARN }, 1)
        Kind.DIALOGUE -> Quest("dialogue", "💬", "Fais un dialogue", c.doneToday.count { c.nodes[it]?.type == NodeType.DIALOGUE }, 1)
        Kind.WORDS8 -> Quest("words8", "🔁", "Révise 8 mots", c.wordsToday.size, 8)
        Kind.WORDS15 -> Quest("words15", "🔁", "Révise 15 mots", c.wordsToday.size, 15)
        Kind.STRONG5 -> Quest("strong5", "🧠", "Retrouve 5 mots que tu connais bien", c.wordsToday.values.count { it.s >= 3 }, 5)
        Kind.SEANCE -> Quest(
            "seance", session?.icon ?: "📖", "Fais l'étape de la séance du ${session?.key ?: "jour"}",
            c.doneToday.count { c.nodes[it]?.day == session }, 1,
        )
    }
}
