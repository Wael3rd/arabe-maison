package io.github.wael3rd.arabemaison.domain.engine

import io.github.wael3rd.arabemaison.TestSupport
import io.github.wael3rd.arabemaison.domain.model.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CheckerTest {
    private val content = TestSupport.content
    private val nodes = PathEngine.allNodes(content).filter { it.type != NodeType.DEFI && it.type != NodeType.CHECKLIST }
    private val all: List<Exercise> = nodes.flatMap { nd ->
        listOf(1, 2).flatMap { SessionBuilder(Random(it)).forNode(nd, content, TestSupport.profile(), Settings(), true) }
    }

    private fun right(ex: Exercise): Answer = when (ex) {
        is Exercise.PickAr -> Answer.Choice(ex.opts.indexOf(ex.w))
        is Exercise.PickFr -> Answer.Choice(ex.opts.indexOf(ex.w))
        is Exercise.Listen -> Answer.Choice(ex.opts.indexOf(ex.w))
        is Exercise.Read -> Answer.Choice(ex.opts.indexOf(ex.w))
        is Exercise.Tn2Std -> Answer.Choice(ex.opts.indexOf(ex.w))
        is Exercise.Std2Tn -> Answer.Choice(ex.opts.indexOf(ex.w))
        is Exercise.TnLine -> Answer.Choice(ex.opts.indexOfFirst { it === ex.line })
        is Exercise.Fill -> Answer.Choice(ex.opts.indexOf(ex.toks[ex.idx]))
        is Exercise.Spell -> Answer.Tiles(spelling(ex.letters, ex.bank))
        is Exercise.BuildAr -> Answer.Tiles(spelling(ex.ans, ex.bank))
        is Exercise.BuildFr -> Answer.Tiles(spelling(ex.ans, ex.bank))
        is Exercise.Speak -> Answer.Spoken(true)
        is Exercise.Match, is Exercise.Intro -> Answer.Seen
        is Exercise.Abc -> error("pas d'alphabet dans le parcours")
    }

    private fun spelling(want: List<String>, bank: List<String>): List<Int> {
        val used = mutableSetOf<Int>()
        return want.map { t -> bank.indices.first { it !in used && bank[it] == t }.also(used::add) }
    }

    private fun wrongChoice(opts: List<*>, rightIdx: Int) = Answer.Choice((rightIdx + 1) % opts.size)

    @Test fun bonnesReponsesAcceptees() {
        var n = 0
        for (ex in all) { assertTrue(ex::class.simpleName, Checker.check(ex, right(ex)).ok); n++ }
        assertTrue(n > 1000)
    }

    @Test fun mauvaisesReponsesRefuseesAvecLaSolution() {
        val seen = mutableSetOf<String>()
        for (ex in all) {
            val r = right(ex)
            val bad: Answer = when (ex) {
                is Exercise.Intro, is Exercise.Match, is Exercise.Abc -> continue
                is Exercise.Speak -> Answer.Spoken(false)
                is Exercise.Spell, is Exercise.BuildAr, is Exercise.BuildFr -> Answer.Tiles((r as Answer.Tiles).indices.dropLast(1))
                is Exercise.PickAr -> wrongChoice(ex.opts, (r as Answer.Choice).index)
                is Exercise.PickFr -> wrongChoice(ex.opts, (r as Answer.Choice).index)
                is Exercise.Listen -> wrongChoice(ex.opts, (r as Answer.Choice).index)
                is Exercise.Read -> wrongChoice(ex.opts, (r as Answer.Choice).index)
                is Exercise.Tn2Std -> wrongChoice(ex.opts, (r as Answer.Choice).index)
                is Exercise.Std2Tn -> wrongChoice(ex.opts, (r as Answer.Choice).index)
                is Exercise.TnLine -> wrongChoice(ex.opts, (r as Answer.Choice).index)
                is Exercise.Fill -> wrongChoice(ex.opts, (r as Answer.Choice).index)
            }
            val res = Checker.check(ex, bad)
            assertFalse("${ex::class.simpleName} : mauvaise réponse acceptée", res.ok)
            assertTrue(ex::class.simpleName, res.solution.isNotEmpty())
            assertFalse(res.silent)
            assertEquals(ex is Exercise.Speak, res.noHeart)
            seen += ex::class.simpleName!!
        }
        assertEquals(setOf("PickAr", "PickFr", "Listen", "Read", "Tn2Std", "Std2Tn", "TnLine", "Fill", "Spell", "BuildAr", "BuildFr", "Speak"), seen)
    }

    @Test fun solutionsSuiventLaPwa() {
        val w = content.units[0].vocab.first { it.tnLat.isNotEmpty() }
        val others = content.units[0].vocab.filter { it != w }.take(2)
        fun bad(ex: Exercise) = Checker.check(ex, Answer.Choice(1))
        // la bonne réponse est en position 0, la réponse 1 est fausse
        val pickFr = bad(Exercise.PickFr(w, listOf(w) + others))
        assertEquals(w.fr, pickFr.solution); assertFalse(pickFr.solutionIsArabic)
        val read = bad(Exercise.Read(w, listOf(w) + others))
        assertEquals(w.lat, read.solution); assertFalse(read.solutionIsArabic)
        val std2tn = bad(Exercise.Std2Tn(w, listOf(w) + others))
        assertEquals("🇹🇳 " + w.tnLat, std2tn.solution); assertFalse(std2tn.solutionIsArabic)
        val pickAr = bad(Exercise.PickAr(w, listOf(w) + others, pic = false))
        assertEquals(w.ar, pickAr.solution); assertTrue(pickAr.solutionIsArabic)
        val tn2std = bad(Exercise.Tn2Std(w, listOf(w) + others))
        assertEquals(w.ar, tn2std.solution); assertTrue(tn2std.solutionIsArabic)
        val lines = content.units[0].dialogue
        val tnLine = bad(Exercise.TnLine(lines[0], listOf(lines[0], lines[1], lines[2])))
        assertEquals(lines[0].fr, tnLine.solution); assertFalse(tnLine.solutionIsArabic)
    }

    @Test fun introEtMatchSontSilencieux() {
        val w = content.units[0].vocab[0]
        val i = Checker.check(Exercise.Intro(w), Answer.Seen)
        assertTrue(i.ok && i.silent)
        val m = Checker.check(Exercise.Match(content.units[0].vocab.take(4), tn = false), Answer.Seen)
        assertTrue(m.ok && m.silent)
    }

    @Test fun micEchecSansPerteDeCoeur() {
        val ex = all.filterIsInstance<Exercise.Speak>().first()
        val r = Checker.check(ex, Answer.Spoken(false))
        assertFalse(r.ok); assertTrue(r.noHeart); assertTrue(r.solutionIsArabic); assertEquals(ex.target.ar, r.solution)
        assertTrue(Checker.check(ex, Answer.Spoken(true)).ok)
    }

    @Test fun tuilesToleranteAuxVoyellesPourLArabeMaisPasLOrdre() {
        val line = content.units.last().dialogue.first { it.ar.split(' ').size >= 3 }
        val ans = io.github.wael3rd.arabemaison.domain.text.ArabicText.tokensAr(line.ar)
        val ex = Exercise.BuildAr(line, ans, ans.reversed(), listen = false)
        assertFalse(Checker.check(ex, Answer.Tiles(ans.indices.toList())).ok)           // ordre inversé dans la banque
        assertTrue(Checker.check(ex, Answer.Tiles(ans.indices.reversed().toList())).ok)
        assertFalse(Checker.check(ex, Answer.Tiles(listOf(99))).ok)
        assertFalse(Checker.check(ex, Answer.Choice(0)).ok)
    }
}
