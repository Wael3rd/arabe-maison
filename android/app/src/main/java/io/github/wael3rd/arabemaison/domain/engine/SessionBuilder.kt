package io.github.wael3rd.arabemaison.domain.engine

import io.github.wael3rd.arabemaison.content.Content
import io.github.wael3rd.arabemaison.content.DialogueLine
import io.github.wael3rd.arabemaison.content.Word
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.Settings
import io.github.wael3rd.arabemaison.domain.text.ArabicText.arLetters
import io.github.wael3rd.arabemaison.domain.text.ArabicText.normAr
import io.github.wael3rd.arabemaison.domain.text.ArabicText.normFr
import io.github.wael3rd.arabemaison.domain.text.ArabicText.tokensAr
import io.github.wael3rd.arabemaison.domain.text.ArabicText.tokensFr
import kotlin.random.Random

/**
 * Génération des séances (js/engine.js buildSession). Le hasard est injecté : à graine égale, séance égale.
 * [micAvailable] : reconnaissance vocale disponible et pas mise en pause (« je ne peux pas parler »).
 *
 * Ajouts par rapport à la PWA : mots faibles déjà vus en tête des étapes LEARN / DIALOGUE / TN
 * (au plus 2), et séance « mots ratés » ([mistakes]).
 */
class SessionBuilder(private val random: Random = Random.Default) {

    fun forNode(node: PathNode, content: Content, profile: Profile, settings: Settings, micAvailable: Boolean): List<Exercise> =
        Maker(content, profile, micAvailable).node(node)

    /** Entraînement : mots les plus faibles du [pool]. */
    fun practice(pool: List<Word>, content: Content, profile: Profile, settings: Settings, micAvailable: Boolean): List<Exercise> {
        val m = Maker(content, profile, micAvailable)
        return m.practiceOn(m.weak(pool).take(8), pool)
    }

    /**
     * Séance sur les mots ratés : force <= 1 et au moins un essai, les plus récemment ratés d'abord.
     * Vide s'il y en a moins de 3.
     */
    fun mistakes(content: Content, profile: Profile, settings: Settings, micAvailable: Boolean): List<Exercise> {
        val m = Maker(content, profile, micAvailable)
        val missed = content.allWords.filter { val s = ProfileOps.word(profile, it.id); s.n >= 1 && s.s <= 1 }
            .sortedByDescending { ProfileOps.word(profile, it.id).t }
        if (missed.size < 3) return emptyList()
        return m.practiceOn(missed.take(8), missed)
    }

    // ---------- hasard ----------
    private fun <T> shuffle(a: List<T>): List<T> {
        val l = a.toMutableList()
        for (i in l.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val t = l[i]; l[i] = l[j]; l[j] = t
        }
        return l
    }
    private fun <T> pick(a: List<T>): T = a[random.nextInt(a.size)]
    private fun <T> sample(a: List<T>, n: Int): List<T> = shuffle(a).take(maxOf(0, n))

    private inner class Maker(val content: Content, val profile: Profile, val mic: Boolean) {
        private val allWords get() = content.allWords
        private fun stat(w: Word) = ProfileOps.word(profile, w.id)

        fun weak(ws: List<Word>): List<Word> = ws.sortedWith(compareBy<Word>({ stat(it).s }, { stat(it).t }))

        private fun single(w: Word) = w.ar.isNotEmpty() && !w.ar.trim().any { it.isWhitespace() || it == '/' } &&
            !w.ar.startsWith("ـ") && !w.ar.contains("...")

        private fun norm(key: String, v: String) = if (key == "ar" || key == "tn") normAr(v) else normFr(v)
        private fun get(w: Word, key: String) = when (key) {
            "ar" -> w.ar; "fr" -> w.fr; "lat" -> w.lat; "tnLat" -> w.tnLat; else -> w.tn
        }

        private fun distract(w: Word, pool: List<Word>, key: String, n: Int): List<Word> {
            val seen = hashSetOf(norm(key, get(w, key)))
            val out = ArrayList<Word>()
            for (x in shuffle(pool)) {
                if (get(x, key).isEmpty()) continue
                val k = norm(key, get(x, key))
                if (!seen.add(k)) continue
                out += x
                if (out.size >= n) break
            }
            return out
        }

        fun widen(pool: List<Word>, min: Int = 6): List<Word> {
            if (pool.size >= min) return pool
            return pool + sample(allWords.filter { x -> pool.none { it === x } }, min - pool.size)
        }

        // ---------- fabricants ----------
        fun intro(w: Word): Exercise = Exercise.Intro(w)

        fun pickAr(w: Word, pool: List<Word>): Exercise {
            val ds = distract(w, pool, "ar", 3)
            val opts = shuffle(listOf(w) + ds)
            val pic = opts.all { it.emoji.isNotEmpty() } && opts.map { it.emoji }.toSet().size == opts.size
            val first3 = opts.take(3)
            val shown = if (pic) opts else if (first3.contains(w)) first3 else shuffle(listOf(w) + ds.take(2))
            return Exercise.PickAr(w, shown, pic)
        }
        fun pickFr(w: Word, pool: List<Word>): Exercise = Exercise.PickFr(w, shuffle(listOf(w) + distract(w, pool, "fr", 3)))
        fun listen(w: Word, pool: List<Word>): Exercise = Exercise.Listen(w, shuffle(listOf(w) + distract(w, pool, "ar", 3)))
        fun read(w: Word, pool: List<Word>): Exercise = Exercise.Read(w, shuffle(listOf(w) + distract(w, pool, "lat", 3)))
        fun tn2std(w: Word, pool: List<Word>): Exercise? =
            if (w.tnLat.isEmpty()) null else Exercise.Tn2Std(w, shuffle(listOf(w) + distract(w, pool.filter { it.tnLat.isNotEmpty() }, "ar", 3)))
        fun std2tn(w: Word, pool: List<Word>): Exercise? =
            if (w.tnLat.isEmpty()) null else Exercise.Std2Tn(w, shuffle(listOf(w) + distract(w, pool.filter { it.tnLat.isNotEmpty() }, "tnLat", 3)))
        fun match(ws: List<Word>): Exercise? = if (ws.size >= 3) Exercise.Match(ws.take(5), tn = false) else null
        fun matchTn(all: List<Word>): Exercise? {
            val ws = all.filter { it.tnLat.isNotEmpty() }
            return if (ws.size >= 3) Exercise.Match(ws.take(5), tn = true) else null
        }
        fun spell(w: Word, pool: List<Word>): Exercise? {
            if (!single(w)) return null
            val letters = arLetters(w.ar.replace(Regex("[؟?!.]"), "").trim())
            if (letters.size < 2 || letters.size > 8) return null
            val extra = shuffle(pool.filter { it !== w && single(it) }.flatMap { arLetters(it.ar) })
                .filter { it !in letters }.take(if (letters.size > 5) 2 else 3)
            return Exercise.Spell(w, letters, shuffle(letters + extra))
        }
        /** Pas de micro sur un morceau de mot (ـي) ni sur un mot trop court pour être reconnu seul. */
        fun speakWord(w: Word): Exercise? =
            if (mic && !w.ar.trimStart().startsWith("ـ") && normAr(w.ar).filter { !it.isWhitespace() }.length >= 2)
                Exercise.Speak(SpeakTarget(w.id, w.ar, w.lat), w) else null
        fun speakLine(ar: String): Exercise? =
            if (mic && !ar.trimStart().startsWith("ـ") && normAr(ar).filter { !it.isWhitespace() }.length >= 2)
                Exercise.Speak(SpeakTarget(null, ar), null) else null

        private fun othersAr(line: DialogueLine, lines: List<DialogueLine>, ans: List<String>) =
            lines.filter { it !== line }.flatMap { tokensAr(it.ar) }.distinct().filter { t -> ans.none { normAr(it) == normAr(t) } }

        fun buildAr(line: DialogueLine, lines: List<DialogueLine>, listen: Boolean = false): Exercise {
            val ans = tokensAr(line.ar)
            val other = othersAr(line, lines, ans)
            return Exercise.BuildAr(line, ans, shuffle(ans + sample(other, if (ans.size > 6) 2 else 3)), listen)
        }
        fun listenBuild(line: DialogueLine, lines: List<DialogueLine>): Exercise = buildAr(line, lines, listen = true)
        fun buildFr(line: DialogueLine, lines: List<DialogueLine>): Exercise {
            val ans = tokensFr(line.fr)
            val other = lines.filter { it !== line }.flatMap { tokensFr(it.fr) }.distinct().filter { t -> ans.none { normFr(it) == normFr(t) } }
            return Exercise.BuildFr(line, ans, shuffle(ans + sample(other, 3)))
        }
        fun fill(line: DialogueLine, lines: List<DialogueLine>): Exercise? {
            val toks = tokensAr(line.ar)
            val idx = shuffle(toks.indices.filter { normAr(toks[it]).length >= 3 }).firstOrNull() ?: return null
            val other = lines.filter { it !== line }.flatMap { tokensAr(it.ar) }.distinctBy { normAr(it) }
                .filter { normAr(it) != normAr(toks[idx]) && normAr(it).length >= 2 }
            if (other.size < 2) return null
            return Exercise.Fill(line, toks, idx, shuffle(listOf(toks[idx]) + sample(other, 2)))
        }
        fun tnLine(line: DialogueLine, lines: List<DialogueLine>): Exercise? {
            if (line.tnLat.isEmpty()) return null
            val others = shuffle(lines.filter { it !== line && it.fr != line.fr }).take(2)
            if (others.size < 2) return null
            return Exercise.TnLine(line, shuffle(listOf(line) + others))
        }

        private fun tryAll(vararg fs: () -> Exercise?): Exercise? {
            for (f in fs) f()?.let { return it }
            return null
        }


        // ---------- séances ----------
        fun practiceOn(words: List<Word>, rawPool: List<Word>): List<Exercise> {
            val out = ArrayList<Exercise>()
            val pool = widen(rawPool)
            match(shuffle(words).take(5))?.let(out::add)
            val kinds: List<(Word, List<Word>) -> Exercise?> = listOf(::listen, ::spell, ::pickFr, ::tn2std, ::read, ::pickAr)
            words.forEachIndexed { i, w -> tryAll({ kinds[i % 6](w, pool) }, { pickFr(w, pool) })?.let(out::add) }
            if (words.isNotEmpty()) speakWord(pick(words))?.let(out::add)
            return out
        }

        /** Au plus 2 exercices sur les mots les plus faibles déjà vus (force <= 2, au moins un essai). */
        private fun weakReview(exclude: List<Word>): List<Exercise> {
            val seen = SessionBuilder.practicePool(content, profile)
                .filter { w -> val s = stat(w); s.s <= 2 && s.n >= 1 && exclude.none { it.id == w.id } }
            if (seen.isEmpty()) return emptyList()
            val pool = widen(SessionBuilder.practicePool(content, profile))
            return weak(seen).take(2).mapIndexedNotNull { i, w ->
                tryAll({ if (i == 0) pickFr(w, pool) else listen(w, pool) }, { pickFr(w, pool) })
            }
        }

        fun node(nd: PathNode): List<Exercise> {
            val unit = nd.unit
            val out = ArrayList<Exercise>()
            fun push(e: Exercise?) { if (e != null) out += e }
            when (nd.type) {
                NodeType.LEARN -> {
                    out += weakReview(nd.words)
                    val pool = widen(unit.vocab)
                    val news = nd.words
                    val olds = nd.before
                    news.forEach { w ->
                        push(intro(w))
                        push(if (random.nextBoolean()) pickAr(w, pool) else pickFr(w, pool))
                    }
                    push(match(shuffle(news + sample(olds, maxOf(0, 5 - news.size)))))
                    val kinds: List<(Word, List<Word>) -> Exercise?> = listOf(::listen, ::read, ::spell, ::tn2std)
                    shuffle(news).forEachIndexed { i, w -> push(tryAll({ kinds[i % 4](w, pool) }, { listen(w, pool) })) }
                    val oldKinds: List<(Word, List<Word>) -> Exercise?> = listOf(::pickFr, ::listen, ::spell)
                    sample(olds, 2).forEach { w -> push(pick(oldKinds)(w, pool) ?: pickFr(w, pool)) }
                    if (news.isNotEmpty()) push(speakWord(pick(news)))
                }
                NodeType.TN -> {
                    out += weakReview(emptyList())
                    val tnw = unit.vocab.filter { it.tnLat.isNotEmpty() }
                    val pool = widen(tnw)
                    push(matchTn(shuffle(tnw)))
                    sample(tnw, 6).forEachIndexed { i, w -> push(if (i % 2 == 1) std2tn(w, pool) else tn2std(w, pool)) }
                    val lines = unit.dialogue
                    sample(lines, 2).forEach { push(tnLine(it, lines)) }
                    push(matchTn(sample(tnw, 5)))
                }
                NodeType.DIALOGUE -> {
                    out += weakReview(emptyList())
                    val lines = nd.lines
                    val all = unit.dialogue
                    lines.forEachIndexed { i, l ->
                        push(when (i % 3) { 0 -> buildAr(l, all); 1 -> listenBuild(l, all); else -> buildFr(l, all) })
                    }
                    sample(lines, 2).forEach { push(fill(it, all)) }
                    sample(lines, 2).forEach { push(tnLine(it, all)) }
                    if (lines.isNotEmpty()) {
                        val short = lines.filter { tokensAr(it.ar).size <= 5 }
                        push(speakLine(pick(short.ifEmpty { lines }).ar))
                    }
                }
                NodeType.REVIEW -> {
                    val src = if (nd.global) allWords else unit.vocab
                    val words = if (nd.global) sample(src, 12) else weak(src).take(10)
                    val pool = widen(src)
                    push(match(sample(words, 5)))
                    val kinds: List<(Word, List<Word>) -> Exercise?> = listOf(::listen, ::spell, ::std2tn, ::pickAr, ::read, ::tn2std)
                    words.forEachIndexed { i, w -> push(tryAll({ kinds[i % 6](w, pool) }, { pickFr(w, pool) })) }
                    val lines = if (nd.global) content.units.flatMap { it.dialogue } else unit.dialogue
                    if (lines.size > 2) sample(lines, 2).forEachIndexed { i, l -> push(if (i == 1) listenBuild(l, lines) else buildAr(l, lines)) }
                    push(matchTn(sample(words, 5)))
                    if (words.isNotEmpty()) push(speakWord(pick(words)))
                }
                NodeType.DEFI, NodeType.CHECKLIST -> Unit
            }
            return out
        }
    }

    companion object {
        /** Mots vus (étapes « Nouveaux mots » réussies), ou ceux de l'unité 1 s'il y en a moins de 4. */
        fun practicePool(content: Content, profile: Profile): List<Word> {
            val seen = PathEngine.allNodes(content).filter { it.type == NodeType.LEARN && profile.done.containsKey(it.id) }.flatMap { it.words }
            return if (seen.size >= 4) seen else content.units.firstOrNull()?.vocab.orEmpty()
        }
    }
}
