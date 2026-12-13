package io.github.wael3rd.arabemaison.domain.engine

import io.github.wael3rd.arabemaison.content.CourseUnit
import io.github.wael3rd.arabemaison.content.DialogueLine
import io.github.wael3rd.arabemaison.content.Word
import io.github.wael3rd.arabemaison.domain.alphabet.AbcEx

/** Types d'étapes du parcours (js/engine.js NODE_ICON / NODE_LABEL). */
enum class NodeType(val icon: String, val label: String, val xp: Int) {
    LEARN("⭐", "Nouveaux mots", 10),
    TN("🇹🇳", "Parle tunisien", 10),
    DIALOGUE("💬", "Dialogue", 10),
    REVIEW("🏆", "Révision de l'unité", 15),
    DEFI("🎁", "Défi de la semaine", 20),
    CHECKLIST("✅", "Auto-évaluation", 20),
}

/** Jour de séance avec papa. */
enum class SessionDay(val key: String, val icon: String, val label: String, val duration: String, val what: String) {
    MARDI("mardi", "📖", "Mardi", "20 min", "lecture à voix haute"),
    JEUDI("jeudi", "✍️", "Jeudi", "20 min", "écrit, avec le cahier"),
    SAMEDI("samedi", "🗣️", "Samedi", "45 min", "oral en tunisien"),
}

/**
 * Une étape du parcours. [id] est EXACTEMENT celui de la PWA (ex. "u5-learn2", "u12-conv1") :
 * c'est la clé de Profile.done.
 */
data class PathNode(
    val id: String,
    val type: NodeType,
    val unit: CourseUnit,
    val day: SessionDay?,
    /** Partie (1..of) pour les étapes découpées. */
    val part: Int? = null,
    val of: Int? = null,
    /** Étape LEARN : mots nouveaux, et mots des parties précédentes. */
    val words: List<Word> = emptyList(),
    val before: List<Word> = emptyList(),
    /** Étape DIALOGUE : répliques. */
    val lines: List<DialogueLine> = emptyList(),
    /** Révision globale (dernière unité, sans vocabulaire). */
    val global: Boolean = false,
    /** Libellé affiché, ex. « Nouveaux mots 2/3 ». */
    val label: String,
) {
    val icon: String get() = type.icon
}

enum class NodeState { DONE, CURRENT, OPEN, LOCKED, PENDING, BONUS }

/**
 * État du parcours pour un profil. Différence voulue avec la PWA (faille 8) : une étape non faite
 * située avant la dernière étape réussie devient BONUS (ouverte, ne bloque pas), le parcours ne recule jamais.
 */
data class PathState(
    val nodes: List<PathNode>,
    val states: Map<String, NodeState>,
    val currentId: String?,
    /** Défis atteints et pas encore validés par papa. */
    val pending: List<PathNode>,
) {
    val current: PathNode? get() = nodes.firstOrNull { it.id == currentId }
}

/** Ce qu'on fait prononcer au micro. [wordId] null pour une réplique de dialogue. */
data class SpeakTarget(val wordId: String?, val ar: String, val lat: String = "")

/** Un exercice d'une leçon (js/engine.js X.*). [words] : mots dont la force bouge selon la réponse. */
sealed interface Exercise {
    val words: List<Word>
    /** Identifiants dont la force bouge selon la réponse : ceux de [words], ou la lettre d'un exercice de l'alphabet. */
    val progressIds: List<String> get() = words.map { it.id }

    data class Intro(val w: Word) : Exercise { override val words get() = listOf(w) }
    /** Choisir l'arabe pour un mot français. [pic] : options avec images (emoji). */
    data class PickAr(val w: Word, val opts: List<Word>, val pic: Boolean) : Exercise { override val words get() = listOf(w) }
    /** Choisir le français pour un mot arabe. */
    data class PickFr(val w: Word, val opts: List<Word>) : Exercise { override val words get() = listOf(w) }
    /** Écouter et choisir l'arabe entendu. */
    data class Listen(val w: Word, val opts: List<Word>) : Exercise { override val words get() = listOf(w) }
    /** Lire l'arabe et choisir la lecture latine. */
    data class Read(val w: Word, val opts: List<Word>) : Exercise { override val words get() = listOf(w) }
    /** Tunisien -> standard. */
    data class Tn2Std(val w: Word, val opts: List<Word>) : Exercise { override val words get() = listOf(w) }
    /** Standard -> tunisien. */
    data class Std2Tn(val w: Word, val opts: List<Word>) : Exercise { override val words get() = listOf(w) }
    /** Associer les paires : arabe <-> français, ou arabe <-> tunisien si [tn]. */
    data class Match(val pairs: List<Word>, val tn: Boolean) : Exercise { override val words get() = pairs }
    /** Écrire le mot avec des lettres : [letters] la bonne suite, [bank] les tuiles mélangées. */
    data class Spell(val w: Word, val letters: List<String>, val bank: List<String>) : Exercise { override val words get() = listOf(w) }
    data class Speak(val target: SpeakTarget, val word: Word?) : Exercise { override val words get() = listOfNotNull(word) }
    /** Phrase arabe en tuiles, à partir du français, ou à l'écoute si [listen]. */
    data class BuildAr(val line: DialogueLine, val ans: List<String>, val bank: List<String>, val listen: Boolean) : Exercise { override val words get() = emptyList<Word>() }
    /** Phrase française en tuiles à partir de l'arabe. */
    data class BuildFr(val line: DialogueLine, val ans: List<String>, val bank: List<String>) : Exercise { override val words get() = emptyList<Word>() }
    /** Compléter le trou [idx] de la phrase [toks]. */
    data class Fill(val line: DialogueLine, val toks: List<String>, val idx: Int, val opts: List<String>) : Exercise { override val words get() = emptyList<Word>() }
    /** Une réplique en tunisien : choisir le sens. */
    data class TnLine(val line: DialogueLine, val opts: List<DialogueLine>) : Exercise { override val words get() = emptyList<Word>() }
    /** Un exercice de l'alphabet (domain/alphabet) : sa force porte sur la lettre (ab:…), jamais sur un mot du cours. */
    data class Abc(val q: AbcEx) : Exercise {
        override val words get() = emptyList<Word>()
        override val progressIds get() = listOf(q.letter.id)
    }
}

/** Réponse de l'enfant, selon l'exercice. */
sealed interface Answer {
    data class Choice(val index: Int) : Answer
    /** Indices dans la banque de tuiles, dans l'ordre choisi. */
    data class Tiles(val indices: List<Int>) : Answer
    /** Résultat du micro : [ok] reconnu, ou passé. */
    data class Spoken(val ok: Boolean) : Answer
    data object Seen : Answer
    /** Tracé au doigt : part de la lettre couverte et part du tracé posée sur la lettre (0..1). */
    data class Traced(val cover: Float, val prec: Float) : Answer
}

/**
 * Résultat d'une vérification. [solution] : texte de la bonne réponse à afficher en cas d'erreur
 * ([solutionIsArabic] pour la police et le sens d'écriture). [noHeart] : une erreur sans perte de cœur (micro).
 * [solutionNote] : précision en français sous la solution ; [solutionHits] : passages de la solution en rouge.
 */
data class CheckResult(
    val ok: Boolean,
    val solution: String = "",
    val solutionIsArabic: Boolean = false,
    val noHeart: Boolean = false,
    val silent: Boolean = false,
    val solutionNote: String = "",
    val solutionHits: List<IntRange> = emptyList(),
)
