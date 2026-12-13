package io.github.wael3rd.arabemaison.ui.lesson

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.wael3rd.arabemaison.audio.Feedback
import io.github.wael3rd.arabemaison.audio.Speaker
import io.github.wael3rd.arabemaison.data.ProgressRepository
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.alphabet.Alphabet
import io.github.wael3rd.arabemaison.domain.alphabet.AlphabetBuilder
import io.github.wael3rd.arabemaison.domain.alphabet.Letter
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** État du défi éclair. [tapped] : option touchée dans la question en cours (et si c'était juste). */
data class FlashUi(
    val ready: Boolean = false,
    val letter: Letter? = null,
    val opts: List<Letter> = emptyList(),
    val round: Int = 0,
    val tapped: Int? = null,
    val tappedOk: Boolean = false,
    val score: Int = 0,
    val best: Int = 0,
    val over: Boolean = false,
    val full: Boolean = false,
    val xp: Int = 0,
    val exited: Boolean = false,
) {
    val newRecord: Boolean get() = full && score > best
}

/**
 * Défi éclair (js/alphabet.js flashRound) : 60 secondes, on entend une lettre et on touche la bonne parmi 4.
 * Chaque réponse fait bouger la force de la lettre ; record par profil gardé sur l'appareil ; XP = min(10, score / 2)
 * si le défi va jusqu'au bout.
 */
@HiltViewModel
class AlphabetFlashViewModel(
    private val repo: ProgressRepository,
    val speaker: Speaker,
    private val feedback: Feedback,
    private val clock: AppClock,
    private val builder: AlphabetBuilder,
) : ViewModel() {
    @Inject constructor(repo: ProgressRepository, speaker: Speaker, feedback: Feedback, clock: AppClock) :
        this(repo, speaker, feedback, clock, AlphabetBuilder())

    private val _ui = MutableStateFlow(FlashUi())
    val ui: StateFlow<FlashUi> = _ui.asStateFlow()
    private var started = false
    private var profileId = ""
    private var letters: List<Letter> = emptyList()

    private fun me(): Profile? = repo.resolveProfileId(profileId).let { id -> repo.state.value.profiles.firstOrNull { it.id == id } }

    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            val st = repo.state.first { it.loaded }
            val me = st.me ?: run { _ui.value = _ui.value.copy(exited = true); return@launch }
            profileId = me.id
            letters = Alphabet.flashLetters(me)
            _ui.value = FlashUi(ready = true, best = st.settings.abcBest[me.id] ?: 0)
            nextRound()
        }
    }

    private fun nextRound() {
        val (cur, opts) = builder.flashRound(me(), letters)
        _ui.value = _ui.value.copy(letter = cur, opts = opts, round = _ui.value.round + 1, tapped = null)
        speaker.speak(cur.name)
    }

    fun repeat() { _ui.value.letter?.let { if (!_ui.value.over) speaker.speak(it.name) } }

    fun tap(i: Int) {
        val u = _ui.value
        val cur = u.letter ?: return
        if (u.over || u.tapped != null) return
        val ok = u.opts.getOrNull(i) == cur
        val now = clock.now()
        viewModelScope.launch { repo.updateProfile(profileId) { ProfileOps.mark(it, cur.id, ok, now) } }
        if (ok) feedback.ok() else feedback.bad()
        _ui.value = u.copy(tapped = i, tappedOk = ok, score = u.score + if (ok) 1 else 0)
        val round = u.round
        viewModelScope.launch {
            delay(if (ok) 250 else 700)
            if (!_ui.value.over && _ui.value.round == round) nextRound()
        }
    }

    /** Fin du défi : [full] = la minute est écoulée (record et XP), sinon l'enfant a quitté. */
    fun finish(full: Boolean) {
        val u = _ui.value
        if (u.over || !u.ready) { if (!full) _ui.value = u.copy(exited = true); return }
        speaker.stop()
        val xp = if (full) minOf(10, u.score / 2) else 0
        _ui.value = u.copy(over = true, full = full, xp = xp, exited = !full)
        viewModelScope.launch {
            val id = repo.resolveProfileId(profileId)
            if (full && u.score > u.best) repo.updateSettings { it.copy(abcBest = it.abcBest + (id to u.score)) }
            if (xp > 0) {
                repo.updateProfile(id) { ProfileOps.addXp(it, xp, clock.today()) }
                feedback.win()
            }
        }
    }

    override fun onCleared() { speaker.stop() }

    companion object { const val DURATION_MS = 60_000 }
}

@Composable
fun AlphabetFlashScreen(onExit: () -> Unit) {
    val vm: AlphabetFlashViewModel = hiltViewModel()
    LaunchedEffect(Unit) { vm.start() }
    val ui by vm.ui.collectAsState()
    LaunchedEffect(ui.exited) { if (ui.exited) onExit() }
    BackHandler { vm.finish(false) }
    FlashContent(ui, vm::tap, vm::repeat, vm::finish, onExit)
}

@Composable
internal fun FlashContent(ui: FlashUi, onTap: (Int) -> Unit, onRepeat: () -> Unit, onFinish: (Boolean) -> Unit, onExit: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Palette.bg).statusBarsPadding().navigationBarsPadding()) {
        if (!ui.ready) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Palette.green) }
            return@Box
        }
        val left = remember { Animatable(1f) }
        LaunchedEffect(Unit) {
            left.animateTo(0f, tween(AlphabetFlashViewModel.DURATION_MS, easing = LinearEasing))
            onFinish(true)
        }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(36.dp).clickable { onFinish(false) }.semantics { contentDescription = "Quitter" }.testTag("flash-quit"), contentAlignment = Alignment.Center) {
                    Text("✕", color = Palette.ink3, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Box(Modifier.weight(1f).height(16.dp).background(Palette.line, CircleShape)) {
                    Box(Modifier.fillMaxWidth(if (ui.over) 0f else left.value.coerceIn(0f, 1f)).height(16.dp).background(Palette.green, CircleShape))
                }
                Text("⚡ ${ui.score}", Modifier.testTag("flash-score"), color = Palette.goldDark, fontWeight = FontWeight.Black, fontSize = 18.sp, fontFamily = AppFonts.latin)
            }
            if (ui.over) FlashEnd(ui, onExit) else Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                ExTitle("Touche la lettre que tu entends")
                Row(Modifier.fillMaxWidth().padding(bottom = 18.dp), horizontalArrangement = Arrangement.Center) {
                    RoundSpeak(false, onRepeat, Modifier.testTag("flash-repeat"))
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ui.opts.indices.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { i ->
                                val (border, fill) = when {
                                    ui.tapped == i && ui.tappedOk -> Palette.green to Palette.greenLight
                                    ui.tapped == i -> Palette.red to Palette.redLight
                                    else -> Palette.lineDark to Color.White
                                }
                                Box(
                                    Modifier.weight(1f).defaultMinSize(minHeight = 58.dp).background(fill, RoundedCornerShape(16.dp))
                                        .border(2.dp, border, RoundedCornerShape(16.dp))
                                        .clickable(enabled = ui.tapped == null) { onTap(i) }.testTag("flash-opt-$i")
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        ui.opts[i].l,
                                        style = TextStyle(color = Palette.ink, fontFamily = AppFonts.arabic, fontSize = 44.sp, lineHeight = 44.sp * 1.35f, textDirection = TextDirection.Rtl, textAlign = TextAlign.Center),
                                    )
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Text(
                    "Record : ${ui.best}", color = Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                )
            }
        }
    }
}

@Composable
private fun FlashEnd(ui: FlashUi, onExit: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Mascot(if (ui.newRecord) MascotMood.FETE else MascotMood.HAPPY, Modifier.size(150.dp))
        Text(
            "${ui.score} lettre${if (ui.score > 1) "s" else ""} en une minute", Modifier.padding(top = 12.dp, bottom = 8.dp).testTag("flash-result"),
            color = Palette.ink, fontSize = 26.sp, fontWeight = FontWeight.Black, fontFamily = AppFonts.latin, textAlign = TextAlign.Center,
        )
        Text(
            (if (ui.newRecord) "Nouveau record !" else "Record : ${maxOf(ui.best, if (ui.full) ui.score else 0)}") + if (ui.xp > 0) " · ⚡ +${ui.xp} XP" else "",
            color = Palette.ink2, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = AppFonts.latin, textAlign = TextAlign.Center,
        )
        ChunkyButton("Continuer", onExit, Modifier.widthIn(max = 360.dp).fillMaxWidth().padding(top = 16.dp).testTag("flash-close"), kind = ButtonKind.GREEN)
    }
}
