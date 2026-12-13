@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.wael3rd.arabemaison.ui.lesson

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.alpha
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.audio.SpeechException
import io.github.wael3rd.arabemaison.audio.SpeechMessages
import io.github.wael3rd.arabemaison.content.DialogueLine
import io.github.wael3rd.arabemaison.content.Word
import io.github.wael3rd.arabemaison.domain.engine.Answer
import io.github.wael3rd.arabemaison.domain.engine.Exercise
import io.github.wael3rd.arabemaison.domain.text.ArabicText
import io.github.wael3rd.arabemaison.domain.text.SpeechMatch
import io.github.wael3rd.arabemaison.ui.common.ArText
import io.github.wael3rd.arabemaison.ui.common.Dual
import io.github.wael3rd.arabemaison.ui.common.DualSwitch
import io.github.wael3rd.arabemaison.ui.common.rememberDual
import androidx.compose.ui.platform.testTag
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Aiguille vers l'exercice demandé. À appeler dans `key(ui.key)` : chaque exercice repart d'un état neuf. */
@Composable
fun ExerciseView(ex: Exercise, ctx: ExerciseCtx) {
    when (ex) {
        is Exercise.Intro -> IntroEx(ex, ctx)
        is Exercise.PickAr -> PickArEx(ex, ctx)
        is Exercise.PickFr -> PickFrEx(ex, ctx)
        is Exercise.Listen -> ListenEx(ex, ctx)
        is Exercise.Read -> ReadEx(ex, ctx)
        is Exercise.Tn2Std -> Tn2StdEx(ex, ctx)
        is Exercise.Std2Tn -> Std2TnEx(ex, ctx)
        is Exercise.Match -> MatchEx(ex, ctx)
        is Exercise.Spell -> SpellEx(ex, ctx)
        is Exercise.Speak -> SpeakEx(ex, ctx)
        is Exercise.BuildAr -> BuildArEx(ex, ctx)
        is Exercise.BuildFr -> BuildFrEx(ex, ctx)
        is Exercise.Fill -> FillEx(ex, ctx)
        is Exercise.TnLine -> TnLineEx(ex, ctx)
        is Exercise.Abc -> AbcExerciseView(ex.q, ctx)
    }
}

private val MutedStyleColor = Palette.ink2

@Composable
private fun Lat(text: String, ctx: ExerciseCtx, size: Int = 15) {
    if (ctx.settings.showLat && text.isNotBlank()) Text(text, color = MutedStyleColor, fontSize = size.sp, fontFamily = AppFonts.latin, textAlign = TextAlign.Center)
}

// ---------------------------------------------------------------- choix

/** Liste ou grille d'options ; une seule choisie. [item] dessine l'option [i]. */
@Composable
internal fun ChoiceEx(
    ctx: ExerciseCtx, n: Int, grid: Boolean, onTap: (Int) -> Unit = {}, bubble: (Int) -> String? = { null },
    item: @Composable androidx.compose.foundation.layout.BoxScope.(Int) -> Unit,
) {
    var chosen by remember { mutableIntStateOf(-1) }
    val pick: (Int) -> Unit = { i ->
        if (!ctx.locked) {
            chosen = i; ctx.feedback.tap(); onTap(i); ctx.onAnswer(Answer.Choice(i))
        }
    }
    if (grid) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            (0 until n).chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { i -> ChoiceCard(chosen == i, ctx, { pick(i) }, Modifier.weight(1f), bubble(i)) { item(i) } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            (0 until n).forEach { i -> ChoiceCard(chosen == i, ctx, { pick(i) }, Modifier.fillMaxWidth(), bubble(i)) { item(i) } }
        }
    }
}

@Composable
private fun NumberedText(i: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.size(28.dp).border(2.dp, Palette.lineDark, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            Text("${i + 1}", color = Palette.ink2, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Spacer(Modifier.size(12.dp))
        Text(text, color = Palette.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = AppFonts.latin)
    }
}

@Composable
private fun IntroEx(ex: Exercise.Intro, ctx: ExerciseCtx) {
    val w = ex.w
    // Bascule « Littéraire | Tunisien » dans la carte (js/engine.js intro) : écriture, lecture, couleur et voix.
    val hasTn = w.tn.isNotEmpty()
    val dual = rememberDual(Dual.mode(ctx.settings), ctx.onView)
    val mode = if (hasTn) dual.mode else Dual.AR
    val shown = if (mode == Dual.TN) w.tn else w.ar
    val shownLat = if (mode == Dual.TN) w.tnLat else w.lat
    LaunchedEffectOnce { ctx.onAnswer(Answer.Seen) }
    // Lecture automatique du texte affiché à l'arrivée seulement : basculer lit déjà l'autre langue.
    val first = remember { shown }
    LaunchedEffectOnce { delay(250); ctx.talker.say(first) }
    val reduce = io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion.current
    val dc by animateColorAsState(Dual.color(mode), androidx.compose.animation.core.tween(if (reduce) 0 else 250), label = "dc")
    val dbg by animateColorAsState(if (hasTn) Dual.background(mode) else Color.White, androidx.compose.animation.core.tween(if (reduce) 0 else 250), label = "dbg")
    Column {
        ExTitle("Nouveau mot")
        val shape = RoundedCornerShape(if (hasTn) 24.dp else 20.dp)
        Column(
            Modifier.fillMaxWidth().background(dbg, shape)
                .border(if (hasTn) 3.dp else 2.dp, if (hasTn) dc else Palette.line, shape)
                .padding(horizontal = 20.dp, vertical = if (hasTn) 14.dp else 20.dp).testTag("intro-card"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (hasTn) DualSwitch(mode, { m -> dual.select(m); ctx.talker.say(if (m == Dual.TN) w.tn else w.ar) }, Modifier.padding(bottom = 6.dp))
            if (w.emoji.isNotEmpty()) Text(w.emoji, fontSize = 56.sp)
            KText(shown, ctx, Modifier.testTag("intro-ar"), size = 48.sp, color = dc)
            if (ctx.settings.showLat && shownLat.isNotBlank()) {
                Text(shownLat, color = dc, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = AppFonts.latin, textAlign = TextAlign.Center)
            }
            Text(w.fr, color = Palette.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 10.dp))
            SpeakButtons(shown, ctx, Modifier.padding(top = 16.dp))
            if (w.note.isNotEmpty()) Text(w.note, color = Palette.ink2, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp), textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun LaunchedEffectOnce(block: suspend () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(Unit) { block() }
}

@Composable
private fun PickArEx(ex: Exercise.PickAr, ctx: ExerciseCtx) {
    Column {
        ExTitle("Lequel veut dire « ${ex.w.fr} » ?")
        // Pas de bulle de sens ici : elle donnerait la réponse.
        ChoiceEx(ctx, ex.opts.size, grid = ex.pic, onTap = { ctx.talker.say(ex.opts[it].ar) }) { i ->
            val o = ex.opts[i]
            if (ex.pic) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(o.emoji, fontSize = 44.sp)
                    KText(o.ar, ctx, size = 26.sp)
                    Lat(o.lat, ctx, 13)
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp).border(2.dp, Palette.lineDark, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", color = Palette.ink2, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        KText(o.ar, ctx, size = 28.sp)
                        Lat(o.lat, ctx, 13)
                    }
                    Spacer(Modifier.size(28.dp))
                }
            }
        }
    }
}

@Composable
private fun PickFrEx(ex: Exercise.PickFr, ctx: ExerciseCtx) {
    AutoRead(ex.w.ar, ctx)
    Column {
        ExTitle("Que veut dire ce mot ?")
        Prompt(MascotMood.WOW) {
            RoundSpeak(false, { ctx.talker.say(ex.w.ar) })
            Column(horizontalAlignment = Alignment.CenterHorizontally) { KText(ex.w.ar, ctx, size = 32.sp); Lat(ex.w.lat, ctx) }
        }
        ChoiceEx(ctx, ex.opts.size, grid = false) { i -> NumberedText(i, ex.opts[i].fr) }
    }
}

@Composable
private fun ListenEx(ex: Exercise.Listen, ctx: ExerciseCtx) {
    AutoRead(ex.w.ar, ctx, 300)
    Column {
        ExTitle("Écoute et choisis ce que tu entends")
        Row(Modifier.fillMaxWidth().padding(bottom = 18.dp), horizontalArrangement = Arrangement.Center) { SpeakButtons(ex.w.ar, ctx) }
        ChoiceEx(ctx, ex.opts.size, grid = true, bubble = { ex.opts[it].fr.ifBlank { null } }) { i ->
            KText(ex.opts[i].ar, ctx, size = 28.sp)
        }
        if (!ctx.locked) LinkButton("Je ne peux pas écouter maintenant", ctx.onCantListen)
    }
}

@Composable
private fun ReadEx(ex: Exercise.Read, ctx: ExerciseCtx) {
    Column {
        ExTitle("Comment ça se lit ?")
        Prompt(MascotMood.WOW) { KText(ex.w.ar, ctx, size = 34.sp) }
        // Après la vérification, on fait entendre le mot.
        androidx.compose.runtime.LaunchedEffect(ctx.verdict) { if (ctx.verdict != null) ctx.talker.say(ex.w.ar) }
        ChoiceEx(ctx, ex.opts.size, grid = true) { i ->
            Text(ex.opts[i].lat, color = Palette.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Tn2StdEx(ex: Exercise.Tn2Std, ctx: ExerciseCtx) {
    val w = ex.w
    AutoRead(if (ctx.settings.speakTn && w.tn.isNotEmpty()) w.tn else null, ctx)
    Column {
        ExTitle("Papa dit en tunisien… et en arabe standard ?")
        Prompt(MascotMood.REFLECHIT) {
            Text("🇹🇳", fontSize = 24.sp)
            Text(w.tnLat, color = Palette.ink, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
            if (w.tn.isNotEmpty()) KText(w.tn, ctx, size = 26.sp)
        }
        ChoiceEx(ctx, ex.opts.size, grid = true, onTap = { ctx.talker.say(ex.opts[it].ar) }, bubble = { ex.opts[it].fr.ifBlank { null } }) { i ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) { KText(ex.opts[i].ar, ctx, size = 26.sp); Lat(ex.opts[i].lat, ctx, 13) }
        }
    }
}

@Composable
private fun Std2TnEx(ex: Exercise.Std2Tn, ctx: ExerciseCtx) {
    val w = ex.w
    Column {
        ExTitle("Comment on le dit à la maison, en tunisien ?")
        Prompt(MascotMood.WOW) {
            RoundSpeak(false, { ctx.talker.say(w.ar) })
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                KText(w.ar, ctx, size = 30.sp)
                Text("(${w.fr})", color = Palette.ink2, fontSize = 14.sp)
            }
        }
        ChoiceEx(ctx, ex.opts.size, grid = true) { i ->
            Text("🇹🇳 ${ex.opts[i].tnLat}", color = Palette.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun FillEx(ex: Exercise.Fill, ctx: ExerciseCtx) {
    var chosen by remember { mutableStateOf<String?>(null) }
    Column {
        ExTitle("Complète la phrase")
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            FlowRow(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.Center) {
                ex.toks.forEachIndexed { i, t ->
                    if (i == ex.idx) {
                        Box(Modifier.defaultMinSize(minWidth = 64.dp, minHeight = 44.dp).border(2.dp, Palette.lineDark, RoundedCornerShape(10.dp)).background(Palette.blueLight.copy(alpha = if (chosen == null) 0f else 1f), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                            chosen?.let { ArText(it, size = 26.sp) }
                        }
                    } else ArText(t, size = 26.sp)
                }
            }
        }
        Text(ex.line.fr, color = Palette.ink2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
        ChoiceEx(ctx, ex.opts.size, grid = true, onTap = { chosen = ex.opts[it]; ctx.talker.say(ex.opts[it]) }, bubble = { ctx.meaning(ex.opts[it]) }) { i ->
            KText(ex.opts[i], ctx, size = 26.sp)
        }
    }
}

@Composable
private fun TnLineEx(ex: Exercise.TnLine, ctx: ExerciseCtx) {
    AutoRead(if (ctx.settings.speakTn && ex.line.tn.isNotEmpty()) ex.line.tn else null, ctx)
    Column {
        ExTitle("Papa te dit ça en tunisien. Ça veut dire ?")
        Prompt(MascotMood.REFLECHIT, who = speakerOf(ex.line), speaking = ctx.talker.isSpeaking(ex.line.tn)) {
            Text("🇹🇳", fontSize = 24.sp)
            Text(ex.line.tnLat, color = Palette.ink, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        }
        ChoiceEx(ctx, ex.opts.size, grid = false) { i -> NumberedText(i, ex.opts[i].fr) }
    }
}

// ---------------------------------------------------------------- paires

private const val NONE = 0
private const val SEL = 1
private const val OK = 2
private const val BAD = 3
private const val GONE = 4

@Composable
private fun MatchEx(ex: Exercise.Match, ctx: ExerciseCtx) {
    val left = remember { ex.pairs.shuffled() }
    val right = remember { ex.pairs.shuffled() }
    val status = remember { mutableStateMapOf<String, Int>() }
    var sel by remember { mutableStateOf<String?>(null) }
    var remaining by remember { mutableIntStateOf(ex.pairs.size) }
    val scope = rememberCoroutineScope()
    val byId = remember { ex.pairs.associateBy { it.id } }

    fun tap(side: Char, id: String) {
        val key = "$side$id"
        val st = status[key] ?: NONE
        if (st == GONE || st == OK || st == BAD) return
        if (side == 'l') byId[id]?.let { ctx.talker.say(it.ar) }
        val s = sel
        if (s == null || s[0] == side) {
            if (s != null) status[s] = NONE
            status[key] = SEL; sel = key; ctx.feedback.tap()
            return
        }
        sel = null
        val a = s
        if (a.substring(1) == id) {
            ctx.feedback.tap()
            status[a] = OK; status[key] = OK
            ctx.onMatchPair(id, true)
            remaining--
            scope.launch {
                delay(250); status[a] = GONE; status[key] = GONE
                if (remaining == 0) { delay(450); ctx.onMatchDone() }
            }
        } else {
            ctx.feedback.bad()
            status[a] = BAD; status[key] = BAD
            ctx.onMatchPair(id, false)
            scope.launch { delay(450); status[a] = NONE; status[key] = NONE }
        }
    }

    @Composable
    fun cell(side: Char, w: Word, label: @Composable () -> Unit) {
        val st = status["$side${w.id}"] ?: NONE
        val border by animateColorAsState(
            when (st) { SEL -> Palette.blue; OK -> Palette.green; BAD -> Palette.red; else -> Palette.lineDark }, label = "pair",
        )
        val fill by animateColorAsState(
            when (st) { SEL -> Palette.blueLight; OK -> Palette.greenLight; BAD -> Palette.redLight; else -> Color.White }, label = "pairfill",
        )
        if (st == GONE) {
            // Même taille que la carte disparue : les autres cartes ne bougent pas sous le doigt de l'enfant.
            Box(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 58.dp).alpha(0f)
                    .clearAndSetSemantics {}.padding(10.dp),
                contentAlignment = Alignment.Center,
            ) { label() }
        } else {
            Box(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 58.dp)
                    .background(fill, RoundedCornerShape(16.dp)).border(2.dp, border, RoundedCornerShape(16.dp))
                    .clickable { tap(side, w.id) }.padding(10.dp),
                contentAlignment = Alignment.Center,
            ) { label() }
        }
    }

    Column {
        ExTitle(if (ex.tn) "Associe le standard et le tunisien" else "Associe les paires")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                left.forEach { w -> cell('l', w) { KText(w.ar, ctx, size = 26.sp) } }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                right.forEach { w ->
                    cell('r', w) {
                        Text(if (ex.tn) "🇹🇳 ${w.tnLat}" else w.fr, color = Palette.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- lettres et tuiles

@Composable
private fun Tile(text: String, arabic: Boolean, onClick: () -> Unit, used: Boolean = false) {
    Box(
        Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .background(if (used) Palette.line else Color.White, RoundedCornerShape(12.dp))
            .border(2.dp, if (used) Palette.line else Palette.lineDark, RoundedCornerShape(12.dp))
            .clickable(enabled = !used, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val alpha = if (used) 0f else 1f
        if (arabic) ArText(text, size = 26.sp, color = Palette.ink.copy(alpha = alpha))
        else Text(text, color = Palette.ink.copy(alpha = alpha), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Ligne de réponse (toucher une tuile la retire) et banque (toucher une tuile l'ajoute). */
@Composable
private fun TilesBoard(bank: List<String>, arabic: Boolean, ctx: ExerciseCtx, speakOnPick: Boolean) {
    val picked = remember { mutableStateListOf<Int>() }
    val dir = if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    fun report() { ctx.onAnswer(if (picked.isEmpty()) null else Answer.Tiles(picked.toList())) }
    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        Column(Modifier.fillMaxWidth()) {
            FlowRow(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 120.dp).padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                picked.forEach { i ->
                    Tile(bank[i], arabic, onClick = {
                        if (!ctx.locked) { picked.remove(i); ctx.feedback.tap(); report() }
                    })
                }
            }
            Box(Modifier.fillMaxWidth().height(2.dp).background(Palette.line))
            Spacer(Modifier.height(18.dp))
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                bank.forEachIndexed { i, t ->
                    Tile(t, arabic, used = i in picked, onClick = {
                        if (!ctx.locked) {
                            ctx.feedback.tap(); if (speakOnPick) ctx.talker.say(t)
                            picked.add(i); report()
                        }
                    })
                }
            }
        }
    }
}

@Composable
private fun SpellEx(ex: Exercise.Spell, ctx: ExerciseCtx) {
    Column {
        ExTitle("Écris « ${ex.w.fr} » en arabe")
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.Center) { RoundSpeak(false, { ctx.talker.say(ex.w.ar) }) }
        TilesBoard(ex.bank, arabic = true, ctx = ctx, speakOnPick = false)
    }
}

/** Dialogues : le locuteur « ب » est Youssef, les autres sont Sarah. */
private fun speakerOf(line: DialogueLine): Who = if (line.who == "ب") Who.YOUSSEF else Who.SARAH

@Composable
private fun BuildArEx(ex: Exercise.BuildAr, ctx: ExerciseCtx) {
    AutoRead(if (ex.listen) ex.line.ar else null, ctx, 300)
    Column {
        if (ex.listen) {
            ExTitle("Écris ce que tu entends")
            Row(Modifier.fillMaxWidth().padding(bottom = 18.dp), horizontalArrangement = Arrangement.Center) { SpeakButtons(ex.line.ar, ctx) }
        } else {
            ExTitle("Traduis cette phrase")
            Prompt(MascotMood.REFLECHIT, who = speakerOf(ex.line)) { Text(ex.line.fr, color = Palette.ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
        }
        TilesBoard(ex.bank, arabic = true, ctx = ctx, speakOnPick = true)
        if (ex.listen && !ctx.locked) LinkButton("Je ne peux pas écouter maintenant", ctx.onCantListen)
    }
}

@Composable
private fun BuildFrEx(ex: Exercise.BuildFr, ctx: ExerciseCtx) {
    AutoRead(ex.line.ar, ctx)
    Column {
        ExTitle("Traduis cette phrase")
        Prompt(MascotMood.WOW, who = speakerOf(ex.line), speaking = ctx.talker.isSpeaking(ex.line.ar)) {
            RoundSpeak(false, { ctx.talker.say(ex.line.ar) })
            KText(ex.line.ar, ctx, size = 26.sp)
        }
        TilesBoard(ex.bank, arabic = false, ctx = ctx, speakOnPick = false)
    }
}

// ---------------------------------------------------------------- micro

@Composable
private fun SpeakEx(ex: Exercise.Speak, ctx: ExerciseCtx) {
    val t = ex.target
    var msg by remember { mutableStateOf("Appuie sur le micro, puis lis la phrase.") }
    var listening by remember { mutableStateOf(false) }
    var best by remember { mutableStateOf<SpeechMatch?>(null) }
    var tries by remember { mutableIntStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    fun listen() {
        job = scope.launch {
            listening = true; msg = "Je t'écoute…"
            ctx.talker.stop() // la voix de l'appli ne doit pas être entendue par le micro
            try {
                val alts = ctx.speech.listen("ar-SA")
                if (alts.isEmpty()) {
                    msg = SpeechMessages.forCode("no-speech")
                } else {
                    tries++
                    val r = ArabicText.speechMatch(alts, t.ar, t.lat)
                    val b = best
                    // on garde le meilleur essai
                    if (b == null || (r.ok && !b.ok) || (r.ok == b.ok && r.score > b.score)) best = r
                    val keep = best!!
                    msg = if (keep.ok) "Bravo ! J'ai entendu : ${r.heard}" else "J'ai entendu : ${r.heard}${if (tries < 3) " · Tu peux réessayer." else ""}"
                    ctx.onAnswer(Answer.Spoken(keep.ok))
                    if (keep.ok) ctx.feedback.tap()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpeechException) {
                msg = SpeechMessages.forCode(e.code)
                // micro refusé ou absent : l'exercice se passe sans pénalité
                if (e.code == "not-allowed" || e.code == "audio-capture") { listening = false; ctx.onSkip(); return@launch }
            } catch (e: Exception) {
                msg = SpeechMessages.forCode(e.message ?: "?")
            }
            listening = false
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) listen() else ctx.onSkip() // refusé : on passe sans pénalité
    }

    fun onMic() {
        when {
            listening -> ctx.speech.stop()
            !ctx.speech.available -> ctx.onSkip()
            !ctx.speech.hasPermission() -> permission.launch(Manifest.permission.RECORD_AUDIO)
            else -> listen()
        }
    }

    Column(Modifier.fillMaxWidth()) {
        ExTitle("Lis à voix haute")
        Prompt(MascotMood.REFLECHIT) {
            RoundSpeak(false, { ctx.talker.say(t.ar) })
            KText(t.ar, ctx, size = 30.sp)
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(84.dp).background(if (listening) Palette.red else Palette.blue, CircleShape).clickable(enabled = !ctx.locked) { onMic() },
                contentAlignment = Alignment.Center,
            ) { Text("🎤", fontSize = 36.sp) }
        }
        Text(msg, color = Palette.ink2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        if (!ctx.locked) LinkButton("Je ne peux pas parler maintenant", ctx.onCantSpeak)
    }
}
