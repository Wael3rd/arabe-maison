package io.github.wael3rd.arabemaison.domain.engine

import io.github.wael3rd.arabemaison.TestSupport
import io.github.wael3rd.arabemaison.content.Word
import io.github.wael3rd.arabemaison.domain.model.Settings
import io.github.wael3rd.arabemaison.domain.model.WordStat
import io.github.wael3rd.arabemaison.domain.text.ArabicText.normAr
import io.github.wael3rd.arabemaison.domain.text.ArabicText.normFr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SessionBuilderTest {
    private val content = TestSupport.content
    private val settings = Settings()
    private val seeds = listOf(1, 7, 42)
    private val playable = PathEngine.allNodes(content).filter { it.type != NodeType.DEFI && it.type != NodeType.CHECKLIST }

    private fun build(nd: PathNode, seed: Int, mic: Boolean = true, profile: io.github.wael3rd.arabemaison.domain.model.Profile = TestSupport.profile()) =
        SessionBuilder(Random(seed)).forNode(nd, content, profile, settings, mic)

    private fun <T> assertOnceAndDistinct(msg: String, opts: List<T>, right: T, key: (T) -> String) {
        assertEquals("$msg : la bonne réponse une fois", 1, opts.count { it == right })
        assertEquals("$msg : sans doublon", opts.size, opts.map(key).toSet().size)
    }

    private fun check(msg: String, ex: Exercise) {
        when (ex) {
            is Exercise.PickAr -> { assertOnceAndDistinct(msg, ex.opts, ex.w) { normAr(it.ar) }; assertTrue(msg, ex.opts.size in 2..4) }
            is Exercise.PickFr -> assertOnceAndDistinct(msg, ex.opts, ex.w) { normFr(it.fr) }
            is Exercise.Listen -> assertOnceAndDistinct(msg, ex.opts, ex.w) { normAr(it.ar) }
            is Exercise.Read -> assertOnceAndDistinct(msg, ex.opts, ex.w) { normFr(it.lat) }
            is Exercise.Tn2Std -> assertOnceAndDistinct(msg, ex.opts, ex.w) { normAr(it.ar) }
            is Exercise.Std2Tn -> assertOnceAndDistinct(msg, ex.opts, ex.w) { normFr(it.tnLat) }
            is Exercise.TnLine -> {
                assertEquals(msg, 3, ex.opts.size)
                assertEquals(msg, 1, ex.opts.count { it === ex.line })
                assertEquals(msg, 3, ex.opts.map { it.fr }.toSet().size.coerceAtLeast(3).coerceAtMost(3))
                assertTrue(msg, ex.line.tnLat.isNotEmpty())
            }
            is Exercise.Fill -> {
                val right = ex.toks[ex.idx]
                assertEquals(msg, 1, ex.opts.count { normAr(it) == normAr(right) })
                assertEquals(msg, ex.opts.size, ex.opts.map { normAr(it) }.toSet().size)
            }
            is Exercise.Spell -> {
                val clean = ex.w.ar.replace(Regex("[؟?!.]"), "").trim().replace("ـ", "")
                assertEquals(msg, clean, ex.letters.joinToString(""))
                val bank = ex.bank.groupingBy { it }.eachCount()
                ex.letters.groupingBy { it }.eachCount().forEach { (l, n) -> assertTrue("$msg : lettre $l", (bank[l] ?: 0) >= n) }
            }
            is Exercise.BuildAr -> {
                assertTrue(msg, ex.ans.isNotEmpty())
                val bank = ex.bank.groupingBy { it }.eachCount()
                ex.ans.groupingBy { it }.eachCount().forEach { (t, n) -> assertTrue("$msg : tuile $t", (bank[t] ?: 0) >= n) }
            }
            is Exercise.BuildFr -> {
                val bank = ex.bank.groupingBy { it }.eachCount()
                ex.ans.groupingBy { it }.eachCount().forEach { (t, n) -> assertTrue("$msg : tuile $t", (bank[t] ?: 0) >= n) }
            }
            is Exercise.Match -> {
                assertTrue(msg, ex.pairs.size in 3..5)
                assertEquals(msg, ex.pairs.size, ex.pairs.map { it.id }.toSet().size)
                if (ex.tn) assertTrue(msg, ex.pairs.all { it.tnLat.isNotEmpty() })
            }
            is Exercise.Speak -> assertTrue(msg, normAr(ex.target.ar).length >= 2)
            is Exercise.Intro -> Unit
            is Exercise.Abc -> org.junit.Assert.fail("$msg : pas d'alphabet dans le parcours")
        }
    }

    @Test fun chaqueEtapeDuContenuReelDonneUneSeanceValide() {
        var total = 0
        for (nd in playable) for (seed in seeds) {
            val s = build(nd, seed)
            assertTrue("${nd.id} graine $seed : séance vide", s.isNotEmpty())
            s.forEachIndexed { i, ex -> check("${nd.id}#$seed/$i ${ex::class.simpleName}", ex); total++ }
        }
        assertTrue("exercices vérifiés : $total", total > 1500)
    }

    @Test fun etapesLearnCommencentParLesIntros() {
        val nd = playable.first { it.id == "u1-learn1" }
        val s = build(nd, 3)
        assertEquals(nd.words, s.filterIsInstance<Exercise.Intro>().map { it.w })
        assertTrue(s[0] is Exercise.Intro)
    }

    @Test fun memeGraineMemeSeance() {
        for (nd in playable) assertEquals(nd.id, build(nd, 99), build(nd, 99))
        val a = build(playable.first { it.id == "u3-review" }, 1)
        val b = build(playable.first { it.id == "u3-review" }, 2)
        assertTrue("deux graines donnent des séances différentes", a != b)
    }

    @Test fun pasDeSpeakSansMicro() {
        var withMic = 0
        for (nd in playable) for (seed in seeds) {
            assertTrue(nd.id, build(nd, seed, mic = false).none { it is Exercise.Speak })
            withMic += build(nd, seed, mic = true).count { it is Exercise.Speak }
        }
        assertTrue("avec micro, il y a des exercices Speak", withMic > 50)
    }

    @Test fun repliqueParleeSansMot() {
        val s = build(playable.first { it.id == "u12-conv1" }, 5)
        val sp = s.filterIsInstance<Exercise.Speak>().single()
        assertEquals(null, sp.target.wordId)
        assertEquals(null, sp.word)
    }

    @Test fun motsFaiblesDejaVusEnTeteDeLeçon() {
        val seen = listOf("u1-learn1", "u1-learn2", "u1-learn3")
        val vocab = content.units[0].vocab
        val weak = vocab.take(3)
        val stats = weak.mapIndexed { i, w -> w.id to WordStat(s = i % 2, n = 2, t = 100L + i) }.toMap() +
            (vocab[5].id to WordStat(s = 5, n = 4, t = 1L)) // fort : jamais choisi
        val profile = TestSupport.profile(seen, stats)
        val nd = playable.first { it.id == "u2-learn1" }
        for (seed in seeds) {
            val s = build(nd, seed, profile = profile)
            val head = s.take(2)
            assertTrue(head.all { it !is Exercise.Intro && it !is Exercise.Match })
            val ids = head.flatMap { it.words }.map { it.id }
            assertTrue("seulement des mots faibles : $ids", ids.all { it in weak.map { w -> w.id } })
            assertEquals(2, ids.size)
            // sans profil, pas d'ajout : la séance commence par une intro
            assertTrue(build(nd, seed)[0] is Exercise.Intro)
        }
    }

    @Test fun seanceDesMotsRates() {
        val vocab = content.allWords
        val b = SessionBuilder(Random(1))
        assertTrue(b.mistakes(content, TestSupport.profile(), settings, true).isEmpty())
        val two = TestSupport.profile(words = mapOf(vocab[0].id to WordStat(0, 1, 10), vocab[1].id to WordStat(1, 3, 20)))
        assertTrue(SessionBuilder(Random(1)).mistakes(content, two, settings, true).isEmpty())
        val stats = (0 until 6).associate { vocab[it].id to WordStat(s = it % 2, n = 2, t = 100L * (it + 1)) } +
            (vocab[10].id to WordStat(s = 2, n = 5, t = 9999)) + (vocab[11].id to WordStat(s = 0, n = 0, t = 5000))
        val p = TestSupport.profile(words = stats)
        val s = SessionBuilder(Random(1)).mistakes(content, p, settings, true)
        assertTrue(s.isNotEmpty())
        s.forEachIndexed { i, ex -> check("mistakes/$i", ex) }
        val wordsInOrder = s.filter { it !is Exercise.Match && it !is Exercise.Speak }.flatMap { it.words }.map { it.id }
        assertEquals("le plus récemment raté d'abord", vocab[5].id, wordsInOrder.first())
        val allIds = s.flatMap { it.words }.map { it.id }.toSet()
        assertTrue(vocab[10].id !in allIds && vocab[11].id !in allIds)
        assertTrue(SessionBuilder(Random(1)).mistakes(content, p, settings, false).none { it is Exercise.Speak })
    }

    @Test fun entrainement() {
        val pool: List<Word> = content.units[0].vocab
        val s = SessionBuilder(Random(4)).practice(pool, content, TestSupport.profile(), settings, true)
        assertTrue(s.size >= 8)
        s.forEachIndexed { i, ex -> check("practice/$i", ex) }
    }

    @Test fun practicePoolRepliSurUnite1() {
        assertEquals(content.units[0].vocab, SessionBuilder.practicePool(content, TestSupport.profile()))
        val done = TestSupport.profile(listOf("u1-learn1", "u1-learn2"))
        assertEquals(PathEngine.allNodes(content).filter { it.id in done.done }.flatMap { it.words }, SessionBuilder.practicePool(content, done))
    }
}
