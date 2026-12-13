package io.github.wael3rd.arabemaison.domain.rewards

import io.github.wael3rd.arabemaison.content.Content
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.engine.NodeType
import io.github.wael3rd.arabemaison.domain.engine.PathEngine
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.ui.home.Stats
import java.time.LocalDate
import io.github.wael3rd.arabemaison.domain.alphabet.Alphabet

/** Un badge d'apprentissage : emoji, nom, condition lisible, obtenu ou non. */
data class Badge(val id: String, val emoji: String, val name: String, val condition: String, val earned: Boolean)

/** Fennec : niveau 1 à 10 selon les mots bien connus (force 3 ou plus). */
data class FennecLevel(val level: Int, val known: Int, val from: Int, val next: Int?) {
    /** Part du chemin vers le niveau suivant (1 au niveau maximum). */
    val fraction: Float get() = if (next == null) 1f else ((known - from).toFloat() / (next - from)).coerceIn(0f, 1f)
    val remaining: Int get() = if (next == null) 0 else (next - known).coerceAtLeast(0)
    /** Le fennec grandit un peu : 0,85 au niveau 1, 1,15 au niveau 10. */
    val scale: Float get() = 0.85f + (level - 1) * (0.30f / 9f)
}

/** Badges et niveau : calculés depuis le profil et le contenu, jamais stockés. */
object Badges {
    /** Mots bien connus requis pour atteindre chaque niveau (niveau 1 = 0). */
    val LEVEL_STEPS = listOf(0, 5, 15, 30, 45, 65, 85, 105, 125, 140)

    fun level(known: Int): FennecLevel {
        val idx = LEVEL_STEPS.indexOfLast { known >= it }.coerceAtLeast(0)
        val next = LEVEL_STEPS.getOrNull(idx + 1)
        return FennecLevel(idx + 1, known, LEVEL_STEPS[idx], next)
    }

    /** Unités finies : toutes leurs étapes sont faites (le défi de la semaine ne compte pas, il est validé par papa). */
    fun finishedUnits(p: Profile, content: Content): Int {
        val byUnit = PathEngine.allNodes(content).filter { it.type != NodeType.DEFI }.groupBy { it.unit.id }
        return byUnit.values.count { nodes -> nodes.isNotEmpty() && nodes.all { p.done.containsKey(it.id) } }
    }

    /** Unités dont tous les mots sont bien connus (les unités sans vocabulaire ne comptent pas). */
    fun masteredUnits(p: Profile, content: Content): Int =
        content.units.count { u -> u.vocab.isNotEmpty() && u.vocab.all { (p.words[it.id]?.s ?: 0) >= 3 } }

    fun all(p: Profile, content: Content, today: LocalDate): List<Badge> {
        val known = Stats.knownWords(p)
        val units = finishedUnits(p, content)
        val best = maxOf(Stats.bestStreak(p), ProfileOps.streak(p, today).second)
        val defi = p.done.keys.any { it.endsWith("-defi") }
        val mastered = masteredUnits(p, content)
        return listOf(
            Badge("step1", "⭐", "Premier pas", "Réussir une étape", p.done.keys.any { !Alphabet.isAbc(it) }),
            Badge("word1", "🌱", "Premier mot", "Connaître bien 1 mot", known >= 1),
            Badge("word10", "📘", "10 mots", "Connaître bien 10 mots", known >= 10),
            Badge("word50", "📚", "50 mots", "Connaître bien 50 mots", known >= 50),
            Badge("word100", "🎓", "100 mots", "Connaître bien 100 mots", known >= 100),
            Badge("unit1", "🏁", "Première unité", "Finir 1 unité", units >= 1),
            Badge("unit3", "🥉", "3 unités", "Finir 3 unités", units >= 3),
            Badge("unit6", "🥈", "6 unités", "Finir 6 unités", units >= 6),
            Badge("unit12", "🥇", "12 unités", "Finir 12 unités", units >= 12),
            Badge("streak3", "🔥", "3 jours de suite", "Jouer 3 jours de suite", best >= 3),
            Badge("streak7", "🌿", "7 jours de suite", "Jouer 7 jours de suite", best >= 7),
            Badge("streak30", "🌳", "30 jours de suite", "Jouer 30 jours de suite", best >= 30),
            Badge("defi", "🎁", "Défi relevé", "Faire valider un défi", defi),
            Badge("master", "💎", "Unité maîtrisée", "Bien connaître tous les mots d'une unité", mastered >= 1),
            Badge("xp1000", "⚡", "1000 XP", "Gagner 1000 XP", p.xp >= 1000),
        )
    }
}
