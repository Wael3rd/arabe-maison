package io.github.wael3rd.arabemaison.content

import kotlinx.serialization.Serializable

/**
 * Le cours, lu depuis content.json (même fichier que la PWA). Les identifiants (unités, mots) sont
 * permanents : la progression y est rattachée (playbook, faille 9). Tout champ inconnu est ignoré.
 */
@Serializable
data class Content(
    val schema: Int = 1,
    val title: String = "",
    val updatedAt: String = "",
    val guide: String = "",
    val games: List<Game> = emptyList(),
    val corrections: String = "",
    val lexique: String = "",
    val units: List<CourseUnit> = emptyList(),
) {
    val allWords: List<Word> get() = units.flatMap { it.vocab }
}

@Serializable
data class Game(val name: String = "", val rule: String = "", val material: String = "")

@Serializable
data class CourseUnit(
    val id: String,
    val num: Int = 0,
    val title: String = "",
    val icon: String = "",
    /** Couleur #RRGGBB. */
    val color: String = "#22B573",
    val goal: String = "",
    val vocab: List<Word> = emptyList(),
    val notes: String = "",
    val dialogue: List<DialogueLine> = emptyList(),
    val dialogueNote: String = "",
    /** Exercices pour la séance avec papa (markdown). */
    val exercises: List<String> = emptyList(),
    val defi: String = "",
    /** Pages du cahier : "jeudi" / "samedi" -> consignes. « consigne => ligne 1 / ligne 2 » : modèle à recopier. */
    val cahier: Map<String, List<String>> = emptyMap(),
    /** Auto-évaluation (dernière unité). */
    val checklist: List<String> = emptyList(),
    /** Texte « et après » (markdown). */
    val apres: String = "",
    /** Rythme de l'unité (markdown). */
    val parcours: String = "",
)

@Serializable
data class Word(
    val id: String,
    val fr: String = "",
    /** Arabe standard vocalisé. */
    val ar: String = "",
    /** Lecture en lettres latines. */
    val lat: String = "",
    /** Tunisien en écriture arabe. */
    val tn: String = "",
    /** Tunisien en lettres latines (chiffres arabizi : 3, 7, 9...). */
    val tnLat: String = "",
    val emoji: String = "",
    val note: String = "",
)

@Serializable
data class DialogueLine(
    /** Locuteur (أ, ب...). */
    val who: String = "",
    val ar: String = "",
    val tnLat: String = "",
    /** Tunisien en écriture arabe : absent aujourd'hui (playbook, voix tunisienne). */
    val tn: String = "",
    val fr: String = "",
)
