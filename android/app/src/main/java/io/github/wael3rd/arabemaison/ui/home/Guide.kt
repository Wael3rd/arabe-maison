package io.github.wael3rd.arabemaison.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.wael3rd.arabemaison.content.CourseUnit
import io.github.wael3rd.arabemaison.content.DialogueLine
import io.github.wael3rd.arabemaison.content.Word
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.common.AppCard
import io.github.wael3rd.arabemaison.ui.common.AppSheet
import io.github.wael3rd.arabemaison.ui.common.ArText
import io.github.wael3rd.arabemaison.ui.common.Dual
import io.github.wael3rd.arabemaison.ui.common.DualState
import io.github.wael3rd.arabemaison.ui.common.DualSwitch
import io.github.wael3rd.arabemaison.ui.common.rememberDual
import io.github.wael3rd.arabemaison.ui.lesson.KText
import io.github.wael3rd.arabemaison.ui.lesson.Talker
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.common.SectionTitle
import io.github.wael3rd.arabemaison.ui.common.Title
import io.github.wael3rd.arabemaison.ui.common.pressable
import io.github.wael3rd.arabemaison.ui.text.CahierList
import io.github.wael3rd.arabemaison.ui.text.MarkdownText
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette

/** Textes des pages du cahier (js/app.js CAHIER_T) : jeudi et samedi. */
data class CahierInfo(val icon: String, val title: String, val hint: String)

val CAHIER_INFO = mapOf(
    "jeudi" to CahierInfo("✍️", "Page du jeudi", "Séance d'écriture : environ 15 min. Tout s'écrit en arabe standard."),
    "samedi" to CahierInfo("📒", "Page du samedi", "À faire à la fin de la séance, en 5 min : pendant la séance, le cahier reste fermé."),
)

/** Bouton 🔊 : lit l'arabe avec la voix de l'appareil (avec le karaoké si [talker]). 48 dp au minimum. */
@Composable
fun SpeakButton(text: String, slow: Boolean = false, modifier: Modifier = Modifier, talker: Talker? = null) {
    val app = LocalApp.current
    Box(
        modifier.width(48.dp).pressable({ if (talker != null) talker.say(text, slow) else app.speaker.speak(text, slow = slow) })
            .semantics { contentDescription = if (slow) "Réécouter doucement" else "Écouter" },
        contentAlignment = Alignment.Center,
    ) { Text(if (slow) "🐢" else "🔊", fontSize = 22.sp) }
}

/**
 * Une ligne de liste bilingue (js/dual.js) : bord, écriture et voix dans la langue choisie ([mode]) ; une ligne
 * sans tunisien reste en littéraire. Les 🔊 lisent le texte affiché, avec le karaoké sur ce texte.
 */
@Composable
private fun DualLine(
    mode: String, talker: Talker, ar: String, lead: @Composable RowScope.() -> Unit, center: @Composable RowScope.(String) -> Unit,
    slowButton: Boolean, tag: String, arWeight: Float? = null, arSize: Int = 26,
) {
    val dc = Dual.color(mode)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Une phrase arabe longue passe à la ligne au lieu d'écraser le français (au plus la moitié de la ligne).
        val arMax = maxWidth * 0.5f
        Row(
            Modifier.fillMaxWidth().drawBehind { drawRect(dc, size = Size(6.dp.toPx(), size.height)) }
                .padding(start = 6.dp).padding(vertical = 4.dp).testTag("dual-row-$tag"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            lead()
            center(mode)
            KText(
                ar, talker, (if (arWeight != null) Modifier.weight(arWeight) else Modifier.widthIn(max = arMax)).padding(horizontal = 4.dp),
                size = arSize.sp, color = dc, align = if (arWeight != null) TextAlign.End else TextAlign.Center,
            )
            SpeakButton(ar, talker = talker)
            if (slowButton) SpeakButton(ar, slow = true, talker = talker)
        }
    }
}

/** Ligne de vocabulaire bilingue (« Mes mots », guide) : [mode] "ar" ou "tn", [extra] ajouté sous la lecture (points de force). */
@Composable
fun DualVocabRow(w: Word, mode: String, talker: Talker, extra: String = "", slowButton: Boolean = false) {
    val m = if (w.tn.isNotEmpty()) mode else Dual.AR
    val ar = if (m == Dual.TN) w.tn else w.ar
    DualLine(
        m, talker, ar, slowButton = slowButton, tag = w.id,
        lead = { Text(w.emoji.ifEmpty { " " }, Modifier.width(40.dp), fontSize = 26.sp, textAlign = TextAlign.Center) },
        center = {
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(w.fr, color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                val lat = if (m == Dual.TN) w.tnLat else w.lat
                val small = listOf(lat, extra).filter { it.isNotBlank() }.joinToString(" ")
                if (small.isNotBlank()) Text(small, color = Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        },
    )
}

/** Réplique de dialogue bilingue (guide) : le tunisien vient des enregistrements, sa lecture latine ne s'affiche qu'en tunisien. */
@Composable
fun DualDialogueRow(l: DialogueLine, mode: String, talker: Talker) {
    val m = if (l.tn.isNotEmpty()) mode else Dual.AR
    DualLine(
        m, talker, if (m == Dual.TN) l.tn else l.ar, slowButton = false, tag = "line-" + l.ar.hashCode(), arWeight = 1.1f, arSize = 22,
        lead = { Text(l.who, Modifier.width(32.dp), color = Palette.blueDark, fontFamily = AppFonts.arabic, fontWeight = FontWeight.Bold, fontSize = 20.sp, textAlign = TextAlign.Center) },
        center = {
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(l.fr, color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                if (m == Dual.TN && l.tnLat.isNotBlank()) Text(l.tnLat, color = Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        },
    )
}

/** Une ligne de vocabulaire : emoji, français, lecture, tunisien, arabe, 🔊. */
@Composable
fun VocabRow(w: Word, sub: String? = null, slowButton: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(w.emoji.ifEmpty { " " }, Modifier.width(40.dp), fontSize = 26.sp, textAlign = TextAlign.Center)
        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            Text(w.fr, color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            val small = sub ?: (w.lat + if (w.tnLat.isNotEmpty()) " · 🇹🇳 ${w.tnLat}" else "")
            if (small.isNotBlank()) Text(small, color = Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        ArText(w.ar, Modifier.padding(horizontal = 4.dp), size = 26.sp)
        SpeakButton(w.ar)
        if (slowButton) SpeakButton(w.ar, slow = true)
    }
}

@Composable
fun DialogueRow(l: DialogueLine) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(l.who, Modifier.width(32.dp), color = Palette.blueDark, fontFamily = AppFonts.arabic, fontWeight = FontWeight.Bold, fontSize = 20.sp, textAlign = TextAlign.Center)
        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            Text(l.fr, color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            if (l.tnLat.isNotBlank()) Text("🇹🇳 ${l.tnLat}", color = Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        ArText(l.ar, Modifier.weight(1.1f), size = 22.sp, align = TextAlign.End)
        SpeakButton(l.ar)
    }
}

@Composable
fun VocabList(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Palette.card, RoundedCornerShape(14.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) { content() }
}

/** Langue des listes (bascule commune à toute l'appli) et voix avec karaoké, pour un écran hors leçon. */
@Composable
fun rememberListDual(): Pair<DualState, Talker> {
    val app = LocalApp.current
    val settings = app.state.collectAsState().value.settings
    val dual = rememberDual(Dual.mode(settings)) { m -> app.launch { app.repo.updateSettings { it.copy(view = m) } } }
    val talker = remember(app.speaker, settings.karaoke) { Talker(app.speaker, settings.karaoke) }
    return dual to talker
}

/** Le guide d'une unité : objectif, notes, vocabulaire, dialogue, pages du cahier. */
@Composable
fun GuideSheet(u: CourseUnit, onDismiss: () -> Unit) {
    val (dual, talker) = rememberListDual()
    AppSheet(onDismiss) {
        Muted("GUIDE · UNITÉ ${u.num}", size = 13, color = Palette.ink2)
        Title("${u.icon} ${u.title}", size = 26)
        if (u.goal.isNotBlank()) MarkdownText(u.goal)
        if (u.notes.isNotBlank()) AppCard(background = Palette.blueLight, border = Palette.blueLight) { MarkdownText("💡 " + u.notes) }
        // Une bascule au-dessus des listes : elle change toutes les lignes.
        if (u.vocab.isNotEmpty() || u.dialogue.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) { DualSwitch(dual.mode, dual.select) }
        }
        if (u.vocab.isNotEmpty()) {
            SectionTitle("Vocabulaire")
            VocabList { u.vocab.forEach { DualVocabRow(it, dual.mode, talker) } }
        }
        if (u.dialogue.isNotEmpty()) {
            SectionTitle("Dialogue")
            VocabList { u.dialogue.forEach { DualDialogueRow(it, dual.mode, talker) } }
        }
        if (u.dialogueNote.isNotBlank()) MarkdownText(u.dialogueNote, color = Palette.ink2)
        for (day in listOf("jeudi", "samedi")) {
            val items = u.cahier[day]
            if (!items.isNullOrEmpty()) {
                val info = CAHIER_INFO.getValue(day)
                SectionTitle("${info.icon} Cahier : ${info.title.lowercase()}")
                Muted(info.hint)
                CahierList(items)
            }
        }
        ChunkyButton("Fermer", onDismiss, Modifier.fillMaxWidth().padding(top = 8.dp), kind = ButtonKind.GHOST)
    }
}

/** Ce qu'on écrit dans le cahier un jour donné. */
@Composable
fun CahierSheet(u: CourseUnit, day: String, onDismiss: () -> Unit) {
    val info = CAHIER_INFO[day] ?: return
    AppSheet(onDismiss) {
        Muted("UNITÉ ${u.num} · ${u.title}".uppercase(), size = 13)
        Title("${info.icon} Dans le cahier : ${info.title.lowercase()}", size = 24)
        Muted(info.hint)
        CahierList(u.cahier[day])
        ChunkyButton("Fermer", onDismiss, Modifier.fillMaxWidth().padding(top = 8.dp), kind = ButtonKind.GHOST)
    }
}
