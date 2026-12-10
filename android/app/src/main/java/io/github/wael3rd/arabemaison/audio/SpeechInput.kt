package io.github.wael3rd.arabemaison.audio

/** Reconnaissance vocale (js/tts.js stt). */
interface SpeechInput {
    /** Un service de reconnaissance existe sur l'appareil. */
    val available: Boolean
    fun hasPermission(): Boolean
    /** Écoute une fois. Renvoie les essais (meilleur d'abord, 5 au plus) ; lève [SpeechException] sinon. Annulable. */
    suspend fun listen(language: String = "ar-SA"): List<String>
    /** Arrête l'écoute en cours (le résultat part quand même). */
    fun stop()
}

/** [code] : no-speech, audio-capture, not-allowed, network, aborted, ou un autre texte. */
class SpeechException(val code: String) : Exception(code)

/** Messages de la PWA (js/engine.js ERR), adaptés à Android. */
object SpeechMessages {
    private val ERR = mapOf(
        "no-speech" to "Je n'ai rien entendu : appuie, attends le petit bip, puis parle fort.",
        "audio-capture" to "Le micro ne répond pas.",
        "not-allowed" to "Le micro est bloqué : autorise-le dans les réglages de l'appli.",
        "network" to "Pas de réseau : la reconnaissance vocale a besoin d’internet.",
        "aborted" to "Réessaie.",
    )
    fun forCode(code: String): String = ERR[code] ?: "Micro indisponible ($code)."
}
