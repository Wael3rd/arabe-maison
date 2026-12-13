package io.github.wael3rd.arabemaison.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.domain.Dates
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.common.AppCard
import io.github.wael3rd.arabemaison.ui.common.Avatar
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.common.SectionTitle
import io.github.wael3rd.arabemaison.ui.common.Title
import io.github.wael3rd.arabemaison.ui.common.pressable
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Profil : avatar, KPI, semaine, calendrier du mois, jalons de série, changer de joueur, espace parent. */
@Composable
fun ProfileTab(onSwitch: () -> Unit, onParent: () -> Unit) {
    val app = LocalApp.current
    val st by app.state.collectAsState()
    val me = st.me ?: return
    val today = app.today()
    val streak = ProfileOps.streak(me, today).second
    val lessons = Stats.lessonsDone(me)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Avatar(me.avatar, me.color, 84.dp)
            Column {
                Title(me.name, size = 26)
                if (me.created.isNotBlank()) Muted("Depuis le ${frDate(me.created)}")
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Kpi("🔥", streak, "jours de série", Modifier.weight(1f))
                Kpi("⚡", me.xp, "XP au total", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Kpi("🧠", Stats.knownWords(me), "mots bien connus", Modifier.weight(1f))
                Kpi("⭐", lessons, "étapes réussies", Modifier.weight(1f))
            }
        }
        io.github.wael3rd.arabemaison.ui.rewards.FennecLevelCard(io.github.wael3rd.arabemaison.domain.rewards.Badges.level(Stats.knownWords(me)))
        app.content.collectAsState().value?.let { c ->
            io.github.wael3rd.arabemaison.ui.rewards.BadgesSection(io.github.wael3rd.arabemaison.domain.rewards.Badges.all(me, c, today))
        }
        WeekCard(me, today)
        CalendarCard(me)
        MilestonesCard(streak, Stats.bestStreak(me))
        ChunkyButton("Changer de joueur", onSwitch, Modifier.fillMaxWidth(), kind = ButtonKind.GHOST)
        ChunkyButton("🔒 Espace parent", onParent, Modifier.fillMaxWidth().testTag("parent-from-profile"), kind = ButtonKind.GHOST)
    }
}

private fun frDate(key: String): String {
    val d = Dates.parse(key) ?: return key
    return d.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH))
}

@Composable
private fun Kpi(emoji: String, value: Int, label: String, modifier: Modifier) {
    AppCard(modifier.semantics(mergeDescendants = true) { contentDescription = "$value $label" }, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(emoji, fontSize = 30.sp)
            Column {
                Text("$value", color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 24.sp)
                Muted(label, size = 12)
            }
        }
    }
}

@Composable
private fun WeekCard(p: io.github.wael3rd.arabemaison.domain.model.Profile, today: java.time.LocalDate) {
    val monday = Dates.parse(Dates.weekKey(today))!!
    val names = listOf("L", "M", "M", "J", "V", "S", "D")
    AppCard {
        Row {
            Text("Cette semaine", color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 16.sp)
            Muted("  · 🧊 ${p.freezes} gel${if (p.freezes > 1) "s" else ""} de série en réserve", size = 13)
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            names.forEachIndexed { i, n ->
                val d = monday.plusDays(i.toLong())
                val m = Stats.mark(p, d)
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics { contentDescription = when (m) { Stats.DayMark.PLAYED -> "$n : joué"; Stats.DayMark.FROZEN -> "$n : jour de repos"; else -> "$n : pas joué" } }) {
                    Box(
                        Modifier.size(40.dp).background(when (m) { Stats.DayMark.PLAYED -> Palette.gold.copy(alpha = 0.35f); Stats.DayMark.FROZEN -> Palette.blueLight; else -> Palette.sand.copy(alpha = 0.5f) }, CircleShape)
                            .then(if (d == today) Modifier.border(2.dp, Palette.green, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { Text(when (m) { Stats.DayMark.PLAYED -> "🔥"; Stats.DayMark.FROZEN -> "🧊"; else -> "" }, fontSize = 18.sp) }
                    Text(n, color = Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                }
            }
        }
    }
}

/** Calendrier du mois : jours joués (🔥), jours de repos (🧊), aujourd'hui entouré. */
@Composable
private fun CalendarCard(p: io.github.wael3rd.arabemaison.domain.model.Profile) {
    val app = LocalApp.current
    val today = app.today()
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val ym = YearMonth.parse(month)
    val cells = remember(ym) { Stats.monthCells(ym) }
    val played = cells.count { it != null && Stats.mark(p, it) == Stats.DayMark.PLAYED }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).pressable({ month = ym.minusMonths(1).toString() }).semantics { contentDescription = "Mois précédent" }, contentAlignment = Alignment.Center) { Text("‹", fontSize = 28.sp, color = Palette.blueDark, fontWeight = FontWeight.Black) }
            Text(
                ym.month.getDisplayName(TextStyle.FULL, Locale.FRENCH).replaceFirstChar { it.uppercase() } + " " + ym.year, Modifier.weight(1f).testTag("calendar-title"),
                color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 17.sp, textAlign = TextAlign.Center,
            )
            Box(Modifier.size(48.dp).pressable({ month = ym.plusMonths(1).toString() }, enabled = ym < YearMonth.from(today)).alpha(if (ym < YearMonth.from(today)) 1f else 0.3f).semantics { contentDescription = "Mois suivant" }, contentAlignment = Alignment.Center) { Text("›", fontSize = 28.sp, color = Palette.blueDark, fontWeight = FontWeight.Black) }
        }
        Muted("$played jour${if (played > 1) "s" else ""} joué${if (played > 1) "s" else ""} ce mois-ci", Modifier.fillMaxWidth(), size = 13, align = TextAlign.Center)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            listOf("L", "M", "M", "J", "V", "S", "D").forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = Palette.ink3, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 12.sp) }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                for (i in 0 until 7) {
                    val d = week.getOrNull(i)
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                        if (d != null) {
                            val m = Stats.mark(p, d)
                            Box(
                                Modifier.fillMaxSize().background(when (m) { Stats.DayMark.PLAYED -> Palette.green; Stats.DayMark.FROZEN -> Palette.blueLight; else -> Color0 }, CircleShape)
                                    .then(if (d == today) Modifier.border(2.dp, Palette.orange, CircleShape) else Modifier)
                                    .semantics { contentDescription = "${d.dayOfMonth} : " + when (m) { Stats.DayMark.PLAYED -> "joué"; Stats.DayMark.FROZEN -> "jour de repos"; else -> "pas joué" } },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (m == Stats.DayMark.FROZEN) "🧊" else "${d.dayOfMonth}",
                                    color = if (m == Stats.DayMark.PLAYED) androidx.compose.ui.graphics.Color.White else Palette.ink2,
                                    fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val Color0 = androidx.compose.ui.graphics.Color.Transparent

/** Jalons doux : on célèbre ce qui est atteint, on encourage sans jamais gronder. */
@Composable
private fun MilestonesCard(streak: Int, best: Int) {
    AppCard {
        Text("Mes jalons de série", color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 16.sp)
        if (best > 0) Muted("Ton record : $best jour${if (best > 1) "s" else ""}", size = 13)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stats.MILESTONES.forEach { (days, emoji) ->
                val reached = best >= days
                Column(
                    Modifier.weight(1f).background(if (reached) Palette.greenLight else Palette.sand.copy(alpha = 0.35f), RoundedCornerShape(14.dp)).padding(10.dp).testTag("milestone-$days"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(emoji, fontSize = 28.sp, modifier = Modifier.alpha(if (reached) 1f else 0.4f))
                    Text("$days jours", color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 14.sp)
                    Text(
                        if (reached) "Atteint !" else "Plus que ${(days - streak).coerceAtLeast(1)}", color = if (reached) Palette.greenDark else Palette.ink2,
                        fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    )
                }
            }
        }
    }
}
