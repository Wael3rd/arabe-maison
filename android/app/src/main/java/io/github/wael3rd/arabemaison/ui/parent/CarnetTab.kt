package io.github.wael3rd.arabemaison.ui.parent

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.content.Content
import io.github.wael3rd.arabemaison.content.CourseUnit
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.common.AppCard
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.common.SectionTitle
import io.github.wael3rd.arabemaison.ui.common.Title
import io.github.wael3rd.arabemaison.ui.common.pressable
import io.github.wael3rd.arabemaison.ui.home.CAHIER_INFO
import io.github.wael3rd.arabemaison.ui.text.CahierList
import io.github.wael3rd.arabemaison.ui.text.MarkdownText
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette

/** Texte markdown d'un tableau « Français | Arabe | Lecture | Tunisien » (comme le carnet de la PWA). */
fun vocabTable(u: CourseUnit): String =
    if (u.vocab.isEmpty()) "" else
        "| Français | Arabe standard | Lecture | Tunisien |\n| --- | --- | --- | --- |\n" +
            u.vocab.joinToString("\n") { w -> "| ${w.fr} | ${w.ar} | ${w.lat} | ${w.tn}${if (w.tnLat.isNotEmpty()) " (${w.tnLat})" else ""}${if (w.note.isNotEmpty()) " · ${w.note}" else ""} |" }

/** Le carnet de papa : tout le cours, en lecture. */
@Composable
fun CarnetTab() {
    val app = LocalApp.current
    val content by app.content.collectAsState()
    val st by app.state.collectAsState()
    val c = content ?: return
    var sel by rememberSaveable { mutableStateOf("guide") }
    var open by remember { mutableStateOf(false) }
    val options = listOf("guide" to "Mode d'emploi") + c.units.map { it.id to "Leçon ${it.num} · ${it.title}" } + ("annexes" to "Annexes")
    Box {
        AppCard(Modifier.pressable({ open = true }).testTag("carnet-select"), padding = 14.dp) {
            Text((options.firstOrNull { it.first == sel }?.second ?: "") + "  ▾", color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
        }
        DropdownMenu(open, { open = false }) {
            options.forEach { (k, l) -> DropdownMenuItem({ Text(l, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold) }, { sel = k; open = false }) }
        }
    }
    AppCard { CarnetBody(c, sel, st.profiles) }
}

@Composable
private fun CarnetBody(c: Content, sel: String, profiles: List<Profile>) {
    when (sel) {
        "guide" -> { Title("Mode d'emploi", size = 22); MarkdownText(c.guide) }
        "annexes" -> {
            Title("Annexes", size = 22)
            SectionTitle("Jeux réutilisables")
            MarkdownText("| Jeu | Règle | Matériel |\n| --- | --- | --- |\n" + c.games.joinToString("\n") { "| ${it.name} | ${it.rule} | ${it.material} |" })
            SectionTitle("Corrigés"); MarkdownText(c.corrections)
            SectionTitle("Lexique"); MarkdownText(c.lexique)
        }
        else -> {
            val u = c.units.firstOrNull { it.id == sel } ?: return
            Title("${u.icon} Leçon ${u.num} : ${u.title}", size = 22)
            MarkdownText(u.goal)
            if (u.vocab.isNotEmpty()) { SectionTitle("Vocabulaire"); MarkdownText(vocabTable(u)) }
            if (u.notes.isNotBlank()) MarkdownText(u.notes)
            if (u.dialogue.isNotEmpty()) {
                SectionTitle("Dialogue")
                MarkdownText(u.dialogue.joinToString("\n") { "- ${it.who} : ${it.ar} — ${it.fr}${if (it.tnLat.isNotEmpty()) " · 🇹🇳 ${it.tnLat}" else ""}" })
            }
            if (u.dialogueNote.isNotBlank()) MarkdownText(u.dialogueNote)
            if (u.exercises.isNotEmpty()) { SectionTitle("Exercices (cahier et oral)"); MarkdownText(u.exercises.mapIndexed { i, e -> "${i + 1}. $e" }.joinToString("\n")) }
            for (day in listOf("jeudi", "samedi")) if (!u.cahier[day].isNullOrEmpty()) {
                SectionTitle("${CAHIER_INFO.getValue(day).icon} Cahier : ${CAHIER_INFO.getValue(day).title.lowercase()}")
                CahierList(u.cahier[day])
            }
            if (u.parcours.isNotBlank()) { SectionTitle("Parcours de la semaine"); MarkdownText(u.parcours) }
            if (u.defi.isNotBlank()) { SectionTitle("Défi de la semaine"); MarkdownText(u.defi) }
            if (u.apres.isNotBlank()) { SectionTitle("Et après ?"); MarkdownText(u.apres) }
            SectionTitle("Progression des enfants")
            profiles.forEach { p ->
                val ws = u.vocab.map { p.words[it.id]?.s ?: 0 }
                val weak = u.vocab.filter { p.words[it.id]?.let { s -> s.s < 2 } == true }.joinToString(", ") { it.fr }
                Muted("${p.avatar} ${p.name} : ${ws.count { it >= 3 }}/${u.vocab.size} mots bien connus" + if (weak.isNotEmpty()) " · à revoir : $weak" else "", color = Palette.ink, modifier = Modifier.padding(vertical = 2.dp))
            }
            if (profiles.isEmpty()) Muted("Aucun profil pour l'instant.")
        }
    }
}
