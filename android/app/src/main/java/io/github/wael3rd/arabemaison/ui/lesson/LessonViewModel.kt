package io.github.wael3rd.arabemaison.ui.lesson

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.wael3rd.arabemaison.audio.AudioKind
import io.github.wael3rd.arabemaison.audio.AudioPause
import io.github.wael3rd.arabemaison.audio.Feedback
import io.github.wael3rd.arabemaison.audio.Speaker
import io.github.wael3rd.arabemaison.audio.SpeechInput
import io.github.wael3rd.arabemaison.audio.needsListening
import io.github.wael3rd.arabemaison.content.Content
import io.github.wael3rd.arabemaison.content.ContentRepository
import io.github.wael3rd.arabemaison.content.Word
import io.github.wael3rd.arabemaison.data.ProgressRepository
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.alphabet.AbcEx
import io.github.wael3rd.arabemaison.domain.alphabet.Alphabet
import io.github.wael3rd.arabemaison.domain.alphabet.AlphabetBuilder
import io.github.wael3rd.arabemaison.domain.engine.Answer
import io.github.wael3rd.arabemaison.domain.engine.CheckResult
import io.github.wael3rd.arabemaison.domain.engine.Checker
import io.github.wael3rd.arabemaison.domain.engine.Exercise
import io.github.wael3rd.arabemaison.domain.engine.NodeState
import io.github.wael3rd.arabemaison.domain.engine.PathEngine
import io.github.wael3rd.arabemaison.domain.engine.PathNode
import io.github.wael3rd.arabemaison.domain.engine.SessionBuilder
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.Settings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.IdentityHashMap
import javax.inject.Inject
import kotlin.math.ceil
import kotlin.random.Random

/** Ce qu'il faut pour fabriquer une séance. */
data class LessonRequest(
    val node: PathNode?,
    val practice: Boolean,
    /** Mode « Mes erreurs » : l'entraînement porte sur les mots les plus fragiles. */
    val errors: Boolean,
    val content: Content,
    val profile: Profile,
    val settings: Settings,
    val micAvailable: Boolean,
    /** Étape de l'alphabet (index dans Alphabet.ETAPES), null pour le parcours ou l'entraînement. */
    val abcStep: Int? = null,
)

fun interface ExerciseFactory {
    fun build(req: LessonRequest): List<Exercise>
}

/** Fabrique par défaut : SessionBuilder (AlphabetBuilder pour l'alphabet). « Mes erreurs » = entraînement sur les mots à force basse. */
class DefaultExerciseFactory(
    private val builder: SessionBuilder = SessionBuilder(),
    private val abc: AlphabetBuilder = AlphabetBuilder(),
) : ExerciseFactory {
    override fun build(req: LessonRequest): List<Exercise> = when {
        req.abcStep != null -> abc.buildEtape(req.abcStep, req.profile).map { Exercise.Abc(it) }
        req.errors -> {
            val weak = req.content.allWords.filter { w -> req.profile.words[w.id]?.let { it.n > 0 && it.s <= 2 } == true }
                .sortedBy { req.profile.words[it.id]?.s ?: 0 }
            val pool = if (weak.size >= 3) weak else SessionBuilder.practicePool(req.content, req.profile)
            builder.practice(pool, req.content, req.profile, req.settings, req.micAvailable)
        }
        req.practice || req.node == null ->
            builder.practice(SessionBuilder.practicePool(req.content, req.profile), req.content, req.profile, req.settings, req.micAvailable)
        else -> builder.forNode(req.node, req.content, req.profile, req.settings, req.micAvailable)
    }
}

enum class Phase { LOADING, EMPTY, PLAYING, DONE, FAILED, EXITED }

/** Bandeau du pied de leçon. */
data class Banner(
    val ok: Boolean, val title: String, val sub: String? = null, val solution: String = "", val solutionArabic: Boolean = false,
    /** Précision en français sous la solution, et passages de la solution en rouge (alphabet). */
    val solutionNote: String = "", val solutionHits: List<IntRange> = emptyList(),
)

data class LessonResult(
    val success: Boolean,
    val mistakes: Int,
    val bestCombo: Int,
    val seconds: Int,
    val total: Int,
    val xp: Int = 0,
    val goalHit: Boolean = false,
    val heartGained: Boolean = false,
    val streak: Int = 0,
    val practice: Boolean = false,
) {
    val perfect get() = mistakes == 0
    val accuracy: Int get() = if (total + mistakes == 0) 100 else maxOf(0, Math.round(100f * total / (total + mistakes)))
}

data class LessonUi(
    val phase: Phase = Phase.LOADING,
    val exercise: Exercise? = null,
    /** Change à chaque nouvel exercice (même un exercice repassé). */
    val key: Int = 0,
    val progress: Float = 0f,
    val hearts: Int = ProfileOps.MAX_HEARTS,
    val heartsOn: Boolean = true,
    val canCheck: Boolean = false,
    val checkLabel: String = "Vérifier",
    /** Exercice sans bouton (paires). */
    val footerHidden: Boolean = false,
    /** Réponse vérifiée : bandeau affiché, bouton « Continuer ». */
    val banner: Banner? = null,
    val combo: Int = 0,
    val comboBanner: Int? = null,
    val confirmQuit: Boolean = false,
    val result: LessonResult? = null,
    val waitMin: Int = 0,
    val micAvailable: Boolean = true,
    val practice: Boolean = false,
) {
    val reviewing get() = banner != null
}

@HiltViewModel
class LessonViewModel(
    private val repo: ProgressRepository,
    private val contentRepo: ContentRepository,
    private val clock: AppClock,
    val speaker: Speaker,
    val feedback: Feedback,
    val speech: SpeechInput,
    private val pause: AudioPause,
    private val handle: SavedStateHandle,
    private val factory: ExerciseFactory,
    private val checker: (Exercise, Answer) -> CheckResult,
    private val random: Random,
) : ViewModel() {

    @Inject constructor(
        repo: ProgressRepository, contentRepo: ContentRepository, clock: AppClock, speaker: Speaker,
        feedback: Feedback, speech: SpeechInput, pause: AudioPause, handle: SavedStateHandle,
    ) : this(repo, contentRepo, clock, speaker, feedback, speech, pause, handle, DefaultExerciseFactory(), Checker::check, Random.Default)

    private val _ui = MutableStateFlow(LessonUi())
    val ui: StateFlow<LessonUi> = _ui.asStateFlow()

    val settings: StateFlow<Settings> = repo.state.map { it.settings }
        .stateIn(viewModelScope, SharingStarted.Eagerly, repo.state.value.settings)

    private var started = false
    private var node: PathNode? = null
    private var abcStep: Int? = null
    private var practice = false
    private var wasDone = false
    private var profileId = ""
    private var content: Content? = null
    private var queue = ArrayDeque<Exercise>()
    private val retried: MutableSet<Exercise> = Collections.newSetFromMap(IdentityHashMap())
    private var current: Exercise? = null
    private var answer: Answer? = null
    private var total = 0
    private var done = 0
    private var mistakes = 0
    private var combo = 0
    private var bestCombo = 0
    private var startedAt = 0L
    private var ended = false
    private var busy = false
    private var key = 0
    private var failJob: Job? = null

    init {
        if (handle.contains(ARG_ABC)) {
            handle.get<Int>(ARG_ABC)?.let(::startAbc)
        } else if (handle.contains(ARG_NODE) || handle.contains(ARG_PRACTICE) || handle.contains(ARG_ERRORS)) {
            start(handle.get<String>(ARG_NODE), handle.get<Boolean>(ARG_PRACTICE) ?: false, handle.get<Boolean>(ARG_ERRORS) ?: false)
        }
    }

    /** Démarre une étape de l'alphabet (une seule fois) : même déroulé qu'une étape du parcours (cœurs, XP, écran de fin). */
    fun startAbc(step: Int) {
        if (started || step !in Alphabet.ETAPES.indices) return
        abcStep = step
        start(null, practice = false)
    }

    /** Démarre la leçon (une seule fois). [errors] : mode « Mes erreurs » (entraînement sur les mots fragiles). */
    fun start(nodeId: String?, practice: Boolean, errors: Boolean = false) {
        if (started) return
        started = true
        this.practice = abcStep == null && (practice || errors || nodeId == null)
        viewModelScope.launch {
            runCatching { contentRepo.load() }
            val c = contentRepo.content.filterNotNull().first()
            content = c
            val st = repo.state.first { it.loaded }
            val me = st.me ?: return@launch empty()
            profileId = me.id
            val settings = st.settings
            val abc = abcStep
            if (abc != null) {
                wasDone = Alphabet.isDone(me, Alphabet.ETAPES[abc])
            } else if (!this@LessonViewModel.practice) {
                node = PathEngine.allNodes(c).firstOrNull { it.id == nodeId } ?: return@launch empty()
                wasDone = PathEngine.state(c, me, settings.unlockAll).states[nodeId] == NodeState.DONE
            }
            val (p0, hearts) = ProfileOps.hearts(me, clock.now())
            if (settings.hearts && hearts <= 0 && !this@LessonViewModel.practice) {
                val wait = ceil(ProfileOps.nextHeartInMs(p0, clock.now()) / 60_000.0).toInt()
                _ui.value = LessonUi(phase = Phase.FAILED, heartsOn = true, hearts = 0, waitMin = wait)
                return@launch
            }
            val mic = micAvailable(settings)
            val list = pause.adaptAll(factory.build(LessonRequest(node, this@LessonViewModel.practice, errors, c, me, settings, mic, abcStep)))
            if (list.isEmpty()) return@launch empty()
            queue = ArrayDeque(list)
            total = list.size
            startedAt = clock.now()
            next()
        }
    }

    private fun empty() { _ui.value = _ui.value.copy(phase = Phase.EMPTY) }

    private fun micAvailable(s: Settings = repo.state.value.settings) = s.mic && speech.available && !pause.isPaused(AudioKind.MIC)

    /** La synchro peut changer l'identifiant du profil pendant la leçon (jumelage) : on suit le nouveau. */
    private fun me(): Profile? = repo.resolveProfileId(profileId).let { id -> repo.state.value.profiles.firstOrNull { it.id == id } }
    private fun heartsNow(): Int = me()?.let { ProfileOps.hearts(it, clock.now()).second } ?: 0

    // ---------- file d'exercices ----------

    private fun next() {
        failJob?.cancel()
        val ex = queue.removeFirstOrNull()
        if (ex == null) { finish(true); return }
        current = ex
        val intro = ex is Exercise.Intro || (ex is Exercise.Abc && ex.q is AbcEx.Card)
        answer = if (intro) Answer.Seen else null
        key++
        _ui.value = _ui.value.copy(
            phase = Phase.PLAYING, exercise = ex, key = key,
            progress = (done.toFloat() / total).coerceIn(0f, 1f),
            hearts = heartsNow(), heartsOn = repo.state.value.settings.hearts,
            canCheck = intro, checkLabel = if (intro) "Continuer" else "Vérifier",
            footerHidden = ex is Exercise.Match, banner = null, combo = combo,
            micAvailable = micAvailable(), practice = practice,
        )
    }

    /** L'exercice dit si une réponse est prête (null = pas prête). */
    fun setAnswer(a: Answer?) {
        if (_ui.value.reviewing || _ui.value.phase != Phase.PLAYING) return
        answer = a
        _ui.value = _ui.value.copy(canCheck = a != null)
    }

    /** Bouton Vérifier / Continuer. */
    fun onMain() {
        val ui = _ui.value
        if (ui.phase != Phase.PLAYING || busy) return
        if (ui.reviewing) { if (!ended) next(); return }
        val ex = current ?: return
        val a = answer ?: return
        val res = checker(ex, a)
        if (res.silent) { done++; next(); return }
        busy = true
        viewModelScope.launch {
            try { onChecked(ex, res) } finally { busy = false }
        }
    }

    private suspend fun onChecked(ex: Exercise, res: CheckResult) {
        val heartsOn = repo.state.value.settings.hearts
        val loseHeart = !res.ok && !res.noHeart && heartsOn
        val now = clock.now()
        // Règle 0 : mots + cœur dans une seule écriture.
        repo.updateProfile(profileId) { p ->
            var q = p
            ex.progressIds.forEach { id -> if (id.isNotEmpty()) q = ProfileOps.mark(q, id, res.ok, now) }
            if (loseHeart) q = ProfileOps.loseHeart(q, now)
            q
        }
        if (res.ok) {
            feedback.ok(); combo++; bestCombo = maxOf(bestCombo, combo); done++
            val cheer = CHEERS[random.nextInt(CHEERS.size)]
            _ui.value = _ui.value.copy(
                banner = Banner(true, cheer, if (combo >= 3) "$combo d'affilée 🔥" else null),
                combo = combo, comboBanner = if (combo in COMBO_STEPS) combo else null,
            )
        } else {
            feedback.bad(); combo = 0; mistakes++
            when {
                res.noHeart -> done++
                retried.add(ex) -> queue.addLast(ex) // une erreur repasse une seule fois, en fin de file
                else -> done++
            }
            _ui.value = _ui.value.copy(
                banner = Banner(false, if (res.noHeart) "Presque !" else "Bonne réponse :", null, res.solution, res.solutionIsArabic, res.solutionNote, res.solutionHits),
                combo = 0,
            )
        }
        _ui.value = _ui.value.copy(
            canCheck = true, checkLabel = "Continuer", hearts = heartsNow(), progress = (done.toFloat() / total).coerceIn(0f, 1f),
        )
        if (heartsOn && heartsNow() <= 0 && !practice) {
            failJob = viewModelScope.launch { delay(FAIL_DELAY_MS); finish(false) }
        }
    }

    fun clearComboBanner() { _ui.value = _ui.value.copy(comboBanner = null) }

    // ---------- paires (exercice sans bouton) ----------

    /** Une paire jugée : le mot est marqué. */
    fun matchPair(wordId: String, ok: Boolean) {
        val now = clock.now()
        viewModelScope.launch { repo.updateProfile(profileId) { ProfileOps.mark(it, wordId, ok, now) } }
        if (!ok) { mistakes++; combo = 0; _ui.value = _ui.value.copy(combo = 0) }
    }

    fun matchFinished() { if (_ui.value.phase == Phase.PLAYING && current is Exercise.Match) { done++; next() } }

    // ---------- passer ----------

    /** Passe l'exercice sans pénalité (micro refusé ou indisponible). */
    fun skip() { if (_ui.value.phase == Phase.PLAYING && !_ui.value.reviewing) { done++; next() } }

    /** « Je ne peux pas parler maintenant » : micro en pause 15 min, exercice passé. */
    fun cantSpeak() {
        pause.pause(AudioKind.MIC)
        val before = queue.size
        queue = ArrayDeque(queue.filterNot { it is Exercise.Speak })
        total -= before - queue.size
        skip()
    }

    /** « Je ne peux pas écouter maintenant » : exercices d'écoute en pause 15 min, passés à la lecture. */
    fun cantListen() {
        pause.pause(AudioKind.LISTEN)
        queue = ArrayDeque(pause.adaptAll(queue.toList()))
        skip()
    }

    // ---------- quitter ----------

    fun requestQuit() { _ui.value = _ui.value.copy(confirmQuit = true) }
    fun cancelQuit() { _ui.value = _ui.value.copy(confirmQuit = false) }

    /** Les réponses déjà données sont déjà écrites (chacune par updateProfile) : rien à sauver. */
    fun confirmQuit() {
        ended = true
        failJob?.cancel()
        speaker.stop(); speech.stop()
        _ui.value = _ui.value.copy(confirmQuit = false, phase = Phase.EXITED)
    }

    // ---------- fin ----------

    private fun finish(success: Boolean) {
        if (ended) return
        ended = true
        speaker.stop()
        val seconds = ((clock.now() - startedAt) / 1000).toInt()
        val base = LessonResult(success, mistakes, bestCombo, seconds, total, practice = practice)
        if (!success) { _ui.value = _ui.value.copy(phase = Phase.FAILED, result = base, hearts = heartsNow()); return }
        viewModelScope.launch {
            val today = clock.today()
            val goal = repo.state.value.settings.dailyGoal
            val before = me()?.let { ProfileOps.todayXp(it, today) } ?: 0
            val xp: Int
            val nodeId = node?.id
            val abc = abcStep?.let { Alphabet.ETAPES[it] }
            if (abc != null) {
                // js/app.js startAbc : 10 XP, 5 si l'étape est rejouée, 20 pour le grand défi, +5 si parfaite.
                xp = (if (wasDone) REDO_XP else if (abc.final) ABC_FINAL_XP else ABC_XP) + (if (mistakes == 0) PERFECT_XP else 0)
                repo.updateProfile(profileId) { ProfileOps.complete(ProfileOps.addXp(it, xp, today), abc.id, clock.now()) }
            } else if (practice || nodeId == null) {
                xp = PRACTICE_XP
                repo.updateProfile(profileId) { ProfileOps.gainHeart(ProfileOps.addXp(it, xp, today), clock.now()) }
            } else {
                xp = (if (wasDone) REDO_XP else PathEngine.nodeXp(node!!)) + (if (mistakes == 0) PERFECT_XP else 0)
                repo.updateProfile(profileId) { ProfileOps.complete(ProfileOps.addXp(it, xp, today), nodeId, clock.now()) }
            }
            val after = me()?.let { ProfileOps.todayXp(it, today) } ?: 0
            var streak = 0
            repo.updateProfile(profileId) { p -> ProfileOps.streak(p, today).also { streak = it.second }.first }
            feedback.win()
            _ui.value = _ui.value.copy(
                phase = Phase.DONE, progress = 1f, hearts = heartsNow(),
                result = base.copy(xp = xp, goalHit = before < goal && after >= goal, heartGained = practice, streak = streak),
            )
        }
    }

    /** Bascule « Littéraire | Tunisien » : choix commun à toute l'appli, gardé dans les réglages de l'appareil. */
    fun setView(mode: String) { viewModelScope.launch { repo.updateSettings { it.copy(view = mode) } } }

    /** Bulle « sens en français » d'un mot arabe (appui long). */
    fun meaningOf(ar: String): String? {
        val words: List<Word> = content?.allWords ?: return null
        return words.firstOrNull { it.ar == ar }?.fr ?: words.firstOrNull { it.tn == ar }?.fr
    }

    override fun onCleared() { speaker.stop(); speech.stop() }

    companion object {
        const val ARG_NODE = "nodeId"
        const val ARG_PRACTICE = "practice"
        const val ARG_ERRORS = "errors"
        const val ARG_ABC = "abcStep"
        const val PRACTICE_XP = 10
        const val REDO_XP = 5
        const val PERFECT_XP = 5
        const val ABC_XP = 10
        const val ABC_FINAL_XP = 20
        const val FAIL_DELAY_MS = 900L
        val COMBO_STEPS = setOf(5, 10, 15)
        val CHEERS = listOf("Bravo !", "Excellent !", "Parfait !", "Super !", "ممتاز !", "Yaatik essa7a !")
    }
}
