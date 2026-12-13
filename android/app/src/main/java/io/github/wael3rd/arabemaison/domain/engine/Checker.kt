package io.github.wael3rd.arabemaison.domain.engine

import io.github.wael3rd.arabemaison.domain.alphabet.AbcChecker
import io.github.wael3rd.arabemaison.domain.text.ArabicText.normAr
import io.github.wael3rd.arabemaison.domain.text.ArabicText.normFr

/**
 * Vérification d'une réponse (js/engine.js choiceLogic, tiles, spell, fill, speak, intro).
 * [Answer.Choice] indexe `opts`, [Answer.Tiles] indexe `bank`. Une réponse d'un autre genre que celui
 * attendu compte comme fausse (sauf Intro et Match, qui ne se vérifient pas).
 */
object Checker {
    fun check(ex: Exercise, answer: Answer): CheckResult = when (ex) {
        is Exercise.Intro -> CheckResult(ok = true, silent = true)
        is Exercise.Match -> CheckResult(ok = true, silent = true)
        is Exercise.PickAr -> choice(ex.opts, answer, { it == ex.w }) { ar(it.ar) }
        is Exercise.Listen -> choice(ex.opts, answer, { it == ex.w }) { ar(it.ar) }
        is Exercise.Tn2Std -> choice(ex.opts, answer, { it == ex.w }) { ar(it.ar) }
        is Exercise.PickFr -> choice(ex.opts, answer, { it == ex.w }) { txt(it.fr) }
        is Exercise.Read -> choice(ex.opts, answer, { it == ex.w }) { txt(it.lat) }
        is Exercise.Std2Tn -> choice(ex.opts, answer, { it == ex.w }) { txt("🇹🇳 " + it.tnLat) }
        is Exercise.TnLine -> choice(ex.opts, answer, { it == ex.line }) { txt(it.fr) }
        is Exercise.Fill -> {
            val chosen = (answer as? Answer.Choice)?.index?.let { ex.opts.getOrNull(it) }
            CheckResult(ok = chosen != null && normAr(chosen) == normAr(ex.toks[ex.idx]), solution = ex.line.ar, solutionIsArabic = true)
        }
        is Exercise.Spell -> {
            val got = tiles(ex.bank, answer)
            CheckResult(ok = got != null && got.joinToString("") == ex.letters.joinToString(""), solution = ex.w.ar, solutionIsArabic = true)
        }
        is Exercise.BuildAr -> {
            val got = tiles(ex.bank, answer)
            CheckResult(ok = got != null && normAr(got.joinToString(" ")) == normAr(ex.ans.joinToString(" ")), solution = ex.line.ar, solutionIsArabic = true)
        }
        is Exercise.BuildFr -> {
            val got = tiles(ex.bank, answer)
            CheckResult(ok = got != null && normFr(got.joinToString(" ")) == normFr(ex.ans.joinToString(" ")), solution = ex.line.fr)
        }
        is Exercise.Speak -> CheckResult(
            ok = (answer as? Answer.Spoken)?.ok == true, solution = ex.target.ar, solutionIsArabic = true, noHeart = true,
        )
        is Exercise.Abc -> AbcChecker.check(ex.q, answer)
    }

    private class Sol(val text: String, val arabic: Boolean)
    private fun ar(s: String) = Sol(s, true)
    private fun txt(s: String) = Sol(s, false)

    private fun <T> choice(opts: List<T>, answer: Answer, isRight: (T) -> Boolean, sol: (T) -> Sol): CheckResult {
        val chosen = (answer as? Answer.Choice)?.index?.let { opts.getOrNull(it) }
        val right = opts.firstOrNull(isRight)
        val s = right?.let(sol)
        return CheckResult(ok = chosen != null && isRight(chosen), solution = s?.text.orEmpty(), solutionIsArabic = s?.arabic == true)
    }

    /** Tuiles choisies, ou null si la réponse n'est pas une suite d'indices valides. */
    private fun tiles(bank: List<String>, answer: Answer): List<String>? {
        val idx = (answer as? Answer.Tiles)?.indices ?: return null
        val got = idx.map { bank.getOrNull(it) }
        return if (got.any { it == null }) null else got.filterNotNull()
    }
}
