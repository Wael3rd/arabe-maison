package io.github.wael3rd.arabemaison.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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

/** Bouton 🔊 : lit l'arabe avec la voix de l'appareil. 48 dp au minimum. */
@Composable
fun SpeakButton(text: String, slow: Boolean = false, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    Box(
        modifier.width(48.dp).pressable({ app.speaker.speak(text, slow = slow) }).semantics { contentDescription = if (slow) "Réécouter doucement" else "Écouter" },
        contentAlignment = Alignment.Center,
    ) { Text(if (slow) "🐢" else "🔊", fontSize = 22.sp) }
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

/** Le guide d'une unité : objectif, notes, vocabulaire, dialogue, pages du cahier. */
@Composable
fun GuideSheet(u: CourseUnit, onDismiss: () -> Unit) {
    AppSheet(onDismiss) {
        Muted("GUIDE · UNITÉ ${u.num}", size = 13, color = Palette.ink2)
        Title("${u.icon} ${u.title}", size = 26)
        if (u.goal.isNotBlank()) MarkdownText(u.goal)
        if (u.notes.isNotBlank()) AppCard(background = Palette.blueLight, border = Palette.blueLight) { MarkdownText("💡 " + u.notes) }
        if (u.vocab.isNotEmpty()) {
            SectionTitle("Vocabulaire")
            VocabList { u.vocab.forEach { VocabRow(it) } }
        }
        if (u.dialogue.isNotEmpty()) {
            SectionTitle("Dialogue")
            VocabList { u.dialogue.forEach { DialogueRow(it) } }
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
