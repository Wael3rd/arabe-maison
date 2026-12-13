package io.github.wael3rd.arabemaison.ui.home

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.content.CourseUnit
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.engine.NodeState
import io.github.wael3rd.arabemaison.domain.engine.NodeType
import io.github.wael3rd.arabemaison.domain.engine.PathEngine
import io.github.wael3rd.arabemaison.domain.engine.PathNode
import io.github.wael3rd.arabemaison.domain.engine.SessionDay
import io.github.wael3rd.arabemaison.ui.Celebration
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.common.AppCard
import io.github.wael3rd.arabemaison.ui.common.AppDialog
import io.github.wael3rd.arabemaison.ui.common.AppSheet
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.common.DialogButtons
import io.github.wael3rd.arabemaison.ui.common.MascotPlaceholder
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.common.Title
import io.github.wael3rd.arabemaison.ui.common.parseColor
import io.github.wael3rd.arabemaison.ui.common.pressable
import io.github.wael3rd.arabemaison.ui.text.MarkdownText
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion
import io.github.wael3rd.arabemaison.ui.theme.Palette
import java.time.DayOfWeek
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import io.github.wael3rd.arabemaison.domain.alphabet.Alphabet

/** Séances avec papa (js/app.js SEANCES). */
object Seances {
    fun title(d: SessionDay) = when (d) {
        SessionDay.MARDI -> "Mardi : séance de 20 min avec papa"
        SessionDay.JEUDI -> "Jeudi : séance de 20 min avec papa"
        SessionDay.SAMEDI -> "Samedi : la grande séance de 45 min"
    }

    fun text(d: SessionDay, n: Int) = when (d) {
        SessionDay.MARDI -> "Lecture du vocabulaire à voix haute. Dans l'appli : les étapes ⭐ Nouveaux mots de l'unité $n."
        SessionDay.JEUDI -> "15 min de cahier (la page du jeudi de l'unité $n), puis l'étape 💬 Dialogue."
        SessionDay.SAMEDI -> "Oral, cahier fermé : 🇹🇳 Parle tunisien, 🏆 Révision, dialogue joué avec papa, 🎁 défi de l'unité $n. Puis 5 min de cahier : la page du samedi."
    }

    fun forDay(d: DayOfWeek): SessionDay? = when (d) {
        DayOfWeek.TUESDAY -> SessionDay.MARDI
        DayOfWeek.THURSDAY -> SessionDay.JEUDI
        DayOfWeek.SATURDAY -> SessionDay.SAMEDI
        else -> null
    }
}

private sealed interface PathItem {
    data object Today : PathItem
    data object Quests : PathItem
    data object Seance : PathItem
    data class Defi(val node: PathNode) : PathItem
    data class Banner(val unit: CourseUnit) : PathItem
    data class Chip(val unit: CourseUnit, val day: SessionDay) : PathItem
    data class Step(val node: PathNode, val offsetDp: Int, val first: Boolean) : PathItem
    data object Bottom : PathItem
}

/** Parcours : objectif du jour, séance, défis, puis les unités avec leurs étapes en zigzag. */
@Composable
fun PathTab(onLesson: (String) -> Unit, onPractice: () -> Unit) {
    val app = LocalApp.current
    val st by app.state.collectAsState()
    val content by app.content.collectAsState()
    val c = content ?: return
    val me = st.me ?: return
    val settings = st.settings
    val path = remember(c, me, settings.unlockAll) { PathEngine.state(c, me, settings.unlockAll) }
    val cur = path.current
    val today = app.today()
    val todaySession = Seances.forDay(today.dayOfWeek)

    var sheet by remember { mutableStateOf<PathNode?>(null) }
    var guide by remember { mutableStateOf<CourseUnit?>(null) }
    var cahier by remember { mutableStateOf<Pair<CourseUnit, String>?>(null) }
    var noHearts by remember { mutableStateOf(false) }

    val items = remember(c, path, todaySession) {
        buildList<PathItem> {
            add(PathItem.Today)
            add(PathItem.Quests)
            if (todaySession != null && cur != null) add(PathItem.Seance)
            path.pending.forEach { add(PathItem.Defi(it)) }
            var k = 0
            for (u in c.units) {
                add(PathItem.Banner(u))
                var day: SessionDay? = null
                for (nd in path.nodes.filter { it.unit.id == u.id }) {
                    if (nd.day != null && nd.day != day) { day = nd.day; add(PathItem.Chip(u, nd.day)) }
                    val x = Math.round(sin(k * 0.9) * 90).toInt()
                    add(PathItem.Step(nd, x, first = k == 0))
                    k++
                }
            }
            add(PathItem.Bottom)
        }
    }

    val list = rememberLazyListState()
    val reduce = LocalReduceMotion.current
    val curIndex = items.indexOfFirst { it is PathItem.Step && it.node.id == path.currentId }
    LaunchedEffect(path.currentId) {
        if (curIndex > 0) {
            val target = max(0, curIndex - 2)
            if (reduce) list.scrollToItem(target) else list.animateScrollToItem(target)
        }
    }

    fun open(nd: PathNode?) { if (nd != null) sheet = nd }
    fun start(nd: PathNode) {
        val hearts = ProfileOps.hearts(me, app.clock.now()).second
        if (settings.hearts && hearts <= 0) noHearts = true else { sheet = null; onLesson(nd.id) }
    }

    LazyColumn(Modifier.fillMaxSize().testTag("path-list"), state = list, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items, key = { keyOf(it) }) { it ->
            when (it) {
                PathItem.Today -> TodayCard(ProfileOps.todayXp(me, today), settings.dailyGoal, hasCurrent = cur != null) { open(cur) }
                PathItem.Quests -> io.github.wael3rd.arabemaison.ui.rewards.QuestsCard(
                    remember(c, me, today) { io.github.wael3rd.arabemaison.domain.rewards.Quests.forDay(me, c, today, app.clock.zone(), settings.dailyGoal) },
                )
                PathItem.Seance -> {
                    val d = todaySession!!
                    val hasC = cur!!.unit.cahier[d.key]?.isNotEmpty() == true
                    AppCard(onClick = if (hasC) ({ cahier = cur.unit to d.key }) else null, background = Palette.blueLight, border = Palette.blueLight) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(d.icon, fontSize = 32.sp)
                            Column {
                                Text(Seances.title(d), color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 16.sp)
                                Muted(Seances.text(d, cur.unit.num), size = 14)
                                if (hasC) Text("📒 Voir ce qu'on écrit dans le cahier", Modifier.padding(top = 4.dp), color = Palette.blueDark, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                            }
                        }
                    }
                }
                is PathItem.Defi -> AppCard(onClick = { sheet = it.node }, background = Palette.card, border = Palette.gold) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("🎁", fontSize = 32.sp)
                        Column {
                            Text("Défi en cours · unité ${it.node.unit.num}", color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 16.sp)
                            Muted("À jouer toute la semaine. Papa le valide quand il est réussi.", size = 14)
                        }
                    }
                }
                is PathItem.Banner -> UnitBanner(it.unit) { guide = it.unit }
                is PathItem.Chip -> DayChip(it.unit, it.day, today.dayOfWeek == dayOf(it.day)) { cahier = it.unit to it.day.key }
                is PathItem.Step -> Box(Modifier.fillMaxWidth().height(if (path.states[it.node.id] == NodeState.CURRENT) 116.dp else 96.dp), contentAlignment = Alignment.Center) {
                    StepNode(it.node, path.states[it.node.id] ?: NodeState.LOCKED, it.offsetDp, bubble = if (it.first && me.done.keys.none { k -> !Alphabet.isAbc(k) }) "Commencer" else "Ici") { open(it.node) }
                }
                PathItem.Bottom -> Box(Modifier.height(24.dp))
            }
        }
    }

    sheet?.let { nd ->
        val state = path.states[nd.id] ?: NodeState.LOCKED
        when {
            state == NodeState.LOCKED -> AppSheet({ sheet = null }) {
                Title("${nd.icon} ${nd.label}", size = 24)
                Muted("Termine les étapes d'avant pour débloquer celle-ci.")
                ChunkyButton("OK", { sheet = null }, Modifier.fillMaxWidth(), kind = ButtonKind.GHOST)
            }
            nd.type == NodeType.DEFI -> DefiSheet(nd, state, { sheet = null })
            nd.type == NodeType.CHECKLIST -> ChecklistSheet(nd, state, { sheet = null })
            else -> NodeSheet(nd, state, { sheet = null }, { start(nd) }, { cahier = nd.unit to (nd.day?.key ?: "") })
        }
    }
    guide?.let { GuideSheet(it) { guide = null } }
    cahier?.let { (u, d) -> CahierSheet(u, d) { cahier = null } }
    if (noHearts) NoHeartsDialog(
        waitMin = ceil(ProfileOps.nextHeartInMs(me, app.clock.now()) / 60_000.0).toInt().coerceAtLeast(1),
        onWait = { noHearts = false }, onPractice = { noHearts = false; sheet = null; onPractice() },
    )
}

private fun dayOf(d: SessionDay) = when (d) { SessionDay.MARDI -> DayOfWeek.TUESDAY; SessionDay.JEUDI -> DayOfWeek.THURSDAY; SessionDay.SAMEDI -> DayOfWeek.SATURDAY }

private fun keyOf(i: PathItem): Any = when (i) {
    PathItem.Today -> "today"
    PathItem.Quests -> "quests"
    PathItem.Seance -> "seance"
    is PathItem.Defi -> "defi-" + i.node.id
    is PathItem.Banner -> "banner-" + i.unit.id
    is PathItem.Chip -> "chip-" + i.unit.id + i.day.key
    is PathItem.Step -> "step-" + i.node.id
    PathItem.Bottom -> "bottom"
}

@Composable
private fun TodayCard(xp: Int, goal: Int, hasCurrent: Boolean, onContinue: () -> Unit) {
    val done = xp >= goal
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                val p = min(1f, xp.toFloat() / goal)
                Canvas(Modifier.fillMaxSize()) {
                    val w = 8.dp.toPx()
                    drawArc(Palette.line, 0f, 360f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
                    if (p > 0f) drawArc(if (done) Palette.gold else Palette.green, -90f, 360f * p, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
                }
                Text("$xp/$goal", color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 14.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(if (done) "Objectif du jour atteint ! 🎉" else "Objectif du jour", color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 17.sp)
                Muted(if (done) "Tu peux continuer pour la ligue." else "Encore ${goal - xp} XP aujourd'hui", size = 14)
            }
            if (hasCurrent) ChunkyButton("Continuer", onContinue, small = true, modifier = Modifier.testTag("continue"))
        }
    }
}

@Composable
private fun UnitBanner(u: CourseUnit, onGuide: () -> Unit) {
    val color = parseColor(u.color, Palette.green)
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(18.dp)).background(color).padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Unité ${u.num}".uppercase(), color = Color.White.copy(alpha = 0.85f), fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 0.8.sp)
            Text(u.title, color = Color.White, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 21.sp, lineHeight = 25.sp)
        }
        Box(
            Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.22f))
                .border(2.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                .pressable(onGuide).padding(horizontal = 14.dp, vertical = 8.dp).testTag("guide-${u.id}"),
            contentAlignment = Alignment.Center,
        ) { Text("📘 Guide", color = Color.White, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 15.sp) }
    }
}

@Composable
private fun DayChip(u: CourseUnit, d: SessionDay, isToday: Boolean, onCahier: () -> Unit) {
    val hasC = u.cahier[d.key]?.isNotEmpty() == true
    val color = parseColor(u.color, Palette.green)
    // Coins de 22 dp (pas 50 %) : sur un petit écran le texte passe sur deux lignes sans être rogné.
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        Text(
            d.icon + " " + d.label + " · " + d.duration + " · " + d.what + if (hasC) " · 📒 cahier" else "",
            Modifier.clip(shape).background(if (isToday) color.copy(alpha = 0.25f) else Palette.card)
                .border(BorderStroke(2.dp, if (isToday) color else Palette.line), shape)
                .then(if (hasC) Modifier.pressable(onCahier) else Modifier)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            color = Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, textAlign = TextAlign.Center,
        )
    }
}

/** Une étape du parcours : pastille 3D, état par la couleur et le symbole, bulle qui rebondit sur l'étape actuelle. */
@Composable
private fun StepNode(nd: PathNode, state: NodeState, offsetDp: Int, bubble: String, onClick: () -> Unit) {
    val reduce = LocalReduceMotion.current
    val base = parseColor(nd.unit.color, Palette.green)
    val locked = state == NodeState.LOCKED
    val face = if (locked) Palette.disabled else base
    val depth = if (locked) Palette.disabledDark else lerp(base, Color.Black, 0.25f)
    val size = if (state == NodeState.CURRENT) 80.dp else 72.dp
    val bounce = if (state == NodeState.CURRENT && !reduce) {
        val t = rememberInfiniteTransition(label = "bounce")
        val v by t.animateFloat(0f, -7f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "b")
        v
    } else 0f
    val stateText = when (state) {
        NodeState.DONE -> "faite"; NodeState.CURRENT -> "à faire maintenant"; NodeState.OPEN -> "ouverte"
        NodeState.LOCKED -> "verrouillée"; NodeState.PENDING -> "défi en cours"; NodeState.BONUS -> "bonus"
    }
    Box(Modifier.offset(x = offsetDp.dp), contentAlignment = Alignment.TopCenter) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (state == NodeState.CURRENT) {
                Text(
                    bubble.uppercase(), Modifier.offset(y = bounce.dp).clip(RoundedCornerShape(12.dp)).background(Palette.card).border(2.dp, base, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 3.dp),
                    color = base, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 13.sp,
                )
            } else Box(Modifier.height(0.dp))
            Box(
                Modifier.padding(top = 4.dp).size(size).testTag("node-${nd.id}")
                    .semantics(mergeDescendants = true) { contentDescription = "${nd.label}, $stateText" }
                    .pressable(onClick, role = androidx.compose.ui.semantics.Role.Button),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(Modifier.size(size).offset(y = 6.dp).background(depth, CircleShape))
                Box(
                    Modifier.size(size).background(face, CircleShape)
                        .then(if (state == NodeState.BONUS) Modifier.border(BorderStroke(4.dp, Palette.gold), CircleShape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (locked) "🔒" else nd.icon, fontSize = 30.sp, modifier = Modifier.then(if (locked) Modifier else Modifier))
                }
                if (state == NodeState.DONE) Box(Modifier.align(Alignment.TopEnd).size(24.dp).background(Palette.gold, CircleShape).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    Text("✓", color = Color(0xFF5A4100), fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
                if (state == NodeState.PENDING) Tag("En cours", Palette.orange, Modifier.align(Alignment.BottomCenter).offset(y = 8.dp))
                if (state == NodeState.BONUS) Tag("BONUS", Palette.gold, Modifier.align(Alignment.BottomCenter).offset(y = 8.dp))
            }
        }
    }
}

@Composable
private fun Tag(text: String, color: Color, modifier: Modifier) {
    Text(text, modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 8.dp, vertical = 1.dp), color = Color.White, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 11.sp)
}

private fun describe(nd: PathNode) = when (nd.type) {
    NodeType.LEARN -> "${nd.words.size} nouveaux mots : ${nd.words.joinToString(", ") { it.fr }}"
    NodeType.TN -> "Passe de l'arabe standard au tunisien de la maison."
    NodeType.DIALOGUE -> "Construis les phrases du dialogue."
    else -> "Un mélange de tout ce que tu as appris."
}

/** Feuille d'une étape : unité, jour, libellé, description, cahier, bouton de départ. */
@Composable
private fun NodeSheet(nd: PathNode, state: NodeState, onDismiss: () -> Unit, onStart: () -> Unit, onCahier: () -> Unit) {
    val u = nd.unit
    val xp = if (state == NodeState.DONE) 5 else PathEngine.nodeXp(nd)
    AppSheet(onDismiss) {
        Muted("UNITÉ ${u.num} · ${u.title}${nd.day?.let { " · " + it.label.uppercase() } ?: ""}".uppercase(), size = 13)
        Title("${nd.icon} ${nd.label}", size = 26)
        Muted(describe(nd), size = 16)
        val hasC = nd.day != null && u.cahier[nd.day.key]?.isNotEmpty() == true
        if (hasC) ChunkyButton("📒 ${CAHIER_INFO[nd.day!!.key]?.title ?: "Cahier"} du cahier", onCahier, Modifier.fillMaxWidth(), kind = ButtonKind.GHOST, small = true)
        ChunkyButton((if (state == NodeState.DONE) "Refaire" else "Commencer") + " +$xp XP", onStart, Modifier.fillMaxWidth().testTag("start-node"))
    }
}

/** Valide un défi ou une auto-évaluation : XP + étape faite en une seule écriture, puis fête. */
private fun validate(app: io.github.wael3rd.arabemaison.ui.AppController, nd: PathNode, title: String) {
    val me = app.state.value.me ?: return
    val xp = PathEngine.nodeXp(nd)
    val now = app.clock.now()
    val today = app.today()
    app.update(me.id) { ProfileOps.complete(ProfileOps.addXp(it, xp, today), nd.id, now) }
    app.celebration = Celebration(title, xp)
}

@Composable
private fun DefiSheet(nd: PathNode, state: NodeState, onDismiss: () -> Unit) {
    val app = LocalApp.current
    val xp = PathEngine.nodeXp(nd)
    AppSheet(onDismiss) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Text("🎁", fontSize = 56.sp) }
        Title("Défi de la semaine · Unité ${nd.unit.num}", size = 24)
        MarkdownText(nd.unit.defi)
        Muted("Le défi se lance le samedi et dure toute la semaine. Il ne bloque pas le parcours : mardi, on commence l'unité suivante. Quand le défi est réussi, papa le valide (en général le samedi d'après).")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
            ChunkyButton("Plus tard", onDismiss, kind = ButtonKind.GHOST, small = true)
            if (state == NodeState.DONE) ChunkyButton("Validé ✓", {}, enabled = false, small = true)
            else ChunkyButton("Papa valide (+$xp XP)", { app.requirePin { validate(app, nd, "Défi validé !"); onDismiss() } }, kind = ButtonKind.GOLD, small = true, modifier = Modifier.testTag("validate-defi"))
        }
    }
}

@Composable
private fun ChecklistSheet(nd: PathNode, state: NodeState, onDismiss: () -> Unit) {
    val app = LocalApp.current
    val st by app.state.collectAsState()
    val me = st.me ?: return
    val u = nd.unit
    val xp = PathEngine.nodeXp(nd)
    AppSheet(onDismiss) {
        Title("✅ Auto-évaluation", size = 24)
        Muted("Coche ce que tu sais faire. Papa valide à l'oral.")
        u.checklist.forEachIndexed { i, label ->
            val key = u.id + i
            val on = me.checks[key] == true
            Row(Modifier.fillMaxWidth().pressable({ app.update(me.id) { it.copy(checks = it.checks + (key to !on)) } }, role = androidx.compose.ui.semantics.Role.Checkbox).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Switch(on, { app.update(me.id) { p -> p.copy(checks = p.checks + (key to it)) } }, colors = SwitchDefaults.colors(checkedTrackColor = Palette.green))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
            ChunkyButton("Fermer", onDismiss, kind = ButtonKind.GHOST, small = true)
            if (state == NodeState.DONE) ChunkyButton("Validé ✓", {}, enabled = false, small = true)
            else ChunkyButton("Papa valide (+$xp XP)", {
                if (u.checklist.indices.any { me.checks[u.id + it] != true }) app.toast("Coche toutes les cases d'abord")
                else app.requirePin { validate(app, nd, "Bravo, cours terminé ! 🏆"); onDismiss() }
            }, kind = ButtonKind.GOLD, small = true, modifier = Modifier.testTag("validate-checklist"))
        }
    }
}

@Composable
internal fun NoHeartsDialog(waitMin: Int, onWait: () -> Unit, onPractice: () -> Unit) {
    AppDialog(onWait) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { MascotPlaceholder(size = 90.dp) }
        Title("Plus de cœurs !", size = 24)
        Muted("Un cœur revient dans $waitMin min. Ou entraîne-toi sur tes mots pour en regagner un tout de suite.")
        DialogButtons {
            ChunkyButton("Attendre", onWait, kind = ButtonKind.GHOST, small = true)
            ChunkyButton("S'entraîner", onPractice, kind = ButtonKind.BLUE, small = true, modifier = Modifier.testTag("practice-now"))
        }
    }
}
