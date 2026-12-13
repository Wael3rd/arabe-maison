package io.github.wael3rd.arabemaison.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * Modèle d'un profil enfant, fidèle au format de la PWA (js/store.js, js/cloud.js).
 *
 * Règle 0 : personne ne perd sa progression. Ce modèle se relit et se réécrit à l'identique :
 * - aucun champ n'est renommé, les clés JSON sont celles de la PWA ;
 * - les champs inconnus (écrits par une version plus récente) sont gardés dans [extra] et réécrits tels quels.
 *
 * Compteurs d'XP : chaque appareil a le sien. [mine] est celui de cet appareil, [dev] ceux des autres.
 * [xp], [days] et [weeks] sont leur somme (voir SyncMerge.recompute).
 */
data class Profile(
    val id: String,
    val name: String = "",
    val avatar: String = "",
    val color: String = "",
    val xp: Int = 0,
    /** XP par jour, clé AAAA-MM-JJ (heure locale). */
    val days: Map<String, Int> = emptyMap(),
    /** XP par semaine, clé = date du lundi AAAA-MM-JJ. */
    val weeks: Map<String, Int> = emptyMap(),
    val hearts: Int = 5,
    val heartsTs: Long = 0,
    /** Étapes réussies : identifiant de nœud (ex. u5-learn2) -> nombre de réussites et dernière date. */
    val done: Map<String, DoneMark> = emptyMap(),
    /** Force des mots : identifiant de mot (ex. u5w3) -> force 0..5, essais, dernière révision. */
    val words: Map<String, WordStat> = emptyMap(),
    val freezes: Int = 2,
    val freezeWeek: String = "",
    /** Jours gelés (série protégée). */
    val frozen: Map<String, Boolean> = emptyMap(),
    /** Cases de l'auto-évaluation, clé = id d'unité + index (ex. u120). Peut contenir false. */
    val checks: Map<String, Boolean> = emptyMap(),
    /** Date de création AAAA-MM-JJ. */
    val created: String = "",
    /** Compteur de cet appareil (jamais envoyé tel quel : il part dans dev[deviceId]). */
    val mine: Counter = Counter(),
    /** Compteurs des autres appareils. */
    val dev: Map<String, Counter> = emptyMap(),
    /** Numéro de remise à zéro. */
    val rev: Int = 0,
    /** Date de la dernière modification du prénom, de l'avatar ou de la couleur (ms). */
    val imt: Long = 0,
    /** Date du dernier changement des cœurs (ms). */
    val hmt: Long = 0,
    /** Champs inconnus de cette version : gardés et réécrits tels quels. */
    val extra: JsonObject = JsonObject(emptyMap()),
)

data class Counter(
    val xp: Int = 0,
    val days: Map<String, Int> = emptyMap(),
    val weeks: Map<String, Int> = emptyMap(),
)

data class DoneMark(val n: Int = 0, val at: Long = 0)

data class WordStat(val s: Int = 0, val n: Int = 0, val t: Long = 0)

/** Réglages propres à l'appareil (jamais synchronisés, comme dans la PWA). */
@Serializable
data class Settings(
    /** Nom de la voix TextToSpeech choisie, vide = automatique. */
    val voiceName: String = "",
    val rate: Float = 0.85f,
    val slowRate: Float = 0.5f,
    val hearts: Boolean = true,
    val dailyGoal: Int = 20,
    val mic: Boolean = true,
    val sounds: Boolean = true,
    val haptics: Boolean = true,
    val unlockAll: Boolean = false,
    val speakTn: Boolean = true,
    val showLat: Boolean = true,
    val karaoke: Boolean = true,
    /** Animations réduites (accessibilité). */
    val reduceMotion: Boolean = false,
    /** Taille du texte, 1.0 = normale (accessibilité). */
    val textScale: Float = 1f,
    /** Rappel doux quotidien (désactivé par défaut : seul le parent l'active). */
    val reminders: Boolean = false,
    val reminderHour: Int = 18,
    val reminderMinute: Int = 0,
    /** Les jours de séance (mardi, jeudi, samedi), le rappel annonce la séance du jour. */
    val seanceReminders: Boolean = true,
    /** Bascule « Littéraire | Tunisien » (js/dual.js, réglage « view ») : "ar" ou "tn", commun à toute l'appli. */
    val view: String = "ar",
    /** Record du défi éclair de l'alphabet, par profil (comme localStorage ar.abcBest.<id> de la PWA). */
    val abcBest: Map<String, Int> = emptyMap(),
)

/** Résumé d'une copie de sauvegarde locale. */
data class BackupInfo(
    val id: Long,
    val at: Long,
    val reason: String,
    val profileCount: Int,
    val summary: String,
)

/** L'état local visible par l'interface. */
data class AppState(
    val loaded: Boolean = false,
    val profiles: List<Profile> = emptyList(),
    val currentId: String? = null,
    val settings: Settings = Settings(),
    /** sha256("ar:" + code) en hexadécimal, comme la PWA. */
    val pinHash: String? = null,
    val pinAt: Long = 0,
    /** Profils supprimés : id -> date (ms). Propagé à tous les appareils. */
    val gone: Map<String, Long> = emptyMap(),
    /** Profils modifiés ici et pas encore confirmés dans le compte. */
    val dirtyIds: Set<String> = emptySet(),
    /** Dernière erreur d'écriture locale, à montrer au parent (échec visible). */
    val storageError: String? = null,
) {
    val me: Profile? get() = profiles.firstOrNull { it.id == currentId }
}
