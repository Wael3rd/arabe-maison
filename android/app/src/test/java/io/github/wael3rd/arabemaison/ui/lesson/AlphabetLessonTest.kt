package io.github.wael3rd.arabemaison.ui.lesson

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.audio.AudioPause
import io.github.wael3rd.arabemaison.content.Content
import io.github.wael3rd.arabemaison.content.CourseUnit
import io.github.wael3rd.arabemaison.content.Word
import io.github.wael3rd.arabemaison.data.InMemoryProgressRepository
import io.github.wael3rd.arabemaison.domain.alphabet.AbcEx
import io.github.wael3rd.arabemaison.domain.alphabet.Alphabet
import io.github.wael3rd.arabemaison.domain.alphabet.AlphabetBuilder
import io.github.wael3rd.arabemaison.domain.engine.Answer
import io.github.wael3rd.arabemaison.domain.engine.Checker
import io.github.wael3rd.arabemaison.domain.engine.Exercise
import io.github.wael3rd.arabemaison.domain.model.DoneMark
import io.github.wael3rd.arabemaison.domain.model.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

/** Une étape de l'alphabet dans l'écran de leçon : cœurs, XP, étape faite, force des lettres (ab:…). */
@OptIn(ExperimentalCoroutinesApi::class)
class AlphabetLessonTest {
    private val content = Content(units = listOf(CourseUnit(id = "u1", num = 1, vocab = listOf(Word("u1w1", fr = "un", ar = "وَاحِد")))))
    private val clock = FakeClock()
    private val speaker = FakeSpeaker()
    private val feedback = FakeFeedback()
    private lateinit var repo: InMemoryProgressRepository
    private lateinit var profile: Profile

    @Before fun setUp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repo = InMemoryProgressRepository(clock)
        profile = repo.addProfile("Test", "🦊", "#22B573")
        repo.select(profile.id)
    }

    @After fun tearDown() { Dispatchers.resetMain() }

    private fun me() = repo.state.value.profiles.first { it.id == profile.id }

    private fun vm(seed: Int = 1, handle: SavedStateHandle = SavedStateHandle()) = LessonViewModel(
        repo, FakeContent(content), clock, speaker, feedback, FakeSpeech(), AudioPause(clock), handle,
        DefaultExerciseFactory(abc = AlphabetBuilder(Random(seed))), Checker::check, Random(1),
    )

    private fun right(q: AbcEx): Answer = when (q) {
        is AbcEx.Card -> Answer.Seen
        is AbcEx.Find -> Answer.Choice(Alphabet.clusters(q.w.word).indexOfFirst { Alphabet.same(it, q.letter) })
        is AbcEx.Trace -> Answer.Traced(0.9f, 0.9f)
        else -> Answer.Choice(q.choices.indexOf(q.letter))
    }

    /** Joue toute l'étape ; [wrong] : réponse donnée au premier exercice de ce type (null : tout juste). */
    private fun LessonViewModel.playAll(wrong: ((AbcEx) -> Answer?)? = null) {
        var guard = 0
        while (ui.value.phase == Phase.PLAYING && guard++ < 100) {
            val q = (ui.value.exercise as Exercise.Abc).q
            if (q !is AbcEx.Card) setAnswer(wrong?.invoke(q) ?: right(q))
            onMain()
            if (ui.value.reviewing) onMain()
        }
    }

    @Test fun etapeSansFaute_15Xp_etapeFaite_forceDesLettresSeulement() = runTest {
        val v = vm()
        v.startAbc(0)
        assertThat(v.ui.value.exercise).isInstanceOf(Exercise.Abc::class.java)
        assertThat(v.ui.value.checkLabel).isEqualTo("Continuer") // la fiche de la lettre d'abord
        v.playAll()
        assertThat(v.ui.value.phase).isEqualTo(Phase.DONE)
        assertThat(v.ui.value.result!!.xp).isEqualTo(15) // 10 + 5 (parfait)
        assertThat(me().xp).isEqualTo(15)
        assertThat(me().done.keys).containsExactly("ab:etape1")
        assertThat(me().words.keys.all { it.startsWith("ab:") }).isTrue()
        assertThat(me().words.keys).containsAtLeast("ab:alif", "ab:ba", "ab:ta", "ab:tha")
        assertThat(me().words.values.all { it.s >= 1 }).isTrue()
    }

    @Test fun etapeRejouee_5Xp_plus5SiParfaite() = runTest {
        repo.updateProfile(profile.id) { it.copy(done = mapOf("ab:etape1" to DoneMark(1, 1))) }
        val v = vm(2)
        v.startAbc(0)
        v.playAll()
        assertThat(v.ui.value.result!!.xp).isEqualTo(10)
        assertThat(me().done.getValue("ab:etape1").n).isEqualTo(2)
    }

    @Test fun grandDefi_20Xp() = runTest {
        repo.updateProfile(profile.id) { p -> p.copy(done = Alphabet.ETAPES.take(8).associate { it.id to DoneMark(1, 1) }) }
        val v = vm(3)
        v.startAbc(8)
        v.playAll()
        assertThat(v.ui.value.result!!.xp).isEqualTo(25) // 20 + 5
        assertThat(me().done).containsKey("ab:etape9")
    }

    @Test fun traceRateNeCoutePasDeCoeurMaisPasParfait() = runTest {
        val v = vm(4)
        v.startAbc(0)
        var failed = false
        v.playAll { q -> if (q is AbcEx.Trace && !failed) { failed = true; Answer.Traced(0.1f, 0.1f) } else null }
        assertThat(failed).isTrue()
        assertThat(me().hearts).isEqualTo(5)
        assertThat(v.ui.value.result!!.mistakes).isEqualTo(1)
        assertThat(v.ui.value.result!!.xp).isEqualTo(10)
    }

    @Test fun erreurDeChoixCouteUnCoeurEtBaisseLaLettre() = runTest {
        val v = vm(5)
        v.startAbc(0)
        v.onMain() // fiche
        val q = (v.ui.value.exercise as Exercise.Abc).q
        assertThat(q.choices).isNotEmpty()
        v.setAnswer(Answer.Choice((q.choices.indexOf(q.letter) + 1) % 4))
        v.onMain()
        assertThat(v.ui.value.banner!!.ok).isFalse()
        assertThat(me().hearts).isEqualTo(4)
        assertThat(me().words.getValue(q.letter.id).n).isEqualTo(1)
        assertThat(me().words.getValue(q.letter.id).s).isEqualTo(0)
    }

    @Test fun sansCoeursLEtapeNeDemarrePas() = runTest {
        repo.updateProfile(profile.id) { it.copy(hearts = 0, heartsTs = clock.now()) }
        val v = vm()
        v.startAbc(0)
        assertThat(v.ui.value.phase).isEqualTo(Phase.FAILED)
        advanceTimeBy(1000)
        assertThat(me().done).isEmpty()
    }

    @Test fun demarreDepuisLaNavigation() = runTest {
        val v = vm(handle = SavedStateHandle(mapOf(LessonViewModel.ARG_ABC to 0)))
        assertThat(v.ui.value.phase).isEqualTo(Phase.PLAYING)
        assertThat((v.ui.value.exercise as Exercise.Abc).q).isInstanceOf(AbcEx.Card::class.java)
    }
}
