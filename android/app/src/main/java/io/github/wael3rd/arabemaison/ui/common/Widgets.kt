package io.github.wael3rd.arabemaison.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion
import io.github.wael3rd.arabemaison.ui.theme.Palette
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Largeur maximale du contenu : lisible sur tablette, plein écran sur téléphone. */
val ContentMaxWidth = 640.dp

/** Réponse à chaque toucher : léger enfoncement (ou voile si les animations sont réduites). Cible ≥ 48 dp. */
@Composable
fun Modifier.pressable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    role: Role = Role.Button,
): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val scale by animateFloatAsState(if (pressed && !reduce) 0.96f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    return this
        .defaultMinSize(minHeight = 48.dp)
        .scale(scale)
        .alpha(if (pressed && reduce) 0.7f else 1f)
        .clickable(interactionSource = src, indication = null, enabled = enabled, role = role, onClick = onClick)
}

/** Carte arrondie blanche (look de la PWA). */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    background: Color = Palette.card,
    border: Color = Palette.line,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val m = modifier.fillMaxWidth().then(if (onClick != null) Modifier.pressable(onClick) else Modifier)
    Column(m.clip(shape).background(background, shape).border(BorderStroke(2.dp, border), shape).padding(padding), content = content)
}

@Composable
fun Avatar(emoji: String, color: String, size: Dp = 52.dp, modifier: Modifier = Modifier) {
    val bg = remember(color) { parseColor(color, Palette.sand) }
    Box(modifier.size(size).background(bg, CircleShape), contentAlignment = Alignment.Center) {
        Text(emoji, fontSize = (size.value * 0.52f).sp)
    }
}

fun parseColor(hex: String, fallback: Color): Color = runCatching {
    val h = hex.trim().removePrefix("#")
    val v = h.toLong(16)
    when (h.length) {
        6 -> Color(0xFF000000 or v)
        8 -> Color(v)
        else -> fallback
    }
}.getOrDefault(fallback)

/** Fennec provisoire : le vrai dessin est dans ui/lesson/Mascot.kt (autre worker). À remplacer ici seulement. */
@Composable
fun MascotPlaceholder(modifier: Modifier = Modifier, size: Dp = 96.dp, mood: io.github.wael3rd.arabemaison.ui.lesson.MascotMood = io.github.wael3rd.arabemaison.ui.lesson.MascotMood.HAPPY) {
    // Le fennec de la PWA, dessiné en Compose (ui/lesson/Mascot.kt).
    io.github.wael3rd.arabemaison.ui.lesson.Mascot(mood, modifier.size(size))
}

@Composable
fun Title(text: String, modifier: Modifier = Modifier, color: Color = Palette.ink, size: Int = 24, align: TextAlign = TextAlign.Start) {
    Text(text, modifier, color = color, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = size.sp, textAlign = align, lineHeight = (size * 1.2f).sp)
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, size: Int = 15, align: TextAlign = TextAlign.Start, color: Color = Palette.ink2) {
    Text(text, modifier, color = color, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = size.sp, textAlign = align, lineHeight = (size * 1.4f).sp)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier.padding(top = 18.dp, bottom = 6.dp), color = Palette.ink2, fontFamily = AppFonts.latin,
        fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 0.8.sp)
}

/** Fenêtre centrée. */
@Composable
fun AppDialog(onDismiss: () -> Unit, dismissible: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = dismissible, dismissOnClickOutside = dismissible, usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 440.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp)).background(Palette.card)
                    .verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
            )
        }
    }
}

@Composable
fun DialogButtons(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) { content() }
}

/** Confirmation d'une action : le bouton rouge dit ce qu'il fait. */
@Composable
fun ConfirmDialog(
    title: String, body: String, okText: String, onConfirm: () -> Unit, onDismiss: () -> Unit,
    danger: Boolean = false, cancelText: String = "Annuler", extra: @Composable ColumnScope.() -> Unit = {},
) {
    AppDialog(onDismiss) {
        Title(title, size = 22)
        Muted(body)
        extra()
        DialogButtons {
            ChunkyButton(cancelText, onDismiss, kind = ButtonKind.GHOST, small = true)
            ChunkyButton(okText, onConfirm, kind = if (danger) ButtonKind.RED else ButtonKind.GREEN, small = true)
        }
    }
}

@Composable
fun InfoDialog(title: String, body: String, onDismiss: () -> Unit, okText: String = "OK") {
    AppDialog(onDismiss) {
        Title(title, size = 22)
        Muted(body)
        DialogButtons { ChunkyButton(okText, onDismiss, small = true) }
    }
}

/** Feuille du bas, défilante, avec l'animation d'entrée du système. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = state, containerColor = Palette.card,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
            )
        }
    }
}

/** Bandeau de message bref (« toast ») en bas de l'écran. */
@Composable
fun ToastHost(message: String?, modifier: Modifier = Modifier) {
    val alpha by animateFloatAsState(if (message != null) 1f else 0f, tween(180), label = "toast")
    var last by remember { androidx.compose.runtime.mutableStateOf("") }
    if (message != null) last = message
    if (alpha > 0.01f) Box(modifier.fillMaxWidth().padding(bottom = 96.dp).alpha(alpha), contentAlignment = Alignment.BottomCenter) {
        Text(
            last, color = Color.White, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp).clip(RoundedCornerShape(16.dp)).background(Palette.ink.copy(alpha = 0.92f)).padding(horizontal = 18.dp, vertical = 12.dp),
        )
    }
}

/** Confettis (désactivés si les animations sont réduites). */
@Composable
fun Confetti(modifier: Modifier = Modifier) {
    if (LocalReduceMotion.current) return
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(2600, easing = LinearEasing)) }
    val colors = listOf(Palette.green, Palette.blue, Palette.orange, Palette.red, Palette.gold, Palette.purple)
    val bits = remember { List(90) { Triple(Random.nextFloat(), Random.nextFloat() * 0.5f, Random.nextInt(colors.size)) } }
    Canvas(modifier.fillMaxSize()) {
        bits.forEachIndexed { i, (x, delay, c) ->
            val p = ((t.value - delay * 0.4f) / 0.7f).coerceIn(0f, 1f)
            if (p > 0f && p < 1f) {
                val px = size.width * x + kotlin.math.sin(p * 9f + i) * 24f
                val py = -20f + (size.height + 40f) * p
                drawRect(colors[c], Offset(px, py), Size(14f, 8f))
            }
        }
    }
}
