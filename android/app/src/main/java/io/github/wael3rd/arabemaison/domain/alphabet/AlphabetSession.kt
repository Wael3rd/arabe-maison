package io.github.wael3rd.arabemaison.domain.alphabet

import io.github.wael3rd.arabemaison.domain.engine.Answer
import io.github.wael3rd.arabemaison.domain.engine.CheckResult
import io.github.wael3rd.arabemaison.domain.model.Profile
import kotlin.random.Random

/** Les exercices de l'alphabet (js/alphabet.js, rendus R.abc*). La force bouge sur [letter] (ab:…). */
sealed interface AbcEx {
    val letter: Letter

    /** Présentation : grande lettre, nom, son, formes, moyen mnémotechnique, mot exemple. */
    data class Card(override val letter: Letter) : AbcEx
    /** On entend le nom, on choisit la lettre (parmi ses sœurs). */
    data class Hear(override val letter: Letter, val opts: List<Letter>) : AbcEx
    /** On voit la lettre, on choisit son nom. */
    data class Name(override val letter: Letter, val opts: List<Letter>) : AbcEx
    /** On lit le nom et le son, on trouve la lettre parmi celles qui se ressemblent. */
    data class Dots(override val letter: Letter, val opts: List<Letter>) : AbcEx
    /** La forme de la lettre au début, au milieu ou à la fin d'un mot. */
    data class Form(override val letter: Letter, val pos: FormPos, val opts: List<Letter>) : AbcEx
    /** Toucher la lettre dans le mot exemple [w] (une autre lettre). Réponse : index de la lettre touchée. */
    data class Find(override val letter: Letter, val w: Letter) : AbcEx
    /** Par quelle lettre commence ce mot ? */
    data class Word(override val letter: Letter, val opts: List<Letter>) : AbcEx
    /** Tracer la lettre au doigt. Réponse : [Answer.Traced]. Une erreur ne coûte pas de cœur. */
    data class Trace(override val letter: Letter) : AbcEx

    /** Options d'un exercice à choix ; vide sinon. */
    val choices: List<Letter> get() = when (this) {
        is Hear -> opts; is Name -> opts; is Dots -> opts; is Form -> opts; is Word -> opts
        is Card, is Find, is Trace -> emptyList()
    }
}

/**
 * Construction des étapes de l'alphabet (js/alphabet.js buildEtape) et des options. Le hasard est injecté :
 * à graine égale, étape égale. Ne lit le profil que pour classer les lettres fragiles.
 */
class AlphabetBuilder(private val random: Random = Random.Default) {

    fun <T> shuffle(a: List<T>): List<T> {
        val l = a.toMutableList()
        for (i in l.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val t = l[i]; l[i] = l[j]; l[j] = t
        }
        return l
    }

    /** Les [n] lettres les plus fragiles (à force égale, au hasard). */
    fun weakest(p: Profile?, pool: List<Letter>, n: Int): List<Letter> =
        shuffle(pool).sortedBy { Alphabet.strength(p, it) }.take(maxOf(0, n))

    /** 4 options : la lettre, jusqu'à 2 sœurs, puis d'autres lettres du [pool] (jamais de signe bonus). */
    fun options(L: Letter, pool: List<Letter>, n: Int = 4): List<Letter> {
        val sis = Alphabet.sisters(L)
        val rest = shuffle(pool.filter { it != L && it !in sis && !it.extra })
        return shuffle((listOf(L) + shuffle(sis).take(2) + rest).take(n))
    }

    /** Une étape : au plus 22 exercices, les présentations d'abord, puis les lettres de l'étape et la révision des plus fragiles. */
    fun buildEtape(i: Int, p: Profile?): List<AbcEx> {
        val E = Alphabet.ETAPES[i]
        val seen = Alphabet.seenUpTo(i).filter { !it.extra }
        val pool = if (seen.size >= 4) seen else Alphabet.CORE
        val ex = ArrayList<AbcEx>()
        fun push(type: Kind, L: Letter) {
            ex += when (type) {
                Kind.CARD -> AbcEx.Card(L)
                Kind.HEAR -> AbcEx.Hear(L, options(L, pool))
                Kind.NAME -> AbcEx.Name(L, options(L, pool))
                Kind.DOTS -> AbcEx.Dots(L, options(L, pool))
                Kind.FORM -> AbcEx.Form(L, if (L.joins) FormPos.entries[random.nextInt(3)] else FormPos.FIN, options(L, pool))
                Kind.FIND -> AbcEx.Find(L, Alphabet.wordWith(L))
                Kind.WORD -> AbcEx.Word(L, options(L, pool))
                Kind.TRACE -> AbcEx.Trace(L)
            }
        }
        if (E.final) {
            val kinds = listOf(Kind.HEAR, Kind.NAME, Kind.FORM, Kind.WORD, Kind.DOTS)
            weakest(p, Alphabet.CORE, 20).forEachIndexed { k, L -> push(kinds[k % 5], L) }
            return shuffle(ex)
        }
        val fresh = if (E.review) E.letters.filter { L -> Alphabet.ETAPES.take(i).none { L in it.letters } } else E.letters
        for (L in fresh) {
            push(Kind.CARD, L)
            push(if (L.extra) Kind.WORD else Kind.HEAR, L)
            if (!L.extra) push(Kind.DOTS, L)
        }
        val all = E.letters.filter { !it.extra }
        shuffle(all).forEachIndexed { k, L ->
            push(listOf(Kind.NAME, Kind.FORM, Kind.WORD)[k % 3], L)
            if (k < 3) push(Kind.FIND, L)
        }
        shuffle(all).take(2).forEach { push(Kind.TRACE, it) }
        // Révision des lettres déjà vues les plus fragiles.
        val old = Alphabet.seenUpTo(i - 1).filter { !it.extra && it !in E.letters }
        weakest(p, old, minOf(4, old.size)).forEachIndexed { k, L -> push(if (k % 2 == 1) Kind.NAME else Kind.HEAR, L) }
        // Les présentations d'abord, chacune suivie d'un exercice sur sa lettre ; le reste mélangé.
        val cards = ex.filterIsInstance<AbcEx.Card>()
        val rest = ex.filter { it !is AbcEx.Card }.toMutableList()
        val out = ArrayList<AbcEx>()
        for (c in cards) {
            out += c
            val j = rest.indexOfFirst { it.letter == c.letter && it !is AbcEx.Trace }
            if (j >= 0) out += rest.removeAt(j)
        }
        // Une dizaine de minutes : 22 exercices au plus, en gardant au moins un tracé.
        val room = maxOf(0, MAX - out.size)
        val trace = rest.filterIsInstance<AbcEx.Trace>().take(1)
        val others = shuffle(rest.filter { it !in trace }).take(maxOf(0, room - trace.size))
        return out + shuffle(others + trace)
    }

    /** Une question du défi éclair : la lettre à entendre (parmi les plus fragiles) et 4 options. */
    fun flashRound(p: Profile?, letters: List<Letter>): Pair<Letter, List<Letter>> {
        val m = minOf(6, letters.size)
        val cur = weakest(p, letters, m)[random.nextInt(m)]
        return cur to options(cur, letters)
    }

    private enum class Kind { CARD, HEAR, NAME, DOTS, FORM, FIND, WORD, TRACE }

    companion object { const val MAX = 22 }
}

/** Vérification des exercices de l'alphabet (js/alphabet.js check()). */
object AbcChecker {
    fun check(q: AbcEx, answer: Answer): CheckResult {
        val L = q.letter
        return when (q) {
            is AbcEx.Card -> CheckResult(ok = true, silent = true)
            is AbcEx.Hear -> CheckResult(chosen(q.opts, answer) == L, L.l, solutionIsArabic = true, solutionNote = L.nameLat)
            is AbcEx.Name -> CheckResult(chosen(q.opts, answer) == L, "${L.nameLat} (${L.son})")
            is AbcEx.Dots -> CheckResult(chosen(q.opts, answer) == L, L.l, solutionIsArabic = true, solutionNote = L.tip)
            is AbcEx.Form -> CheckResult(chosen(q.opts, answer) == L, Alphabet.form(L, q.pos), solutionIsArabic = true)
            is AbcEx.Word -> spelledSolution(chosen(q.opts, answer) == L, L.word, L)
            is AbcEx.Find -> {
                val i = (answer as? Answer.Choice)?.index
                val cs = Alphabet.clusters(q.w.word)
                spelledSolution(i != null && i in cs.indices && Alphabet.same(cs[i], L), q.w.word, L)
            }
            is AbcEx.Trace -> {
                val t = answer as? Answer.Traced
                val ok = t != null && Alphabet.traceOk(t.cover, t.prec)
                val note = when {
                    ok -> ""
                    t == null || t.cover < 0.5f -> "Suis bien toute la forme verte."
                    else -> "Reste sur la forme verte."
                }
                CheckResult(ok, L.l, solutionIsArabic = true, noHeart = true, solutionNote = note)
            }
        }
    }

    private fun chosen(opts: List<Letter>, a: Answer): Letter? = (a as? Answer.Choice)?.index?.let { opts.getOrNull(it) }

    /** Le mot avec la lettre cherchée en rouge (lettres découpées, liaisons gardées). */
    private fun spelledSolution(ok: Boolean, word: String, L: Letter): CheckResult {
        val cs = Alphabet.spelled(word, L)
        val hits = ArrayList<IntRange>()
        val text = StringBuilder()
        for (c in cs) {
            if (c.hit) hits += text.length until text.length + c.text.length
            text.append(c.text)
        }
        return CheckResult(ok, text.toString(), solutionIsArabic = true, solutionHits = hits)
    }
}
