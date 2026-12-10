package io.github.wael3rd.arabemaison.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.domain.Dates
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.engine.PathEngine
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.common.AppCard
import io.github.wael3rd.arabemaison.ui.common.Avatar
import io.github.wael3rd.arabemaison.ui.common.MascotPlaceholder
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.common.SyncLine
import io.github.wael3rd.arabemaison.ui.common.Title
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette

/** Ligue de la maison : XP de la semaine des profils de l'appareil. */
@Composable
fun LeagueTab() {
    val app = LocalApp.current
    val st by app.state.collectAsState()
    val content by app.content.collectAsState()
    val today = app.today()
    val wk = Dates.weekKey(today)
    val ranked = st.profiles.sortedByDescending { ProfileOps.weekXp(it, wk) }
    val left = Stats.leagueDaysLeft(today)
    val lw = Dates.weekKey(today.minusDays(7))
    val prev = st.profiles.sortedByDescending { ProfileOps.weekXp(it, lw) }.firstOrNull()?.takeIf { ProfileOps.weekXp(it, lw) > 0 }
    val medals = listOf("🥇", "🥈", "🥉")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                MascotPlaceholder(size = 90.dp, mood = io.github.wael3rd.arabemaison.ui.lesson.MascotMood.WOW)
                Title("Ligue de la maison", size = 24)
                Muted("Classement des XP de la semaine · fin dans $left jour${if (left > 1) "s" else ""}", align = TextAlign.Center)
            }
        }
        items(ranked.size) { i ->
            val p = ranked[i]
            val mine = p.id == st.currentId
            AppCard(Modifier.testTag("league-${p.name}"), background = if (mine) Palette.blueLight else Palette.card, border = if (mine) Palette.blue else Palette.line, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(medals.getOrNull(i) ?: "${i + 1}", Modifier.padding(end = 2.dp), fontSize = 24.sp, color = Palette.ink2, fontWeight = FontWeight.Black)
                    Avatar(p.avatar, p.color, 44.dp)
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 17.sp)
                        Muted("${content?.let { PathEngine.whereIs(it, p) } ?: ""} · ⚡ ${p.xp} XP au total", size = 12)
                    }
                    Text("⚡ ${ProfileOps.weekXp(p, wk)} XP", color = Palette.goldDark, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 16.sp)
                }
            }
        }
        item { SyncLine() }
        if (prev != null) item {
            Muted("Semaine dernière : 🏆 ${prev.name} avec ${ProfileOps.weekXp(prev, lw)} XP", Modifier.fillMaxWidth(), align = TextAlign.Center)
        }
        item { Box(Modifier.padding(bottom = 12.dp)) }
    }
}
