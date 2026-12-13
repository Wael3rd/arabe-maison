package io.github.wael3rd.arabemaison.ui.lesson

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import io.github.wael3rd.arabemaison.domain.engine.Exercise
import io.github.wael3rd.arabemaison.domain.model.Settings
import io.github.wael3rd.arabemaison.ui.common.ArText
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion
import io.github.wael3rd.arabemaison.ui.theme.Palette
import kotlinx.coroutines.delay

/**
 * Écran de leçon. CONTRAT : signature figée (la navigation l'appelle).
 * [nodeId] : étape du parcours, ou null avec [practice] = true pour l'entraînement.
 * [onExit] : retour au parcours (leçon finie ou quittée).
 */
@Composable
fun LessonScreen(nodeId: String?, practice: Boolean, onExit: () -> Unit) {
    val vm: LessonViewModel = hiltViewModel()
    LaunchedEffect(nodeId, practice) { vm.start(nodeId, practice) }
    val ui by vm.ui.collectAsState()
    val settings by vm.settings.collectAsState()
    LaunchedEffect(ui.phase) { if (ui.phase == Phase.EXITED) onExit() }
    LessonContent(vm, ui, settings, onExit)
}

/** Une étape de l'alphabet ([step] : index dans Alphabet.ETAPES), jouée dans le même écran de leçon. */
@Composable
fun AlphabetLessonScreen(step: Int, onExit: () -> Unit) {
    val vm: LessonViewModel = hiltViewModel()
    LaunchedEffect(step) { vm.startAbc(step) }
    val ui by vm.ui.collectAsState()
    val settings by vm.settings.collectAsState()
    LaunchedEffect(ui.phase) { if (ui.phase == Phase.EXITED) onExit() }
    LessonContent(vm, ui, settings, onExit)
}

@Composable
private fun LessonContent(vm: LessonViewModel, ui: LessonUi, settings: Settings, onExit: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Palette.bg)) {
        when (ui.phase) {
            Phase.LOADING, Phase.EXITED -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Palette.green) }
            Phase.EMPTY -> Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Mascot(MascotMood.SAD, Modifier.size(120.dp))
                Text("Pas encore d'exercices ici", color = Palette.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(vertical = 16.dp))
                ChunkyButton("Retour", onExit, kind = ButtonKind.BLUE)
            }
            Phase.PLAYING -> PlayingView(vm, ui, settings)
            Phase.DONE -> DoneScreen(ui.result!!, onExit)
            Phase.FAILED -> FailScreen(ui.waitMin, onExit)
        }
    }
}

@Composable
private fun PlayingView(vm: LessonViewModel, ui: LessonUi, settings: Settings) {
    val reduce = LocalReduceMotion.current
    val talker = remember(vm, settings.karaoke) { Talker(vm.speaker, settings.karaoke) }
    DisposableEffect(talker) { onDispose { talker.stop() } }
    BackHandler { vm.requestQuit() }

    val ctx = ExerciseCtx(
        talker = talker, feedback = vm.feedback, settings = settings, speech = vm.speech,
        verdict = ui.banner?.ok, meaning = vm::meaningOf, onAnswer = vm::setAnswer,
        onMatchPair = vm::matchPair, onMatchDone = vm::matchFinished, onSkip = vm::skip,
        onCantSpeak = vm::cantSpeak, onCantListen = vm::cantListen, onView = vm::setView,
    )

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            TopBar(ui, onQuit = vm::requestQuit)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = Slot(ui.exercise, ui.key),
                    transitionSpec = {
                        if (reduce) fadeIn(tween(150)) togetherWith fadeOut(tween(100))
                        else (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(260))) togetherWith (slideOutHorizontally(tween(200)) { -it / 3 } + fadeOut(tween(160)))
                    },
                    label = "exercise",
                ) { slot ->
                    val ex = slot.ex
                    if (ex != null) key(slot.key) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
                            ExerciseView(ex, ctx)
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
                ComboBanner(ui.comboBanner, reduce, vm::clearComboBanner)
            }
            if (!ui.footerHidden) Footer(ui, onMain = vm::onMain)
        }
        if (ui.confirmQuit) {
            AlertDialog(
                onDismissRequest = vm::cancelQuit,
                title = { Text("Quitter la leçon ?", fontWeight = FontWeight.ExtraBold) },
                text = { Text("Tes réponses déjà données sont gardées, mais la leçon ne sera pas validée.") },
                confirmButton = { TextButton(onClick = vm::confirmQuit) { Text("Quitter", color = Palette.red, fontWeight = FontWeight.Bold) } },
                dismissButton = { TextButton(onClick = vm::cancelQuit) { Text("Continuer", fontWeight = FontWeight.Bold) } },
            )
        }
    }
}

private data class Slot(val ex: Exercise?, val key: Int)

@Composable
private fun TopBar(ui: LessonUi, onQuit: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(36.dp).clickable(onClick = onQuit), contentAlignment = Alignment.Center) {
            Text("✕", color = Palette.ink3, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.weight(1f).height(16.dp).background(Palette.line, CircleShape)) {
            val p by androidx.compose.animation.core.animateFloatAsState(ui.progress, tween(300), label = "bar")
            Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(16.dp).background(Palette.green, CircleShape))
        }
        if (ui.heartsOn) Text("❤️ ${ui.hearts}", color = Palette.red, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
    }
}

@Composable
private fun ComboBanner(combo: Int?, reduce: Boolean, onGone: () -> Unit) {
    LaunchedEffect(combo) { if (combo != null) { delay(1400); onGone() } }
    Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visible = combo != null,
            enter = if (reduce) fadeIn() else slideInVertically { -it } + fadeIn(),
            exit = fadeOut(),
        ) {
            Surface(shape = RoundedCornerShape(20.dp), color = Palette.orange, shadowElevation = 6.dp) {
                Text("🔥 ${combo ?: 0} bonnes réponses d'affilée !", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
            }
        }
    }
}

private fun hasArabic(s: String) = s.any { it.code in 0x0600..0x06FF }

@Composable
private fun Footer(ui: LessonUi, onMain: () -> Unit) {
    val b = ui.banner
    val bg = when { b == null -> Color.White; b.ok -> Palette.greenLight; else -> Palette.redLight }
    Column(Modifier.fillMaxWidth().background(bg).padding(horizontal = 20.dp, vertical = 14.dp)) {
        if (b != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (b.ok) "✅" else "❌", fontSize = 30.sp)
                Column(Modifier.weight(1f)) {
                    val tint = if (b.ok) Palette.greenDark else Palette.redDark
                    if (hasArabic(b.title)) ArText(b.title, size = 24.sp, color = tint, weight = FontWeight.Bold, align = TextAlign.Start)
                    else Text(b.title, color = tint, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, fontFamily = AppFonts.latin)
                    b.sub?.let { Text(it, color = Palette.ink2, fontSize = 14.sp) }
                    if (b.solution.isNotBlank()) {
                        if (b.solutionArabic && b.solutionHits.isNotEmpty()) ArHits(b.solution, b.solutionHits, size = 26.sp, color = Palette.ink, align = TextAlign.Start)
                        else if (b.solutionArabic) ArText(b.solution, size = 24.sp, color = tint, align = TextAlign.Start)
                        else Text(b.solution, color = tint, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (b.solutionNote.isNotBlank()) Text(b.solutionNote, color = tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        ChunkyButton(
            ui.checkLabel, onMain, Modifier.fillMaxWidth(),
            kind = if (b != null && !b.ok) ButtonKind.RED else ButtonKind.GREEN, enabled = ui.canCheck,
        )
    }
}
