package io.github.wael3rd.arabemaison.domain.text

import java.text.Normalizer
import java.util.Locale

/**
 * Texte arabe et français : portage à l'identique de js/util.js (normAr, normFr, similarity, arLetters,
 * tokensAr, tokensFr, speechMatch). Les tests différentiels comparent chaque résultat à ceux de la PWA.
 *
 * Attention aux classes de caractères JS : `\s` JS inclut les espaces Unicode (NBSP, U+2000-200A, BOM...),
 * pas `\s` de Java ; on écrit la liste à la main.
 */
object ArabicText {
    /** `\s` de JavaScript. */
    private const val WS = "\t\n\u000B\u000C\r    -     　﻿"

    private val HARAKAT = Regex("[ً-ْٰـ]")
    private val ALEF = Regex("[إأآٱ]")
    private val NOT_AR_NOR_SPACE = Regex("[^ء-ي$WS]")
    private val SPACES = Regex("[$WS]+")
    private val COMBINING = Regex("[̀-ͯ]")
    private val NOT_LATIN = Regex("[^a-z0-9' ]")

    /** Arabe sans voyelles, hamzas ni tatwil, lettres arabes et espaces seulement. */
    fun normAr(s: String): String =
        s.replace(HARAKAT, "").replace(ALEF, "ا").replace('ى', 'ي').replace('ة', 'ه')
            .replace('ؤ', 'و').replace('ئ', 'ي').replace(NOT_AR_NOR_SPACE, "")
            .replace(SPACES, " ").trim(' ')

    fun normFr(s: String): String =
        Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(COMBINING, "")
            .replace(NOT_LATIN, " ").replace(SPACES, " ").trim(' ')

    /** Ressemblance 0..1 (distance de Levenshtein normalisée). */
    fun similarity(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        val m = a.length
        val n = b.length
        val d = Array(m + 1) { i -> IntArray(n + 1).also { it[0] = i } }
        for (j in 1..n) d[0][j] = j
        for (i in 1..m) for (j in 1..n) {
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        }
        return 1 - d[m][n].toDouble() / maxOf(m, n)
    }

    private fun isHaraka(c: Char) = c in 'ً'..'ْ' || c == 'ٰ'

    /** Découpe un mot arabe en lettres (lettre + ses voyelles courtes). */
    fun arLetters(word: String): List<String> {
        val out = ArrayList<StringBuilder>()
        for (ch in word.replace("ـ", "")) {
            if (isHaraka(ch) && out.isNotEmpty()) out.last().append(ch) else out.add(StringBuilder().append(ch))
        }
        return out.map { it.toString() }
    }

    private val TOKEN_END = Regex("[.,،؟!:]+$")
    private val TOKEN_PUNCT_ONLY = Regex("^[.,،؟!:?]+$")
    private val PUNCT_FR = Regex("([.,!?:;])")

    /** Découpe une phrase en tuiles (sans la ponctuation isolée). */
    fun tokensAr(s: String): List<String> =
        s.split(SPACES).map { it.replace(TOKEN_END, "") }.filter { it.isNotEmpty() && !TOKEN_PUNCT_ONLY.matches(it) }

    fun tokensFr(s: String): List<String> =
        s.replace(PUNCT_FR, " ").split(SPACES).filter { it.isNotEmpty() }

    // ---------- prononciation ----------
    private val NUM: Map<Int, List<String>> = mapOf(
        0 to listOf("صفر"), 1 to listOf("واحد", "واحده", "احد", "احدي"),
        2 to listOf("اثنان", "اثنين", "اثنتان", "اثنتين", "زوز"),
        3 to listOf("ثلاث", "ثلاثه"), 4 to listOf("اربع", "اربعه"), 5 to listOf("خمس", "خمسه"),
        6 to listOf("ست", "سته"), 7 to listOf("سبع", "سبعه"),
        8 to listOf("ثماني", "ثمانيه", "ثمان"), 9 to listOf("تسع", "تسعه"), 10 to listOf("عشر", "عشره"),
        11 to listOf("احدي عشره", "احد عشر", "احدي عشر"), 12 to listOf("اثنا عشر", "اثنتا عشره", "اثنتي عشره"),
    )
    private val FOLD = mapOf('ث' to 'س', 'ذ' to 'ز', 'ظ' to 'ز', 'ض' to 'د', 'ص' to 'س', 'ط' to 'ت')

    private fun foldWord(word: String): String {
        var t = String(CharArray(word.length) { FOLD[word[it]] ?: word[it] }).replace("ء", "")
        if (t.length > 3 && t.startsWith("وال")) t = t.substring(3)
        else if (t.length > 3 && (t.startsWith("ال") || t.startsWith("لل"))) t = t.substring(2)
        else if (t.length > 3 && t.startsWith("و")) t = t.substring(1)
        return t
    }

    private fun skel(s: String): List<String> =
        normAr(s).split(' ').filter { it.isNotEmpty() }.map(::foldWord).filter { it.isNotEmpty() }

    /** Math.round de JS : arrondi vers +infini sur les demis. */
    private fun jsRound(x: Double): Int = Math.floor(x + 0.5).toInt()

    private fun editDist(a: String, b: String): Int = jsRound((1 - similarity(a, b)) * maxOf(a.length, b.length))
    private fun wordOk(w: String, h: String): Boolean = editDist(w, h) <= maxOf(1, jsRound(w.length * 0.3))

    private val DIGIT_RUNS = Regex("[0-9]+")

    /** Remplace les nombres écrits en chiffres par le mot qui colle le mieux à la cible. */
    private fun heardSkel(s: String, target: List<String>): List<String> {
        val ascii = buildString { for (c in s) { if (c in '٠'..'٩') append(c - '٠') else append(c) } }
        val out = ArrayList<String>()
        var last = 0
        fun text(p: String) { out += skel(p) }
        for (m in DIGIT_RUNS.findAll(ascii)) {
            text(ascii.substring(last, m.range.first))
            last = m.range.last + 1
            val n = m.value.toBigInteger()
            val forms = (if (n <= 12.toBigInteger()) NUM[n.toInt()] else null).orEmpty().map(::skel)
            if (forms.isEmpty()) continue
            fun score(f: List<String>) = f.count { x -> target.any { t -> wordOk(t, x) } }
            out += forms.reduce { a, b -> if (score(b) > score(a)) b else a }
        }
        text(ascii.substring(last))
        return out
    }

    private val LATIN_DROP = Regex("[0-9'-]")
    private val OU = Regex("ou")
    private val DOUBLED = Regex("(.)\\1")
    private val HAS_ARABIC_OR_DIGIT = Regex("[ء-ي٠-٩0-9]")
    private val HAS_LATIN = Regex("[a-zA-Z]")

    private fun latin(s: String): String =
        normFr(s).replace(LATIN_DROP, "").replace(OU, "u").replace(DOUBLED, "$1").replace(SPACES, "")

    /** Compare ce que la reconnaissance vocale a entendu ([alts]) au texte attendu (js/util.js speechMatch). */
    fun speechMatch(alts: List<String>, ar: String, lat: String = ""): SpeechMatch {
        val variants = (listOf(ar.replace("/", " ")) + (if (ar.contains('/')) ar.split('/') else emptyList()))
            .map(::skel).filter { it.isNotEmpty() }
        var best = SpeechMatch(false, 0.0, alts.firstOrNull() ?: "")
        for (alt in alts) {
            if (!HAS_ARABIC_OR_DIGIT.containsMatchIn(alt)) { // lettres latines : on compare à la lecture
                if (lat.isNotEmpty() && HAS_LATIN.containsMatchIn(alt)) {
                    val sc = similarity(latin(alt), latin(lat.split('/')[0]))
                    val sc2 = similarity(latin(alt), latin(lat))
                    val s = maxOf(sc, sc2)
                    if (s > best.score) best = SpeechMatch(s >= 0.6, s, alt)
                }
                continue
            }
            for (v in variants) {
                val h = heardSkel(alt, v)
                if (h.isEmpty()) continue
                val a = similarity(h.joinToString(""), v.joinToString(""))
                val cover = v.count { w -> h.any { x -> wordOk(w, x) } }.toDouble() / v.size
                val inside = h.joinToString("").contains(v.joinToString(""))
                val s = maxOf(a, cover, if (inside) 1.0 else 0.0)
                val ok = a >= 0.6 || cover >= 0.75 || inside
                if ((ok && !best.ok) || (ok == best.ok && s > best.score)) best = SpeechMatch(ok, s, alt)
            }
        }
        return best
    }
}

data class SpeechMatch(val ok: Boolean, val score: Double, val heard: String)
