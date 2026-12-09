package io.github.wael3rd.arabemaison.audio

import kotlinx.coroutines.flow.StateFlow

/** Voix (TextToSpeech). CONTRAT : interface figée. */
interface Speaker {
    val ready: StateFlow<Boolean>
    /** Voix arabes disponibles sur l'appareil. */
    fun voices(): List<VoiceInfo>
    /** Lit [text]. [onRange] : passage en cours de lecture (karaoké), indices de caractères dans [text]. */
    fun speak(text: String, slow: Boolean = false, onRange: ((IntRange) -> Unit)? = null, onDone: (() -> Unit)? = null)
    fun stop()
}

data class VoiceInfo(val name: String, val locale: String, val needsNetwork: Boolean)

/** Sons et vibrations nommés (playbook : tap, succès, erreur). CONTRAT : interface figée. */
interface Feedback {
    fun tap()
    fun ok()
    fun bad()
    fun win()
}
