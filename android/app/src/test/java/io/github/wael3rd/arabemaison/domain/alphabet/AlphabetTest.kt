package io.github.wael3rd.arabemaison.domain.alphabet

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import io.github.wael3rd.arabemaison.TestSupport
import io.github.wael3rd.arabemaison.domain.engine.Answer
import io.github.wael3rd.arabemaison.domain.model.DoneMark
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.WordStat
import org.junit.Test
import kotlin.random.Random

class AlphabetTest {

    /** Identifiants de progression de la version web (js/alphabet-data.js) : partagés dans le compte, jamais renommés. */
    private val webIds = mapOf(
        "ا" to "ab:alif", "ب" to "ab:ba", "ت" to "ab:ta", "ث" to "ab:tha", "ج" to "ab:jim", "ح" to "ab:7a", "خ" to "ab:kha",
        "د" to "ab:dal", "ذ" to "ab:dhal", "ر" to "ab:ra", "ز" to "ab:zay", "س" to "ab:sin", "ش" to "ab:chin", "ص" to "ab:sad",
        "ض" to "ab:dad", "ط" to "ab:tta", "ظ" to "ab:dha", "ع" to "ab:3ayn", "غ" to "ab:ghayn", "ف" to "ab:fa", "ق" to "ab:9af",
        "ك" to "ab:kaf", "ل" to "ab:lam", "م" to "ab:mim", "ن" to "ab:noun", "ه" to "ab:ha", "و" to "ab:waw", "ي" to "ab:ya",
        "ة" to "ab:tamarbouta", "ء" to "ab:hamza", "لا" to "ab:lamalif",
    )

    @Test fun `31 entrees, 28 lettres de base, identifiants uniques et egaux a ceux du web`() {
        assertThat(Alphabet.LETTERS).hasSize(31)
        assertThat(Alphabet.CORE).hasSize(28)
        assertThat(Alphabet.BONUS.map { it.l }).containsExactly("ة", "ء", "لا").inOrder()
        val ids = Alphabet.LETTERS.map { it.id }
        assertThat(ids.toSet()).hasSize(31)
        assertThat(Alphabet.LETTERS.associate { it.l to it.id }).isEqualTo(webIds)
        ids.forEach { assertThat(it).matches("ab:[a-z0-9]+") }
    }

    @Test fun `les paquets de la recitation reprennent les 28 lettres dans l'ordre`() {
        assertThat(Alphabet.GROUPS).hasSize(7)
        assertThat(Alphabet.GROUPS.joinToString("")).isEqualTo(Alphabet.CORE.joinToString("") { it.l })
        assertThat(Alphabet.GROUPS.maxOf { it.length }).isAtMost(5)
    }

    @Test fun `noms courts sans hamza finale`() {
        for (L in Alphabet.CORE) assertWithMessage(L.nameLat).that(L.name).doesNotMatch(".*(ء|اء)$")
        assertThat(Alphabet.byL.getValue("ب").name).isEqualTo("بَا")
        assertThat(Alphabet.byL.getValue("ر").name).isEqualTo("رَا")
    }

    @Test fun `chaque mot exemple contient sa lettre`() {
        fun plain(s: String) = s.replace(Regex("[\\u064B-\\u065F\\u0670]"), "").replace(Regex("[أإآ]"), "ا")
        for (L in Alphabet.LETTERS) assertWithMessage("${L.nameLat} : ${L.word}").that(plain(L.word)).contains(L.l)
    }

    @Test fun `neuf etapes, identifiants ab-etape1 a ab-etape9, lettres de chaque etape`() {
        assertThat(Alphabet.ETAPES.map { it.id }).isEqualTo((1..9).map { "ab:etape$it" })
        assertThat(Alphabet.ETAPES[0].letters.map { it.l }).containsExactly("ا", "ب", "ت", "ث").inOrder()
        assertThat(Alphabet.ETAPES[7].letters.map { it.l }).containsExactly("م", "ه", "ة", "ء", "لا").inOrder()
        assertThat(Alphabet.ETAPES[8].final).isTrue()
        // Toutes les lettres de base sont vues avant le grand défi.
        assertThat(Alphabet.seenUpTo(7).filter { !it.extra }.toSet()).isEqualTo(Alphabet.CORE.toSet())
    }

    @Test fun `formes avec ZWJ - 4 pour une lettre qui s'attache, 2 sinon`() {
        val z = Alphabet.ZWJ
        assertThat(Alphabet.forms(Alphabet.byL.getValue("ب")).map { it.second }).containsExactly("ب", "ب$z", "${z}ب$z", "${z}ب").inOrder()
        assertThat(Alphabet.forms(Alphabet.byL.getValue("د")).map { it.second }).containsExactly("د", "${z}د").inOrder()
        assertThat(Alphabet.forms(Alphabet.byL.getValue("ء"))).hasSize(1)
    }

    @Test fun `mot decoupe en lettres, liaisons gardees, lettre cible reperee`() {
        val z = Alphabet.ZWJ
        val ba = Alphabet.byL.getValue("ب")
        val cs = Alphabet.spelled("بَيْت", ba)
        assertThat(cs.map { it.raw }).containsExactly("بَ", "يْ", "ت").inOrder()
        assertThat(cs.map { it.text }).containsExactly("بَ$z", "${z}يْ$z", "${z}ت").inOrder()
        assertThat(cs.map { it.hit }).containsExactly(true, false, false).inOrder()
        // Après une lettre qui ne s'attache pas, pas de liaison.
        assertThat(Alphabet.spelled("دُبّ").map { it.text }).containsExactly("دُ", "بّ").inOrder()
        // أ compte pour ا.
        assertThat(Alphabet.same("أَ", Alphabet.byL.getValue("ا"))).isTrue()
    }

    @Test fun `constructeur d'etapes - au plus 22 exercices, presentations d'abord, types attendus`() {
        val p = Profile("p1")
        for (i in Alphabet.ETAPES.indices) for (seed in 1..12) {
            val E = Alphabet.ETAPES[i]
            val ex = AlphabetBuilder(Random(seed)).buildEtape(i, p)
            val msg = "étape ${i + 1}, graine $seed"
            assertWithMessage(msg).that(ex.size).isAtMost(AlphabetBuilder.MAX)
            assertWithMessage(msg).that(ex).isNotEmpty()
            if (E.final) {
                assertWithMessage(msg).that(ex).hasSize(20)
                assertWithMessage(msg).that(ex.map { it::class }.toSet())
                    .containsExactly(AbcEx.Hear::class, AbcEx.Name::class, AbcEx.Form::class, AbcEx.Word::class, AbcEx.Dots::class)
            } else {
                val fresh = if (E.review) E.letters.filter { L -> Alphabet.ETAPES.take(i).none { L in it.letters } } else E.letters
                // Une fiche par lettre nouvelle, en tête, chacune suivie d'un exercice sur sa lettre.
                assertWithMessage(msg).that(ex.filterIsInstance<AbcEx.Card>().map { it.letter }).isEqualTo(fresh)
                assertWithMessage(msg).that(ex.first()).isInstanceOf(AbcEx.Card::class.java)
                ex.forEachIndexed { k, q -> if (q is AbcEx.Card) assertWithMessage(msg).that(ex[k + 1].letter).isEqualTo(q.letter) }
                val lastCard = ex.indexOfLast { it is AbcEx.Card }
                assertWithMessage(msg).that(ex.drop(lastCard + 1).none { it is AbcEx.Card }).isTrue()
                // Au moins un tracé (sur une lettre de base de l'étape) et un « touche la lettre dans le mot ».
                assertWithMessage(msg).that(ex.filterIsInstance<AbcEx.Trace>()).isNotEmpty()
                ex.filterIsInstance<AbcEx.Trace>().forEach { assertThat(it.letter.extra).isFalse() }
                assertWithMessage(msg).that(ex.any { it is AbcEx.Find }).isTrue()
            }
            for (q in ex) {
                val opts = q.choices
                if (opts.isNotEmpty()) {
                    assertWithMessage("$msg ${q::class.simpleName}").that(opts).hasSize(4)
                    assertWithMessage("$msg : options distinctes").that(opts.toSet()).hasSize(4)
                    assertWithMessage("$msg : la bonne réponse une fois").that(opts.count { it == q.letter }).isEqualTo(1)
                    assertWithMessage("$msg : pas de signe bonus en distracteur").that(opts.filter { it != q.letter }.none { it.extra }).isTrue()
                }
                if (q is AbcEx.Find) assertWithMessage(msg).that(Alphabet.clusters(q.w.word).any { Alphabet.same(it, q.letter) }).isTrue()
            }
        }
    }

    @Test fun `revision - les lettres les plus fragiles reviennent en priorite`() {
        // Étape 3 : ا ب ت ث ن ي déjà vues ; ث et ن fragiles, les autres solides.
        val words = Alphabet.seenUpTo(1).associate { it.id to WordStat(s = if (it.l in "ثن") 0 else 5, n = 3, t = 1) }
        val ex = AlphabetBuilder(Random(3)).buildEtape(2, Profile("p1", words = words))
        val review = ex.filter { it.letter !in Alphabet.ETAPES[2].letters }.map { it.letter.l }.toSet()
        assertThat(review).containsAtLeast("ث", "ن")
    }

    @Test fun `verification - bonne reponse acceptee, mauvaise refusee avec la solution, trace sans coeur`() {
        val p = Profile("p1")
        for (i in Alphabet.ETAPES.indices) for (q in AlphabetBuilder(Random(i)).buildEtape(i, p)) {
            val right: Answer
            val wrong: Answer?
            when (q) {
                is AbcEx.Card -> { assertThat(AbcChecker.check(q, Answer.Seen).silent).isTrue(); continue }
                is AbcEx.Find -> {
                    val cs = Alphabet.clusters(q.w.word)
                    right = Answer.Choice(cs.indexOfFirst { Alphabet.same(it, q.letter) })
                    wrong = cs.indices.firstOrNull { !Alphabet.same(cs[it], q.letter) }?.let { Answer.Choice(it) }
                }
                is AbcEx.Trace -> { right = Answer.Traced(0.8f, 0.9f); wrong = Answer.Traced(0.2f, 0.9f) }
                else -> { right = Answer.Choice(q.choices.indexOf(q.letter)); wrong = Answer.Choice((q.choices.indexOf(q.letter) + 1) % 4) }
            }
            assertWithMessage(q.toString()).that(AbcChecker.check(q, right).ok).isTrue()
            if (wrong != null) {
                val r = AbcChecker.check(q, wrong)
                assertWithMessage(q.toString()).that(r.ok).isFalse()
                assertThat(r.solution).isNotEmpty()
                assertThat(r.noHeart).isEqualTo(q is AbcEx.Trace)
            }
        }
        // La solution de « par quelle lettre commence ce mot » montre la lettre en rouge.
        val ba = Alphabet.byL.getValue("ب")
        val sol = AbcChecker.check(AbcEx.Word(ba, listOf(ba)), Answer.Choice(5))
        assertThat(sol.solutionHits).hasSize(1)
        assertThat(sol.solution.substring(sol.solutionHits[0])).startsWith("بَ")
    }

    @Test fun `trace - couverture et precision comme dans la version web`() {
        val glyph = IntArray(100) { if (it < 40) 255 else 0 }
        val wide = IntArray(100) { if (it < 50) 255 else 0 }
        // Le tracé couvre 30 des 40 pixels de la lettre et déborde de 10 pixels hors de la lettre élargie.
        val ink = IntArray(100) { if (it in 10 until 40 || it in 60 until 70) 255 else 0 }
        val (cover, prec) = Alphabet.traceScore(glyph, wide, ink)
        assertThat(cover).isWithin(1e-6f).of(0.75f)
        assertThat(prec).isWithin(1e-6f).of(0.75f)
        assertThat(Alphabet.traceOk(cover, prec)).isTrue()
        assertThat(Alphabet.traceOk(0.49f, 1f)).isFalse()
        assertThat(Alphabet.traceOk(1f, 0.59f)).isFalse()
        assertThat(Alphabet.traceScore(glyph, wide, IntArray(100))).isEqualTo(0f to 0f)
    }

    @Test fun `recitation - ordre et rythme`() {
        assertThat(Alphabet.reciteOrder(Alphabet.GROUPS.indices.toList()).map { it.second }).isEqualTo(Alphabet.CORE)
        assertThat(Alphabet.reciteOrder(listOf(3)).map { it.second.l }).containsExactly("س", "ش", "ص", "ض").inOrder()
        assertThat(Alphabet.reciteOrder(listOf(6, 0)).map { it.first }.distinct()).containsExactly(6, 0).inOrder()
        // max(fin de la voix + 150 ms, début + 950 ms) ; 1 500 ms en lent.
        assertThat(Alphabet.afterLetterMs(300, slow = false)).isEqualTo(650)
        assertThat(Alphabet.afterLetterMs(900, slow = false)).isEqualTo(150)
        assertThat(Alphabet.afterLetterMs(300, slow = true)).isEqualTo(1200)
        // « Répète après moi » : longueur × 800 ms (1 100 en lent) + 700 ms.
        assertThat(Alphabet.echoMs(0, slow = false)).isEqualTo(4 * 800 + 700)
        assertThat(Alphabet.echoMs(6, slow = true)).isEqualTo(5 * 1100 + 700)
        assertThat(Alphabet.GROUP_GAP_MS).isEqualTo(450)
    }

    @Test fun `lire la progression ne cree aucune entree`() {
        val p = Profile("p1", words = mapOf("u1w1" to WordStat(3, 3, 1)))
        Alphabet.LETTERS.forEach { Alphabet.strength(p, it) }
        Alphabet.ETAPES.indices.forEach { Alphabet.etapeState(p, it, unlockAll = false) }
        Alphabet.known(p); Alphabet.nextEtape(p, false); Alphabet.flashLetters(p)
        Alphabet.ETAPES.indices.forEach { AlphabetBuilder(Random(it)).buildEtape(it, p) }
        assertThat(p.words.keys).containsExactly("u1w1")
        assertThat(p.done).isEmpty()
    }

    @Test fun `etapes - la suivante s'ouvre quand la precedente est faite, tout ouvert si tout debloquer`() {
        val none = Profile("p1")
        assertThat(Alphabet.ETAPES.indices.map { Alphabet.etapeState(none, it, false) })
            .isEqualTo(listOf(EtapeState.OPEN) + List(8) { EtapeState.LOCKED })
        assertThat(Alphabet.ETAPES.indices.map { Alphabet.etapeState(none, it, true) }.toSet()).containsExactly(EtapeState.OPEN)
        val one = Profile("p1", done = mapOf("ab:etape1" to DoneMark(1, 1)))
        assertThat(Alphabet.etapeState(one, 0, false)).isEqualTo(EtapeState.DONE)
        assertThat(Alphabet.etapeState(one, 1, false)).isEqualTo(EtapeState.OPEN)
        assertThat(Alphabet.etapeState(one, 2, false)).isEqualTo(EtapeState.LOCKED)
        assertThat(Alphabet.nextEtape(one, false)).isEqualTo(1)
        // Défi éclair : lettres des étapes réussies à la suite.
        assertThat(Alphabet.flashLetters(none).map { it.l }).containsExactly("ا", "ب", "ت", "ث").inOrder()
        assertThat(Alphabet.flashLetters(one).map { it.l }).containsExactly("ا", "ب", "ت", "ث").inOrder()
        val all = Profile("p1", done = Alphabet.ETAPES.associate { it.id to DoneMark(1, 1) })
        assertThat(Alphabet.flashLetters(all)).hasSize(28)
        assertThat(Alphabet.nextEtape(all, false)).isEqualTo(-1)
    }

    @Test fun `lettres bien connues - les 28 de base pour la jauge, bonus compris pour l'espace parent`() {
        val words = mapOf(
            "ab:ba" to WordStat(3, 3, 1), "ab:ta" to WordStat(2, 3, 1), "ab:hamza" to WordStat(4, 4, 1), "u1w1" to WordStat(5, 5, 1),
        )
        val p = Profile("p1", words = words)
        assertThat(Alphabet.known(p)).isEqualTo(1)
        assertThat(Alphabet.knownAll(words)).isEqualTo(2)
    }

    @Test fun `aucun identifiant du cours ne commence par ab-`() {
        assertThat(TestSupport.content.allWords.none { Alphabet.isAbc(it.id) }).isTrue()
        assertThat(TestSupport.content.units.none { Alphabet.isAbc(it.id) }).isTrue()
    }
}
