package io.github.wael3rd.arabemaison.ui.rewards

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.domain.rewards.Badge
import io.github.wael3rd.arabemaison.domain.rewards.FennecLevel
import io.github.wael3rd.arabemaison.domain.rewards.Quest
import io.github.wael3rd.arabemaison.ui.common.AppCard
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.lesson.Mascot
import io.github.wael3rd.arabemaison.ui.lesson.MascotMood
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion
import io.github.wael3rd.arabemaison.ui.theme.Palette

@Composable
private fun ProgressBar(fraction: Float, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val f = if (reduce) fraction else animateFloatAsState(fraction, tween(600), label = "bar").value
    Box(modifier.fillMaxWidth().height(10.dp).background(Palette.line, CircleShape)) {
        if (f > 0f) Box(Modifier.fillMaxWidth(f.coerceIn(0.04f, 1f)).fillMaxHeight().background(color, CircleShape))
    }
}

/** Carte « Quêtes du jour » : un titre court, une barre et une coche animée quand c'est fait. */
@Composable
fun QuestsCard(quests: List<Quest>, modifier: Modifier = Modifier) {
    if (quests.isEmpty()) return
    val doneCount = quests.count { it.done }
    AppCard(modifier.testTag("quests-card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Quêtes du jour", Modifier.weight(1f), color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 17.sp)
            Muted(if (doneCount == quests.size) "Bravo ! 🎉" else "$doneCount/${quests.size}", size = 14)
        }
        Muted("De nouvelles quêtes t'attendent chaque jour.", size = 13)
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            quests.forEach { QuestRow(it) }
        }
    }
}

@Composable
private fun QuestRow(q: Quest) {
    val reduce = LocalReduceMotion.current
    val pop = remember(q.id) { Animatable(if (q.done && !reduce) 0f else 1f) }
    LaunchedEffect(q.done) {
        if (q.done && !reduce) pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        else pop.snapTo(1f)
    }
    Row(
        Modifier.fillMaxWidth().testTag("quest-${q.id}").semantics(mergeDescendants = true) {
            contentDescription = "${q.title}, ${q.shown} sur ${q.target}" + if (q.done) ", fait" else ""
        },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(q.emoji, fontSize = 26.sp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row {
                Text(q.title, Modifier.weight(1f), color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                Text("${q.shown}/${q.target}", color = Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 13.sp)
            }
            ProgressBar(q.shown.toFloat() / q.target, if (q.done) Palette.green else Palette.blue)
        }
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            if (q.done) Box(Modifier.size(28.dp).scale(pop.value).background(Palette.green, CircleShape).testTag("quest-check-${q.id}"), contentAlignment = Alignment.Center) {
                Text("✓", color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
            } else Box(Modifier.size(24.dp).background(Palette.line, CircleShape))
        }
    }
}

/** Section « Mes badges » : grille de 3 par ligne, badges non obtenus grisés avec leur condition. */
@Composable
fun BadgesSection(badges: List<Badge>, modifier: Modifier = Modifier) {
    val got = badges.count { it.earned }
    AppCard(modifier.testTag("badges-section")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mes badges", Modifier.weight(1f), color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 16.sp)
            Muted("$got/${badges.size}", size = 14)
        }
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            badges.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { BadgeCell(it, Modifier.weight(1f)) }
                    repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun BadgeCell(b: Badge, modifier: Modifier) {
    Column(
        modifier.background(if (b.earned) Palette.greenLight else Palette.sand.copy(alpha = 0.35f), RoundedCornerShape(14.dp)).padding(8.dp)
            .testTag("badge-${b.id}").semantics(mergeDescendants = true) {
                contentDescription = if (b.earned) "Badge ${b.name}, obtenu" else "Badge ${b.name}, pas encore : ${b.condition}"
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(b.emoji, fontSize = 28.sp, modifier = Modifier.alpha(if (b.earned) 1f else 0.3f))
        Text(b.name, color = if (b.earned) Palette.ink else Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 12.sp, textAlign = TextAlign.Center)
        if (!b.earned) Text(b.condition, color = Palette.ink3, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 12.sp)
    }
}

/** Niveau du fennec : le fennec grandit un peu avec le niveau, barre vers le suivant. */
@Composable
fun FennecLevelCard(level: FennecLevel, modifier: Modifier = Modifier) {
    AppCard(modifier.testTag("fennec-level")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                Mascot(MascotMood.NIVEAU, Modifier.size(84.dp).scale(level.scale))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Fennec niveau ${level.level}", color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 18.sp)
                ProgressBar(level.fraction, Palette.gold)
                Muted(
                    if (level.next == null) "Niveau maximum, bravo ! 🎉"
                    else "Encore ${level.remaining} mot${if (level.remaining > 1) "s" else ""} bien connu${if (level.remaining > 1) "s" else ""} pour le niveau ${level.level + 1}",
                    size = 13,
                )
            }
        }
    }
}
