package io.github.wael3rd.arabemaison.domain.text

/** Texte arabe et français (js/util.js). CONTRAT : signatures figées, corps à porter (worker moteur). */
object ArabicText {
    fun normAr(s: String): String = s.trim() // PROVISOIRE
    fun normFr(s: String): String = s.trim().lowercase() // PROVISOIRE
    fun similarity(a: String, b: String): Double = if (a == b) 1.0 else 0.0 // PROVISOIRE
    fun arLetters(word: String): List<String> = word.map { it.toString() } // PROVISOIRE
    fun tokensAr(s: String): List<String> = s.split(Regex("\\s+")).filter { it.isNotBlank() } // PROVISOIRE
    fun tokensFr(s: String): List<String> = s.split(Regex("\\s+")).filter { it.isNotBlank() } // PROVISOIRE
    /** Compare ce que la reconnaissance vocale a entendu ([alts]) au texte attendu (js/util.js speechMatch). */
    fun speechMatch(alts: List<String>, ar: String, lat: String = ""): SpeechMatch = SpeechMatch(false, 0.0, alts.firstOrNull() ?: "") // PROVISOIRE
}

data class SpeechMatch(val ok: Boolean, val score: Double, val heard: String)
