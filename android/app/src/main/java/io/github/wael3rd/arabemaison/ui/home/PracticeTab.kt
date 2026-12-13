package io.github.wael3rd.arabemaison.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import io.github.wael3rd.arabemaison.ui.common.DualSwitch
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.content.CourseUnit
import io.github.wael3rd.arabemaison.content.Word
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.engine.SessionBuilder
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.common.AppCard
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.common.MascotPlaceholder
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.common.SectionTitle
import io.github.wael3rd.arabemaison.ui.common.Title
import io.github.wael3rd.arabemaison.ui.common.pressable
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette

/** Les mots à revoir : déjà essayés, force 0 ou 1 (« Mes erreurs »). */
fun mistakeWords(all: List<Word>, words: Map<String, io.github.wael3rd.arabemaison.domain.model.WordStat>): List<Word> =
    all.filter { w -> words[w.id]?.let { it.n > 0 && it.s <= 1 } == true }.sortedBy { words[it.id]?.s ?: 0 }

/** Entraîne-toi : entraînement personnalisé, mes mots, mes erreurs, guides des unités. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PracticeTab(onPractice: () -> Unit) {
    val app = LocalApp.current
    val st by app.state.collectAsState()
    val content by app.content.collectAsState()
    val c = content ?: return
    val me = st.me ?: return
    val pool = remember(c, me.done) { SessionBuilder.practicePool(c, me) }
    val sorted = remember(pool, me.words) { pool.sortedBy { me.words[it.id]?.s ?: 0 } }
    val strong = pool.count { ProfileOps.word(me, it.id).s >= 3 }
    val errors = remember(c, me.words) { mistakeWords(c.allWords, me.words) }
    var guide by remember { mutableStateOf<CourseUnit?>(null) }
    val (dual, talker) = rememberListDual()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        item {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    MascotPlaceholder(size = 72.dp)
                    Column(Modifier.weight(1f)) {
                        Title("Entraînement personnalisé", size = 20)
                        Muted("Les mots que tu connais le moins bien reviennent en priorité. Gagne ❤️ +1.", Modifier.padding(top = 4.dp, bottom = 10.dp), size = 14)
                        ChunkyButton("C'est parti", onPractice, kind = ButtonKind.BLUE, small = true, modifier = Modifier.testTag("practice-start"))
                    }
                }
            }
        }
        item { SectionTitle("Mes erreurs (${errors.size})") }
        if (errors.isEmpty()) item {
            Muted("Rien à revoir pour l'instant : bravo ! 🎉 Les mots où tu hésites apparaîtront ici.", Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
        } else {
            item { Muted("Les mots que tu as essayés et que tu connais encore peu. Réécoute-les, doucement aussi.", Modifier.padding(bottom = 6.dp), size = 14) }
            item {
                Column(Modifier.fillMaxWidth().background(Palette.card, RoundedCornerShape(14.dp)).padding(horizontal = 8.dp, vertical = 4.dp).testTag("errors-list")) {
                    errors.forEach { DualVocabRow(it, dual.mode, talker, extra = dots(me.words[it.id]?.s ?: 0), slowButton = true) }
                }
            }
        }
        item {
            // Titre et bascule « Littéraire | Tunisien » sur la même ligne (ils passent l'un sous l'autre si la place manque).
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SectionTitle("Mes mots ($strong/${pool.size} bien connus)", Modifier.align(Alignment.CenterVertically))
                DualSwitch(dual.mode, dual.select, Modifier.align(Alignment.CenterVertically).padding(bottom = 4.dp))
            }
        }
        items(sorted, key = { "w-" + it.id }) { w ->
            Box(Modifier.fillMaxWidth().background(Palette.card).padding(horizontal = 8.dp)) { DualVocabRow(w, dual.mode, talker, extra = dots(me.words[w.id]?.s ?: 0)) }
        }
        item { SectionTitle("Guides des unités") }
        items(c.units, key = { it.id }) { u ->
            AppCard(Modifier.padding(vertical = 4.dp), onClick = { guide = u }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(u.icon, fontSize = 26.sp)
                    Text("Unité ${u.num} · ${u.title}", Modifier.weight(1f), color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    Text("📘", fontSize = 22.sp)
                }
            }
        }
        item { Box(Modifier.padding(bottom = 16.dp)) }
    }
    guide?.let { GuideSheet(it) { guide = null } }
}

/** Force d'un mot en points : ●●●○○. */
fun dots(s: Int) = "●".repeat(s.coerceIn(0, 5)) + "○".repeat(5 - s.coerceIn(0, 5))
