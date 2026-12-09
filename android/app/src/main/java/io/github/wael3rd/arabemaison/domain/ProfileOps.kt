package io.github.wael3rd.arabemaison.domain

import io.github.wael3rd.arabemaison.domain.model.Counter
import io.github.wael3rd.arabemaison.domain.model.DoneMark
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.WordStat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/** Horloge injectable : les tests fixent l'heure (série, cœurs, changement de jour). */
interface AppClock {
    fun now(): Long
    fun zone(): ZoneId
    fun today(): LocalDate = Instant.ofEpochMilli(now()).atZone(zone()).toLocalDate()
}

@Singleton
class SystemClock @Inject constructor() : AppClock {
    override fun now(): Long = System.currentTimeMillis()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}

/** Clés de dates de la PWA (js/util.js todayKey, weekKey), en heure locale. */
object Dates {
    private val F = DateTimeFormatter.ISO_LOCAL_DATE
    fun key(d: LocalDate): String = d.format(F)
    fun parse(k: String): LocalDate? = runCatching { LocalDate.parse(k, F) }.getOrNull()
    /** Lundi de la semaine de [d]. */
    fun weekKey(d: LocalDate): String = key(d.with(DayOfWeek.MONDAY).let { if (it.isAfter(d)) it.minusWeeks(1) else it })
}

/**
 * Opérations sur un profil : portage de js/store.js (XP, série, cœurs, mots, étapes).
 * Fonctions pures : elles renvoient le profil modifié, le dépôt l'enregistre.
 */
object ProfileOps {
    const val MAX_HEARTS = 5
    const val REFILL_MS = 30 * 60_000L

    fun newProfile(name: String, avatar: String, color: String, now: Long, today: LocalDate): Profile = Profile(
        id = "p" + java.lang.Long.toString(now, 36),
        name = name, avatar = avatar, color = color,
        hearts = MAX_HEARTS, heartsTs = now,
        freezes = 2, freezeWeek = Dates.weekKey(today),
        created = Dates.key(today),
        mine = Counter(), imt = now,
    )

    fun addXp(p: Profile, n: Int, today: LocalDate): Profile {
        val d = Dates.key(today)
        val w = Dates.weekKey(today)
        val m = p.mine
        return p.copy(
            xp = p.xp + n,
            days = p.days + (d to (p.days[d] ?: 0) + n),
            weeks = p.weeks + (w to (p.weeks[w] ?: 0) + n),
            mine = m.copy(
                xp = m.xp + n,
                days = m.days + (d to (m.days[d] ?: 0) + n),
                weeks = m.weeks + (w to (m.weeks[w] ?: 0) + n),
            ),
        )
    }

    fun todayXp(p: Profile, today: LocalDate): Int = p.days[Dates.key(today)] ?: 0
    fun weekXp(p: Profile, weekKey: String): Int = p.weeks[weekKey] ?: 0

    fun word(p: Profile, id: String): WordStat = p.words[id] ?: WordStat()

    /** Une réponse sur un mot : force +1 si juste, -1 si faux, bornée à 0..5. */
    fun mark(p: Profile, id: String, ok: Boolean, now: Long): Profile {
        val w = word(p, id)
        return p.copy(words = p.words + (id to WordStat(s = (w.s + if (ok) 1 else -1).coerceIn(0, 5), n = w.n + 1, t = now)))
    }

    fun isDone(p: Profile, nodeId: String): Boolean = p.done.containsKey(nodeId)

    fun complete(p: Profile, nodeId: String, now: Long): Profile {
        val d = p.done[nodeId] ?: DoneMark(0, 0)
        return p.copy(done = p.done + (nodeId to DoneMark(d.n + 1, now)))
    }

    // ---------- cœurs ----------
    /** Cœurs actuels, avec la recharge (un cœur toutes les 30 min). Renvoie le profil mis à jour si un cœur est revenu. */
    fun hearts(p: Profile, now: Long): Pair<Profile, Int> {
        if (p.hearts >= MAX_HEARTS) return p to p.hearts
        val gained = ((now - p.heartsTs) / REFILL_MS).toInt()
        if (gained <= 0) return p to p.hearts
        val q = p.copy(hearts = minOf(MAX_HEARTS, p.hearts + gained), heartsTs = p.heartsTs + gained * REFILL_MS)
        return q to q.hearts
    }

    fun loseHeart(p: Profile, now: Long): Profile {
        val (q, _) = hearts(p, now)
        val ts = if (q.hearts >= MAX_HEARTS) now else q.heartsTs
        return q.copy(hearts = maxOf(0, q.hearts - 1), heartsTs = ts, hmt = now)
    }

    fun gainHeart(p: Profile, now: Long): Profile = p.copy(hearts = minOf(MAX_HEARTS, p.hearts + 1), hmt = now)

    fun refillHearts(p: Profile, now: Long): Profile = p.copy(hearts = MAX_HEARTS, hmt = now)

    fun nextHeartInMs(p: Profile, now: Long): Long = maxOf(0L, REFILL_MS - (now - p.heartsTs))

    // ---------- série ----------
    /**
     * Série de jours (js/store.js streak) : un jour compte s'il a de l'XP ; un jour manqué récent
     * consomme un gel (2 par semaine). Renvoie le profil mis à jour (gels) et la longueur de la série.
     */
    fun streak(p0: Profile, today: LocalDate): Pair<Profile, Int> {
        var p = p0
        val wk = Dates.weekKey(today)
        if (p.freezeWeek != wk) p = p.copy(freezes = 2, freezeWeek = wk)
        val todayKey = Dates.key(today)
        val recentLimit = Dates.key(today.minusDays(2))
        var d = today
        var n = 0
        if ((p.days[todayKey] ?: 0) == 0) d = d.minusDays(1) // la série d'hier tient encore aujourd'hui
        val created = p.created.ifEmpty { "2000-01-01" }
        for (i in 0 until 1000) {
            val k = Dates.key(d)
            val prev = Dates.key(d.minusDays(1))
            when {
                (p.days[k] ?: 0) != 0 -> n++
                p.frozen[k] == true -> Unit // jour gelé : ne casse pas, ne compte pas
                n > 0 && p.freezes > 0 && k < todayKey && k >= recentLimit && (p.days[prev] ?: 0) != 0 ->
                    p = p.copy(frozen = p.frozen + (k to true), freezes = p.freezes - 1)
                else -> break
            }
            d = d.minusDays(1)
            if (k < created) break
        }
        return p to n
    }
}
