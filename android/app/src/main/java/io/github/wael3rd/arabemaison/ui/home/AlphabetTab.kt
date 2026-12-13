@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.wael3rd.arabemaison.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.wael3rd.arabemaison.audio.Speaker
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.alphabet.Alphabet
import io.github.wael3rd.arabemaison.domain.alphabet.EtapeState
import io.github.wael3rd.arabemaison.domain.alphabet.Letter
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.common.AppCard
import io.github.wael3rd.arabemaison.ui.common.AppDialog
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.common.DialogButtons
import io.github.wael3rd.arabemaison.ui.common.MascotPlaceholder
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.common.SectionTitle
import io.github.wael3rd.arabemaison.ui.common.Title
import io.github.wael3rd.arabemaison.ui.lesson.LetterCard
import io.github.wael3rd.arabemaison.ui.lesson.SayOnce
import io.github.wael3rd.arabemaison.ui.lesson.Talker
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion
import io.github.wael3rd.arabemaison.ui.theme.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.ceil

private val ORANGE_SOFT = Color(0xFFFFF1D6)

/** Lit [text] et attend la fin de la voix (6 s au plus, si l'appareil ne signale pas la fin). */
private suspend fun Speaker.sayAndWait(text: String, slow: Boolean) {
    withTimeoutOrNull(6_000) {
        suspendCancellableCoroutine { cont -> speak(text, slow, onDone = { if (cont.isActive) cont.resume(Unit) }) }
    }
}

/**
 * Le tableau de l'alphabet (js/alphabet.js abcTab) : l'encadré, la récitation, les tuiles. L'encadré garde sa structure
 * et ses dimensions : seuls les textes changent. Toute action de l'enfant arrête la récitation en cours.
 */
@Stable
internal class AbcBoard(private val speaker: Speaker, private val scope: CoroutineScope) {
    /** Dernière lettre montrée (ou dite). */
    var current by mutableStateOf(Alphabet.CORE[0]); private set
    /** Paquet affiché en mode « À toi ! » (Répète après moi), null sinon. */
    var chunk by mutableStateOf<Int?>(null); private set
    /** Tuile allumée en vert. */
    var lit by mutableStateOf<Letter?>(Alphabet.CORE[0]); private set
    /** Ligne en orange pendant que l'enfant répète. */
    var echoRow by mutableStateOf<Int?>(null); private set
    var reciting by mutableStateOf(false); private set
    var slow by mutableStateOf(false)
    var echo by mutableStateOf(false)
    /** Fait défiler jusqu'à la ligne d'un paquet (posé par l'écran). */
    var scrollTo: suspend (Int) -> Unit = {}
    private var job: Job? = null

    private fun show(L: Letter) { current = L; chunk = null; lit = L }
    private fun showChunk(gi: Int) { chunk = gi; lit = null }

    /** Fin ou arrêt de la récitation : l'encadré revient sur la dernière lettre dite. */
    private fun end() { reciting = false; echoRow = null; show(current) }

    fun stop() {
        val j = job ?: return
        job = null
        j.cancel()
        speaker.stop()
        end()
    }

    /** Toucher une lettre : on la lit et on l'affiche. */
    fun tap(L: Letter) {
        stop()
        show(L)
        speaker.speak(L.name, slow)
    }

    /** Récite les paquets [groups] : chaque lettre s'allume pendant qu'elle est dite. */
    fun recite(groups: List<Int>) {
        stop()
        reciting = true
        val j = scope.launch(start = CoroutineStart.LAZY) {
            val me = coroutineContext[Job]
            try {
                for (gi in groups) {
                    scope.launch { runCatching { scrollTo(gi) } }
                    for (L in Alphabet.group(gi)) {
                        val t0 = System.nanoTime()
                        show(L)
                        speaker.sayAndWait(L.name, slow)
                        delay(Alphabet.afterLetterMs((System.nanoTime() - t0) / 1_000_000, slow))
                    }
                    if (echo) {
                        echoRow = gi; showChunk(gi)
                        delay(Alphabet.echoMs(gi, slow))
                        echoRow = null
                    } else delay(Alphabet.GROUP_GAP_MS)
                }
            } finally {
                if (job === me) { job = null; end() }
            }
        }
        job = j
        j.start()
    }

    fun reciteAll() = if (reciting) stop() else recite(Alphabet.GROUPS.indices.toList())
}

/** Onglet Alphabet : le tableau (en haut, collé sous la barre), puis « Apprendre » et les 9 étapes. */
@Composable
fun AlphabetTab(active: Boolean, onEtape: (Int) -> Unit, onFlash: () -> Unit, onPractice: () -> Unit) {
    val app = LocalApp.current
    val st by app.state.collectAsState()
    val me = st.me ?: return
    val settings = st.settings
    val scope = rememberCoroutineScope()
    val board = remember { AbcBoard(app.speaker, scope) }
    val list = rememberLazyListState()
    val reduce = LocalReduceMotion.current
    var fiche by remember { mutableStateOf<Letter?>(null) }
    var noHearts by remember { mutableStateOf(false) }

    // Changer d'onglet ou quitter l'écran arrête la récitation.
    LaunchedEffect(active) { if (!active) board.stop() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) board.stop() }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); board.stop() }
    }
    board.scrollTo = { gi -> scrollRowIntoView(list, gi + 1, reduce) }

    val startEtape: (Int) -> Unit = { k ->
        board.stop()
        val hearts = ProfileOps.hearts(me, app.clock.now()).second
        if (settings.hearts && hearts <= 0) noHearts = true else onEtape(k)
    }

    LazyColumn(Modifier.fillMaxSize().testTag("abc-list"), state = list, contentPadding = PaddingValues(14.dp)) {
        stickyHeader(key = "abc-head") {
            Column(Modifier.fillMaxWidth().cardPart(top = true, bottom = false, shadow = true).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 2.dp).testTag("abc-head")) {
                Scene(board) { board.stop(); fiche = board.current }
                Controls(board)
            }
        }
        Alphabet.GROUPS.indices.forEach { gi ->
            item(key = "abc-row-$gi") {
                Box(Modifier.fillMaxWidth().cardPart(top = false, bottom = false).padding(horizontal = 14.dp).padding(top = if (gi == 0) 0.dp else 8.dp)) {
                    GroupRow(gi, me, board, reduce)
                }
            }
        }
        item(key = "abc-bonus") {
            Column(Modifier.fillMaxWidth().cardPart(top = false, bottom = true).padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                Muted("Trois signes à connaître aussi :", Modifier.padding(top = 14.dp, bottom = 6.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Alphabet.BONUS.forEach { L -> Tile(L, me, board.lit == L, echo = false, reduce = reduce, modifier = Modifier.width(96.dp)) { board.tap(L) } }
                    }
                }
            }
        }
        // Fin du tableau : le bloc collé part avec lui (comme position: sticky dans sa carte), il ne couvre pas la suite.
        stickyHeader(key = "abc-head-end") { Spacer(Modifier.fillMaxWidth().height(0.dp)) }
        item(key = "abc-learn") { Learn(me, settings.unlockAll, onStart = startEtape, onFlash = { board.stop(); onFlash() }) }
        item(key = "abc-steps-title") { SectionTitle("Les étapes") }
        Alphabet.ETAPES.forEach { E ->
            item(key = E.id) { StepCard(E.i, Alphabet.etapeState(me, E.i, settings.unlockAll)) { startEtape(E.i) } }
        }
        item(key = "abc-end") { Spacer(Modifier.height(16.dp)) }
    }

    fiche?.let { L -> LetterDialog(L) { fiche = null } }
    if (noHearts) NoHeartsDialog(
        waitMin = ceil(ProfileOps.nextHeartInMs(me, app.clock.now()) / 60_000.0).toInt().coerceAtLeast(1),
        onWait = { noHearts = false }, onPractice = { noHearts = false; onPractice() },
    )
}

/** Fait apparaître la ligne [index] juste sous le bloc collé, sans bouger si elle est déjà toute visible. */
private suspend fun scrollRowIntoView(list: LazyListState, index: Int, reduce: Boolean) {
    val info = list.layoutInfo
    val head = info.visibleItemsInfo.firstOrNull { it.key == "abc-head" }
    val headBottom = head?.let { it.offset + it.size } ?: 0
    val item = info.visibleItemsInfo.firstOrNull { it.index == index }
    val delta = when {
        item == null -> null
        item.offset < headBottom -> (item.offset - headBottom).toFloat()
        item.offset + item.size > info.viewportEndOffset -> (item.offset + item.size - info.viewportEndOffset).toFloat()
        else -> 0f
    }
    when {
        delta == null -> { list.scrollToItem(index); list.scrollBy(-(head?.size ?: 0).toFloat()) }
        delta == 0f -> Unit
        reduce -> list.scrollBy(delta)
        else -> list.animateScrollBy(delta)
    }
}

/**
 * Une tranche de la carte du tableau (le tableau est fait de plusieurs éléments de la liste) : fond blanc, bords gris,
 * coins arrondis en haut ([top]) et en bas ([bottom]). [shadow] : ombre douce sous le bloc collé.
 */
private fun Modifier.cardPart(top: Boolean, bottom: Boolean, shadow: Boolean = false): Modifier = drawBehind {
    val r = 18.dp.toPx()
    val w = 2.dp.toPx()
    val extTop = if (top) 0f else r * 2
    val extBottom = if (bottom) 0f else r * 2
    if (shadow) {
        drawRect(
            Brush.verticalGradient(listOf(Color(0x24000000), Color.Transparent), startY = size.height, endY = size.height + 8.dp.toPx()),
            topLeft = Offset(0f, size.height), size = Size(size.width, 8.dp.toPx()),
        )
    }
    clipRect {
        drawRoundRect(Palette.card, topLeft = Offset(0f, -extTop), size = Size(size.width, size.height + extTop + extBottom), cornerRadius = CornerRadius(r))
        drawRoundRect(
            Palette.line, topLeft = Offset(w / 2, -extTop + w / 2), size = Size(size.width - w, size.height + extTop + extBottom - w),
            cornerRadius = CornerRadius(r - w / 2), style = Stroke(w),
        )
    }
}

// ---------------------------------------------------------------- encadré

/**
 * L'encadré : case fixe pour la grande lettre, lignes de hauteur fixe pour le nom, le son (2 lignes au plus), le mot
 * exemple et le lien. Les dimensions suivent la taille du texte (sp) : fixes pour un réglage donné, jamais selon la lettre.
 */
@Composable
private fun Scene(board: AbcBoard, onFiche: () -> Unit) {
    val L = board.current
    val chunk = board.chunk
    val density = LocalDensity.current
    fun u(v: Int) = with(density) { v.sp.toDp() } // longueur qui suit la taille du texte
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val narrow = maxWidth < 520.dp
        val shape = RoundedCornerShape(18.dp)
        Row(
            Modifier.fillMaxWidth().height(u(130) + 24.dp)
                .background(Color(0xFFEEF9F3), shape).border(2.dp, Palette.greenLight, shape).clip(shape)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .semantics(mergeDescendants = true) {}.testTag("abc-scene"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (narrow) 10.dp else 14.dp),
        ) {
            Box(Modifier.width(u(if (narrow) 96 else 120)).fillMaxHeight().testTag("abc-now"), contentAlignment = Alignment.Center) {
                if (chunk == null) {
                    ArLine(L.l, if (narrow) 66.sp else 76.sp, Palette.greenDark, lineHeight = 1f, maxLines = 1, unbounded = true)
                } else {
                    ArLine(
                        Alphabet.GROUPS[chunk].map { it.toString() }.joinToString(" "), if (narrow) 28.sp else 32.sp, Palette.orangeDark,
                        lineHeight = 1.5f, maxLines = 2, letterSpacing = 0.12.em, unbounded = true,
                    )
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                // l1 : nom latin et nom arabe (ou « À toi ! »)
                Row(Modifier.fillMaxWidth().height(u(30)).testTag("abc-l1"), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (chunk == null) L.nameLat else "À toi !", Modifier.width(u(if (narrow) 118 else 144)),
                        color = if (chunk == null) Palette.ink else Palette.orangeDark, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black,
                        fontSize = if (chunk == null) 17.sp else 20.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    )
                    // Le nom arabe juste après le nom latin (colonnes fixes : seuls les textes changent).
                    if (chunk == null) ArLine(L.name, 22.sp, Palette.ink, lineHeight = 1.3f, maxLines = 1, modifier = Modifier.weight(1f), align = TextAlign.Left, unbounded = true)
                }
                // l2 : le son (2 lignes au plus ; la hauteur de la case ne limite pas le texte, seul le nombre de lignes compte)
                Box(Modifier.fillMaxWidth().height(u(42)).testTag("abc-l2"), contentAlignment = Alignment.CenterStart) {
                    Text(
                        if (chunk == null) L.son else "Redis à voix haute : " + Alphabet.group(chunk).joinToString(", ") { it.nameLat },
                        Modifier.wrapContentHeight(unbounded = true),
                        color = Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 21.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                // l3 : le mot exemple
                Row(Modifier.fillMaxWidth().height(u(30)).testTag("abc-l3"), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (chunk == null) L.emoji else "🗣️", Modifier.width(u(34)), fontSize = 17.sp, maxLines = 1)
                    if (chunk == null) {
                        ArLine(L.word, 20.sp, Palette.ink, lineHeight = 1.3f, maxLines = 1, modifier = Modifier.width(u(if (narrow) 84 else 104)), align = TextAlign.Left, bold = true, unbounded = true)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            L.fr, Modifier.weight(1f), color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp,
                            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                // l4 : le lien vers la fiche (même place, caché pendant « À toi ! »)
                Box(Modifier.fillMaxWidth().height(u(28)), contentAlignment = Alignment.CenterStart) {
                    Text(
                        "Voir la fiche",
                        Modifier.alpha(if (chunk == null) 1f else 0f)
                            .then(if (chunk == null) Modifier.clickable(role = Role.Button, onClick = onFiche).testTag("abc-fiche") else Modifier),
                        color = Palette.blue, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Texte arabe sur une hauteur fixe (pas d'interligne large qui ferait grandir la ligne). */
@Composable
private fun ArLine(
    text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier, lineHeight: Float = 1.3f, maxLines: Int = 1,
    align: TextAlign = TextAlign.Center, bold: Boolean = false, letterSpacing: TextUnit = TextUnit.Unspecified, unbounded: Boolean = false,
) {
    // [unbounded] : la case garde sa hauteur, le texte n'est coupé que par son nombre de lignes (voyelles comprises).
    Text(
        text, if (unbounded) modifier.wrapContentHeight(unbounded = true) else modifier, maxLines = maxLines, softWrap = maxLines > 1, overflow = if (maxLines == 1) TextOverflow.Ellipsis else TextOverflow.Clip,
        style = TextStyle(
            color = color, fontFamily = AppFonts.arabic, fontSize = size, lineHeight = size * lineHeight, letterSpacing = letterSpacing,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textDirection = TextDirection.Rtl, textAlign = align,
        ),
    )
}

// ---------------------------------------------------------------- commandes

@Composable
private fun Controls(board: AbcBoard) {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ReciteButton(board.reciting, board::reciteAll, Modifier.align(Alignment.CenterVertically))
        Option("🐢 Lent", board.slow, "abc-slow", Modifier.align(Alignment.CenterVertically)) { board.slow = it }
        Option("Répète après moi", board.echo, "abc-echo", Modifier.align(Alignment.CenterVertically)) { board.echo = it }
    }
}

/** « ▶ Réciter l'alphabet » / « ⏸ Arrêter » : les deux libellés occupent la même place, le bouton ne change pas de largeur. */
@Composable
private fun ReciteButton(on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val shape = RoundedCornerShape(12.dp)
    val drop = if (pressed) 1.dp else 5.dp
    Box(
        // La balise de test avant clearAndSetSemantics : celui-ci efface ce qui le suit.
        modifier.padding(bottom = 5.dp).testTag("abc-recite").clearAndSetSemantics {
            contentDescription = if (on) "Arrêter" else "Réciter l'alphabet"; role = Role.Button
            stateDescription = if (on) "récitation en cours" else ""
        },
        propagateMinConstraints = true,
    ) {
        Box(Modifier.matchParentSize().offset(y = 5.dp).background(Palette.blueDark, shape))
        Box(
            Modifier.offset(y = 5.dp - drop).defaultMinSize(minHeight = 40.dp).background(Palette.blue, shape)
                .clickable(interactionSource = src, indication = null, role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            ReciteLabel("▶ Réciter l'alphabet", visible = !on)
            ReciteLabel("⏸ Arrêter", visible = on)
        }
    }
}

@Composable
private fun ReciteLabel(text: String, visible: Boolean) {
    Text(
        text.uppercase(), Modifier.alpha(if (visible) 1f else 0f), color = Color.White, fontFamily = AppFonts.latin,
        fontWeight = FontWeight.Black, fontSize = 14.sp, letterSpacing = 0.6.sp, maxLines = 1, softWrap = false,
    )
}

@Composable
private fun Option(label: String, checked: Boolean, tag: String, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Row(
        modifier.defaultMinSize(minHeight = 44.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onChange).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Palette.greenDark))
        Text(label, Modifier.padding(start = 6.dp), color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
    }
}

// ---------------------------------------------------------------- tuiles

@Composable
private fun GroupRow(gi: Int, me: Profile, board: AbcBoard, reduce: Boolean) {
    val echo = board.echoRow == gi
    val bg by animateColorAsState(if (echo) ORANGE_SOFT else Color.Transparent, tween(if (reduce) 0 else 200), label = "row")
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Row(
            Modifier.fillMaxWidth().background(bg, RoundedCornerShape(16.dp)).padding(2.dp).testTag("abc-row-$gi"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier.width(44.dp).heightIn(min = 66.dp).clip(RoundedCornerShape(12.dp)).background(Palette.blueLight)
                    .clickable(role = Role.Button) { board.recite(listOf(gi)) }
                    .semantics { contentDescription = "Réciter ce groupe" }.testTag("abc-play-$gi"),
                contentAlignment = Alignment.Center,
            ) { Text("▶", color = Palette.blueDark, fontSize = 18.sp, fontWeight = FontWeight.Black) }
            val letters = Alphabet.group(gi)
            for (k in 0 until 5) {
                val L = letters.getOrNull(k)
                if (L == null) Spacer(Modifier.weight(1f))
                else Tile(L, me, board.lit == L, echo, reduce, Modifier.weight(1f)) { board.tap(L) }
            }
        }
    }
}

/** Une tuile : la lettre et son nom ; bord selon la force, verte quand elle est dite, orange quand l'enfant répète. */
@Composable
private fun Tile(L: Letter, me: Profile, now: Boolean, echo: Boolean, reduce: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val s = Alphabet.strength(me, L)
    val (border, fill) = when {
        echo -> Palette.orange to Color(0xFFFFF8EC)
        now -> Palette.greenDark to Palette.green
        s >= 3 -> Color(0xFF8FD9B6) to Color(0xFFF2FBF6)
        s >= 1 -> Color(0xFFF3C77B) to Color.White
        else -> Palette.line to Color.White
    }
    val dur = if (reduce) 0 else 150
    val b by animateColorAsState(border, tween(dur), label = "tile-b")
    val f by animateColorAsState(fill, tween(dur), label = "tile-f")
    val scale by animateFloatAsState(if (now && !echo && !reduce) 1.08f else 1f, tween(dur), label = "tile-s")
    val ink = if (now && !echo) Color.White else Palette.ink
    val sub = if (now && !echo) Color.White else Palette.ink2
    Box(
        modifier.scale(scale).clip(RoundedCornerShape(14.dp)).background(b)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = L.nameLat }.testTag("abc-tile-${L.id}")
            .padding(start = 2.dp, top = 2.dp, end = 2.dp, bottom = 4.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).background(f, RoundedCornerShape(12.dp)).padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            ArLine(L.l, 32.sp, ink, lineHeight = 1.25f)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(L.nameLat, color = sub, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---------------------------------------------------------------- apprendre

@Composable
private fun Learn(me: Profile, unlockAll: Boolean, onStart: (Int) -> Unit, onFlash: () -> Unit) {
    val next = Alphabet.nextEtape(me, unlockAll)
    val n = Alphabet.known(me)
    val started = Alphabet.isDone(me, Alphabet.ETAPES[0])
    AppCard(Modifier.padding(top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            MascotPlaceholder(size = 72.dp)
            Column(Modifier.weight(1f)) {
                Title("Apprendre par cœur", size = 21)
                Muted("9 étapes, par familles de lettres qui se ressemblent. 10 minutes par jour suffisent.", Modifier.padding(top = 4.dp, bottom = 10.dp), size = 14)
                Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(Color(0xFFEEE7DC))) {
                    Box(Modifier.fillMaxWidth(n / 28f).height(12.dp).clip(CircleShape).background(Palette.green))
                }
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Black, color = Palette.ink)) { append("$n") }
                        append(" lettres sur 28 bien connues")
                    },
                    Modifier.padding(top = 6.dp, bottom = 12.dp).testTag("abc-known"),
                    color = Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (next >= 0) ChunkyButton(
                        "${if (started) "Continuer" else "Commencer"} : étape ${next + 1}", { onStart(next) },
                        kind = ButtonKind.BLUE, small = true, modifier = Modifier.testTag("abc-start"),
                    )
                    ChunkyButton("⚡ Défi éclair", onFlash, kind = ButtonKind.GHOST, small = true, enabled = started, modifier = Modifier.testTag("abc-flash"))
                }
            }
        }
    }
}

@Composable
private fun StepCard(k: Int, state: EtapeState, onClick: () -> Unit) {
    val E = Alphabet.ETAPES[k]
    val locked = state == EtapeState.LOCKED
    AppCard(
        Modifier.padding(vertical = 5.dp).alpha(if (locked) 0.55f else 1f).testTag("abc-etape-$k")
            .semantics { stateDescription = when (state) { EtapeState.DONE -> "faite"; EtapeState.OPEN -> "ouverte"; EtapeState.LOCKED -> "verrouillée" } },
        onClick = if (locked) null else onClick, padding = 12.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(40.dp).background(if (state == EtapeState.DONE) Palette.green else Palette.blueLight, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when (state) { EtapeState.DONE -> "✓"; EtapeState.LOCKED -> "🔒"; EtapeState.OPEN -> "${k + 1}" },
                    color = if (state == EtapeState.DONE) Color.White else Palette.blueDark, fontWeight = FontWeight.Black, fontSize = 17.sp, fontFamily = AppFonts.latin,
                )
            }
            Text(E.t, Modifier.weight(1f), color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            ArLine(if (E.final) "أ ب ت … ي" else E.letters.joinToString(" ") { it.l }, 24.sp, Palette.ink2, lineHeight = 1.4f)
        }
    }
}

// ---------------------------------------------------------------- fiche

/** La fiche d'une lettre, en fenêtre (js/alphabet.js openLetter) : elle dit son nom à l'ouverture. */
@Composable
fun LetterDialog(L: Letter, onDismiss: () -> Unit) {
    val app = LocalApp.current
    val karaoke = app.state.collectAsState().value.settings.karaoke
    val talker = remember(karaoke) { Talker(app.speaker, karaoke) }
    SayOnce(L.name, talker, delayMs = 0)
    AppDialog(onDismiss) {
        LetterCard(L, talker, framed = false)
        DialogButtons { ChunkyButton("Fermer", onDismiss, kind = ButtonKind.GHOST, small = true, modifier = Modifier.testTag("fiche-close")) }
    }
}
