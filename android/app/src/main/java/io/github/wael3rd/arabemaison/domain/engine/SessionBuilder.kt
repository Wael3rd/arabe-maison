package io.github.wael3rd.arabemaison.domain.engine

import io.github.wael3rd.arabemaison.content.Content
import io.github.wael3rd.arabemaison.content.Word
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.Settings
import kotlin.random.Random

/**
 * Génération des séances (js/engine.js buildSession). CONTRAT : signatures figées, corps à porter (worker moteur).
 * [micAvailable] : reconnaissance vocale disponible et pas mise en pause (« je ne peux pas parler »).
 */
class SessionBuilder(private val random: Random = Random.Default) {
    fun forNode(node: PathNode, content: Content, profile: Profile, settings: Settings, micAvailable: Boolean): List<Exercise> =
        node.words.map { Exercise.Intro(it) } // PROVISOIRE

    /** Entraînement : mots les plus faibles du [pool]. */
    fun practice(pool: List<Word>, content: Content, profile: Profile, settings: Settings, micAvailable: Boolean): List<Exercise> =
        pool.take(3).map { Exercise.Intro(it) } // PROVISOIRE

    companion object {
        /** Mots vus (étapes « Nouveaux mots » réussies), ou ceux de l'unité 1 s'il y en a moins de 4. */
        fun practicePool(content: Content, profile: Profile): List<Word> {
            val seen = PathEngine.allNodes(content).filter { it.type == NodeType.LEARN && profile.done.containsKey(it.id) }.flatMap { it.words }
            return if (seen.size >= 4) seen else content.units.firstOrNull()?.vocab.orEmpty()
        }
    }
}

/** Vérification d'une réponse (js/engine.js R.*.check). CONTRAT : signature figée. */
object Checker {
    fun check(ex: Exercise, answer: Answer): CheckResult = CheckResult(ok = true, silent = ex is Exercise.Intro) // PROVISOIRE
}
