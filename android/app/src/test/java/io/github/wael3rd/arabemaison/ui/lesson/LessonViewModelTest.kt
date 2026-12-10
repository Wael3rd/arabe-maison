package io.github.wael3rd.arabemaison.ui.lesson

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.audio.AudioKind
import io.github.wael3rd.arabemaison.audio.AudioPause
import io.github.wael3rd.arabemaison.audio.Feedback
import io.github.wael3rd.arabemaison.audio.Speaker
import io.github.wael3rd.arabemaison.audio.SpeechInput
import io.github.wael3rd.arabemaison.audio.VoiceInfo
import io.github.wael3rd.arabemaison.content.Content
import io.github.wael3rd.arabemaison.content.ContentRepository
import io.github.wael3rd.arabemaison.content.CourseUnit
import io.github.wael3rd.arabemaison.content.DialogueLine
import io.github.wael3rd.arabemaison.content.Word
import io.github.wael3rd.arabemaison.data.InMemoryProgressRepository
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.engine.Answer
import io.github.wael3rd.arabemaison.domain.engine.CheckResult
import io.github.wael3rd.arabemaison.domain.engine.Exercise
import io.github.wael3rd.arabemaison.domain.engine.SpeakTarget
import io.github.wael3rd.arabemaison.domain.model.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.ZoneId
import kotlin.random.Random

class FakeClock(var t: Long = 1_800_000_000_000L) : AppClock {
    override fun now() = t
    override fun zone(): ZoneId = ZoneId.of("UTC")
}

class FakeSpeaker : Speaker {
    override val ready: StateFlow<Boolean> = MutableStateFlow(true)
    val said = mutableListOf<String>()
    override fun voices() = emptyList<VoiceInfo>()
    override fun speak(text: String, slow: Boolean, onRange: ((IntRange) -> Unit)?, onDone: (() -> Unit)?) { said += text; onDone?.invoke() }
    override fun stop() {}
}

class FakeFeedback : Feedback {
    val log = mutableListOf<String>()
    override fun tap() { log += "tap" }
    override fun ok() { log += "ok" }
    override fun bad() { log += "bad" }
    override fun win() { log += "win" }
}

class FakeSpeech(override val available: Boolean = true) : SpeechInput {
    override fun hasPermission() = true
    override suspend fun listen(language: String): List<String> = emptyList()
    override fun stop() {}
}

class FakeContent(c: Content) : ContentRepository {
    override val content = MutableStateFlow<Content?>(c)
    override suspend fun load() {}
    override suspend fun refresh() = false
}

@OptIn(ExperimentalCoroutinesApi::class)
class LessonViewModelTest {
    private val w1 = Word("u1w1", fr = "un", ar = "وَاحِد", lat = "wahid")
    private val w2 = Word("u1w2", fr = "deux", ar = "اثْنَان", lat = "ithnan")
    private val w3 = Word("u1w3", fr = "trois", ar = "ثَلَاثَة", lat = "thalatha")
    private val w4 = Word("u1w4", fr = "quatre", ar = "أَرْبَعَة", lat = "arba3a")
    private val content = Content(units = listOf(CourseUnit(id = "u1", num = 1, vocab = listOf(w1, w2, w3, w4))))
    private val nodeId = "u1-learn1"

    private val clock = FakeClock()
    private val speaker = FakeSpeaker()
    private val feedback = FakeFeedback()
    private lateinit var repo: InMemoryProgressRepository
    private lateinit var pause: AudioPause
    private lateinit var profile: Profile

    // Réponse 0 = juste, 1 = fausse ; micro : noHeart.
    private val checker: (Exercise, Answer) -> CheckResult = { _, a ->
        when (a) {
            is Answer.Choice -> CheckResult(a.index == 0, "sol")
            is Answer.Spoken -> CheckResult(a.ok, noHeart = true)
            is Answer.Seen -> CheckResult(true, silent = true)
            else -> CheckResult(true)
        }
    }

    @Before fun setUp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repo = InMemoryProgressRepository(clock)
        profile = repo.addProfile("Test", "🦊", "#22B573")
        repo.select(profile.id)
        pause = AudioPause(clock)
    }

    @After fun tearDown() { Dispatchers.resetMain() }

    private fun pick(w: Word, others: List<Word> = listOf(w2, w3)) = Exercise.PickFr(w, listOf(w) + others)
    private fun me() = repo.state.value.profiles.first { it.id == profile.id }

    private fun vm(
        exercises: List<Exercise>, micAvailable: BooleanArray? = null,
        speech: SpeechInput = FakeSpeech(),
    ) = LessonViewModel(
        repo, FakeContent(content), clock, speaker, feedback, speech, pause, SavedStateHandle(),
        { req -> micAvailable?.set(0, req.micAvailable); exercises }, checker, Random(1),
    )

    private fun LessonViewModel.answer(i: Int) { setAnswer(Answer.Choice(i)); onMain() }
    private fun LessonViewModel.cont() = onMain()

    @Test fun uneErreurRepasseUneSeuleFois() = runTest {
        val a = pick(w1); val b = pick(w2)
        val v = vm(listOf(a, b))
        v.start(nodeId, false)
        val seen = mutableListOf<Exercise?>()
        seen += v.ui.value.exercise
        v.answer(1); v.cont(); seen += v.ui.value.exercise      // A fausse -> B
        v.answer(0); v.cont(); seen += v.ui.value.exercise      // B juste -> A repassé
        assertThat(v.ui.value.exercise).isSameInstanceAs(a)
        v.answer(1); v.cont()                                    // A refausse : plus de repasse
        assertThat(v.ui.value.phase).isEqualTo(Phase.DONE)
        assertThat(seen).containsExactly(a, b, a).inOrder()
        assertThat(v.ui.value.result!!.mistakes).isEqualTo(2)
    }

    @Test fun uneErreurFaitPerdreUnCoeurEtMarqueLeMot() = runTest {
        val v = vm(listOf(pick(w1), pick(w2)))
        v.start(nodeId, false)
        v.answer(1)
        assertThat(me().hearts).isEqualTo(4)
        assertThat(me().words["u1w1"]!!.n).isEqualTo(1)
        assertThat(v.ui.value.banner!!.title).isEqualTo("Bonne réponse :")
        assertThat(v.ui.value.hearts).isEqualTo(4)
    }

    @Test fun sansCoeursActivesPasDePerte() = runTest {
        repo.updateSettings { it.copy(hearts = false) }
        val v = vm(listOf(pick(w1), pick(w2)))
        v.start(nodeId, false)
        v.answer(1)
        assertThat(me().hearts).isEqualTo(5)
    }

    @Test fun lEchecArriveAZeroCoeurApres900ms() = runTest {
        repo.updateProfile(profile.id) { it.copy(hearts = 1) }
        val v = vm(listOf(pick(w1), pick(w2)))
        v.start(nodeId, false)
        v.answer(1)
        assertThat(me().hearts).isEqualTo(0)
        advanceTimeBy(800)
        assertThat(v.ui.value.phase).isEqualTo(Phase.PLAYING)
        advanceTimeBy(200)
        assertThat(v.ui.value.phase).isEqualTo(Phase.FAILED)
        assertThat(me().done).isEmpty()
        assertThat(me().xp).isEqualTo(0)
    }

    @Test fun xpPremiereFoisSansFaute() = runTest {
        val v = vm(listOf(pick(w1)))
        v.start(nodeId, false)
        v.answer(0); v.cont()
        val r = v.ui.value.result!!
        assertThat(r.xp).isEqualTo(15) // 10 (étape) + 5 (sans faute)
        assertThat(me().xp).isEqualTo(15)
        assertThat(me().done).containsKey(nodeId)
        assertThat(r.streak).isEqualTo(1)
        assertThat(feedback.log).contains("win")
    }

    @Test fun xpEtapeRefaite() = runTest {
        val first = vm(listOf(pick(w1))); first.start(nodeId, false); first.answer(0); first.cont()
        val v = vm(listOf(pick(w1)))
        v.start(nodeId, false)
        v.answer(0); v.cont()
        assertThat(v.ui.value.result!!.xp).isEqualTo(10) // 5 (déjà faite) + 5 (sans faute)
        assertThat(me().xp).isEqualTo(25)
        assertThat(me().done[nodeId]!!.n).isEqualTo(2)
    }

    @Test fun xpAvecUneFaute() = runTest {
        val v = vm(listOf(pick(w1)))
        v.start(nodeId, false)
        v.answer(1); v.cont(); v.answer(0); v.cont()
        val r = v.ui.value.result!!
        assertThat(r.mistakes).isEqualTo(1)
        assertThat(r.xp).isEqualTo(10)
        assertThat(r.perfect).isFalse()
    }

    @Test fun objectifDuJourCalculeAvantApres() = runTest {
        repo.updateSettings { it.copy(dailyGoal = 12) }
        val v = vm(listOf(pick(w1)))
        v.start(nodeId, false)
        v.answer(0); v.cont()
        assertThat(v.ui.value.result!!.goalHit).isTrue() // 0 -> 15 franchit 12
    }

    @Test fun entrainementDonneDixXpEtUnCoeur() = runTest {
        repo.updateProfile(profile.id) { it.copy(hearts = 3) }
        val v = vm(listOf(pick(w1)))
        v.start(null, true)
        v.answer(0); v.cont()
        val r = v.ui.value.result!!
        assertThat(r.xp).isEqualTo(10)
        assertThat(r.heartGained).isTrue()
        assertThat(me().xp).isEqualTo(10)
        assertThat(me().hearts).isEqualTo(4)
        assertThat(me().done).isEmpty()
    }

    @Test fun entrainementNeEchoueJamaisParLesCoeurs() = runTest {
        repo.updateProfile(profile.id) { it.copy(hearts = 1) }
        val v = vm(listOf(pick(w1), pick(w2)))
        v.start(null, true)
        v.answer(1)
        advanceTimeBy(2000)
        assertThat(v.ui.value.phase).isEqualTo(Phase.PLAYING)
    }

    @Test fun quitterGardeLesMotsDejaMarques() = runTest {
        val v = vm(listOf(pick(w1), pick(w2)))
        v.start(nodeId, false)
        v.answer(0); v.cont()           // w1 juste, w2 affiché
        v.requestQuit()
        assertThat(v.ui.value.confirmQuit).isTrue()
        v.confirmQuit()
        assertThat(v.ui.value.phase).isEqualTo(Phase.EXITED)
        assertThat(me().words["u1w1"]!!.s).isEqualTo(1)
        assertThat(me().xp).isEqualTo(0)
        assertThat(me().done).isEmpty()
    }

    @Test fun annulerLeDepartGardeLaLecon() = runTest {
        val v = vm(listOf(pick(w1), pick(w2)))
        v.start(nodeId, false)
        v.requestQuit(); v.cancelQuit()
        assertThat(v.ui.value.phase).isEqualTo(Phase.PLAYING)
        assertThat(v.ui.value.confirmQuit).isFalse()
    }

    @Test fun pauseEcouteTransformeLesExercices() = runTest {
        val line = DialogueLine(ar = "مَرْحَبًا", fr = "bonjour")
        val l1 = Exercise.Listen(w1, listOf(w1, w2, w3))
        val l2 = Exercise.Listen(w2, listOf(w2, w1, w3))
        val b = Exercise.BuildAr(line, listOf("مَرْحَبًا"), listOf("مَرْحَبًا", "x"), listen = true)
        val v = vm(listOf(l1, l2, b))
        v.start(nodeId, false)
        assertThat(v.ui.value.exercise).isSameInstanceAs(l1)
        v.cantListen()
        assertThat(pause.isPaused(AudioKind.LISTEN)).isTrue()
        val second = v.ui.value.exercise
        assertThat(second).isInstanceOf(Exercise.PickAr::class.java)
        assertThat((second as Exercise.PickAr).w).isEqualTo(w2)
        v.answer(0); v.cont()
        val third = v.ui.value.exercise as Exercise.BuildAr
        assertThat(third.listen).isFalse()
        assertThat(me().words).doesNotContainKey("u1w1") // l'exercice passé n'est pas noté
    }

    @Test fun pauseEcouteActiveDesLeDepart() = runTest {
        pause.pause(AudioKind.LISTEN)
        val v = vm(listOf(Exercise.Listen(w1, listOf(w1, w2, w3))))
        v.start(nodeId, false)
        assertThat(v.ui.value.exercise).isInstanceOf(Exercise.PickAr::class.java)
        // 15 minutes plus tard, la pause est finie.
        clock.t += 15 * 60_000L + 1
        assertThat(pause.isPaused(AudioKind.LISTEN)).isFalse()
    }

    @Test fun pauseMicRetireLeMicroEtLeCoupe() = runTest {
        val mic = BooleanArray(1) { true }
        val sp = Exercise.Speak(SpeakTarget("u1w1", w1.ar, w1.lat), w1)
        val v = vm(listOf(sp, pick(w2), sp), micAvailable = mic)
        v.start(nodeId, false)
        assertThat(mic[0]).isTrue()
        assertThat(v.ui.value.exercise).isSameInstanceAs(sp)
        v.cantSpeak()
        assertThat(pause.isPaused(AudioKind.MIC)).isTrue()
        v.answer(0); v.cont()
        assertThat(v.ui.value.phase).isEqualTo(Phase.DONE) // le second micro a été retiré
        // une nouvelle leçon pendant la pause : micAvailable = false
        val v2 = vm(listOf(pick(w1)), micAvailable = mic)
        v2.start(nodeId, false)
        assertThat(mic[0]).isFalse()
    }

    @Test fun microIndisponiblePasseSansPenalite() = runTest {
        val sp = Exercise.Speak(SpeakTarget("u1w1", w1.ar, w1.lat), w1)
        val v = vm(listOf(sp, pick(w2)))
        v.start(nodeId, false)
        v.skip()
        assertThat(v.ui.value.exercise).isInstanceOf(Exercise.PickFr::class.java)
        assertThat(me().hearts).isEqualTo(5)
        assertThat(me().words).isEmpty()
    }

    @Test fun microRateNePerdPasDeCoeur() = runTest {
        val sp = Exercise.Speak(SpeakTarget("u1w1", w1.ar, w1.lat), w1)
        val v = vm(listOf(sp, pick(w2)))
        v.start(nodeId, false)
        v.setAnswer(Answer.Spoken(false)); v.onMain()
        assertThat(v.ui.value.banner!!.title).isEqualTo("Presque !")
        assertThat(me().hearts).isEqualTo(5)
    }

    @Test fun lesPairesMarquentLesMotsEtPassentSeules() = runTest {
        val m = Exercise.Match(listOf(w1, w2, w3), tn = false)
        val v = vm(listOf(m, pick(w4)))
        v.start(nodeId, false)
        assertThat(v.ui.value.footerHidden).isTrue()
        v.matchPair("u1w1", true); v.matchPair("u1w2", false); v.matchPair("u1w2", true); v.matchPair("u1w3", true)
        v.matchFinished()
        assertThat(v.ui.value.exercise).isInstanceOf(Exercise.PickFr::class.java)
        assertThat(me().words["u1w1"]!!.s).isEqualTo(1)
        assertThat(me().words["u1w2"]!!.n).isEqualTo(2)
        assertThat(me().hearts).isEqualTo(5)
    }

    @Test fun comboEtBandeaux() = runTest {
        val list = (1..6).map { pick(w1) }
        val v = vm(list)
        v.start(nodeId, false)
        repeat(5) { v.answer(0); if (it < 4) v.cont() }
        assertThat(v.ui.value.comboBanner).isEqualTo(5)
        assertThat(v.ui.value.banner!!.sub).isEqualTo("5 d'affilée 🔥")
        v.cont(); v.answer(1)
        assertThat(v.ui.value.combo).isEqualTo(0)
    }

    @Test fun etapeInconnueOuListeVide() = runTest {
        val v = vm(emptyList())
        v.start(nodeId, false)
        assertThat(v.ui.value.phase).isEqualTo(Phase.EMPTY)
        val v2 = vm(listOf(pick(w1)))
        v2.start("nexiste-pas", false)
        assertThat(v2.ui.value.phase).isEqualTo(Phase.EMPTY)
    }

    @Test fun plusDeCoeursAuDepartAffichePlusDeCoeurs() = runTest {
        repo.updateProfile(profile.id) { it.copy(hearts = 0, heartsTs = clock.now()) }
        val v = vm(listOf(pick(w1)))
        v.start(nodeId, false)
        assertThat(v.ui.value.phase).isEqualTo(Phase.FAILED)
        assertThat(v.ui.value.waitMin).isEqualTo(30)
    }
}
