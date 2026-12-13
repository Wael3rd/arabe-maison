@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.wael3rd.arabemaison.ui.lesson

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import io.github.wael3rd.arabemaison.audio.Feedback
import io.github.wael3rd.arabemaison.audio.Speaker
import io.github.wael3rd.arabemaison.audio.SpeechInput
import io.github.wael3rd.arabemaison.domain.engine.Answer
import io.github.wael3rd.arabemaison.domain.model.Settings
import io.github.wael3rd.arabemaison.ui.common.ArText
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette
import kotlinx.coroutines.delay

/** Lecture à voix haute avec surlignage « karaoké » du mot en cours. */
@Stable
class Talker(private val speaker: Speaker, private val karaoke: Boolean) {
    private var activeText by mutableStateOf<String?>(null)
    private var range by mutableStateOf<IntRange?>(null)
    private var token = 0

    fun say(text: String, slow: Boolean = false) {
        if (text.isBlank()) return
        val mine = ++token
        speaker.stop()
        activeText = text; range = null
        speaker.speak(
            text, slow,
            onRange = if (karaoke) { r -> if (mine == token) range = r } else null,
            onDone = { if (mine == token) { activeText = null; range = null } },
        )
    }

    fun stop() { token++; speaker.stop(); activeText = null; range = null }

    /** Vrai pendant la lecture vocale de ce texte. */
    fun isSpeaking(text: String): Boolean = activeText == text

    fun rangeFor(text: String): IntRange? = if (activeText == text) range else null
}

/** Tout ce dont un exercice a besoin, et ce qu'il peut déclencher. */
@Stable
class ExerciseCtx(
    val talker: Talker,
    val feedback: Feedback,
    val settings: Settings,
    val speech: SpeechInput,
    /** null tant que la réponse n'est pas vérifiée, puis juste ou fausse. */
    val verdict: Boolean?,
    val meaning: (String) -> String?,
    val onAnswer: (Answer?) -> Unit,
    val onMatchPair: (String, Boolean) -> Unit,
    val onMatchDone: () -> Unit,
    val onSkip: () -> Unit,
    val onCantSpeak: () -> Unit,
    val onCantListen: () -> Unit,
    /** Bascule « Littéraire | Tunisien » de la carte « Nouveau mot » (enregistre le choix). */
    val onView: (String) -> Unit = {},
) {
    val locked: Boolean get() = verdict != null
}

/** Texte arabe, avec le mot en cours de lecture surligné. */
@Composable
fun KText(
    text: String, ctx: ExerciseCtx, modifier: Modifier = Modifier, size: TextUnit = 28.sp,
    color: Color = Palette.ink, weight: FontWeight = FontWeight.Normal,
) = KText(text, ctx.talker, modifier, size, color, weight)

/** Même chose hors des exercices (listes, guide) : [talker] lit et surligne. */
@Composable
fun KText(
    text: String, talker: Talker, modifier: Modifier = Modifier, size: TextUnit = 28.sp,
    color: Color = Palette.ink, weight: FontWeight = FontWeight.Normal, align: TextAlign = TextAlign.Center,
) {
    val r = talker.rangeFor(text)
    if (r == null) {
        ArText(text, modifier, size, color, weight, align)
    } else {
        val a = buildAnnotatedString {
            append(text)
            val from = r.first.coerceIn(0, text.length)
            val to = (r.last + 1).coerceIn(from, text.length)
            if (to > from) addStyle(SpanStyle(background = Palette.gold.copy(alpha = 0.55f)), from, to)
        }
        Text(
            a, modifier = modifier,
            style = TextStyle(
                color = color, fontFamily = AppFonts.arabic, fontSize = size, fontWeight = weight, lineHeight = size * 1.7f,
                textDirection = TextDirection.Rtl, textAlign = align,
            ),
        )
    }
}

@Composable
fun ExTitle(text: String) {
    Text(
        text, color = Palette.ink, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontFamily = AppFonts.latin,
        modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
    )
}

/** Personnage + bulle de consigne ; il parle (PARLE) pendant la lecture vocale quand [speaking]. */
@Composable
fun Prompt(mood: MascotMood, modifier: Modifier = Modifier, who: Who = Who.SARAH, speaking: Boolean = false, content: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Mascot(if (speaking) MascotMood.PARLE else mood, Modifier.size(72.dp), who)
        Spacer(Modifier.size(10.dp))
        Surface(
            shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(2.dp, Palette.line),
            modifier = Modifier.weight(1f),
        ) {
            Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                content()
            }
        }
    }
}

@Composable
fun RoundSpeak(slow: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(if (slow) 44.dp else 52.dp)
            .background(if (slow) Palette.blueLight else Palette.blue, CircleShape)
            .semantics { contentDescription = if (slow) "Écouter lentement" else "Écouter" }
            .combinedClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(if (slow) "🐢" else "🔊", fontSize = if (slow) 20.sp else 24.sp) }
}

/** Boutons 🔊 et 🐢. */
@Composable
fun SpeakButtons(text: String, ctx: ExerciseCtx, modifier: Modifier = Modifier, slowToo: Boolean = true) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundSpeak(false, { ctx.talker.say(text) })
        if (slowToo) RoundSpeak(true, { ctx.talker.say(text, slow = true) })
    }
}

/** Lecture automatique à l'affichage. */
@Composable
fun AutoRead(text: String?, ctx: ExerciseCtx, delayMs: Long = 250) {
    LaunchedEffect(text) {
        if (!text.isNullOrBlank()) { delay(delayMs); ctx.talker.say(text) }
    }
}

/** Une option : bordure bleue si choisie, verte ou rouge une fois vérifiée. Appui long : bulle de sens. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChoiceCard(
    selected: Boolean, ctx: ExerciseCtx, onClick: () -> Unit, modifier: Modifier = Modifier,
    bubble: String? = null, content: @Composable BoxScope.() -> Unit,
) {
    var showBubble by remember { mutableStateOf(false) }
    val v = ctx.verdict
    val (border, fill) = when {
        selected && v == true -> Palette.green to Palette.greenLight
        selected && v == false -> Palette.red to Palette.redLight
        selected -> Palette.blue to Palette.blueLight
        else -> Palette.lineDark to Color.White
    }
    Box(modifier.defaultMinSize(minHeight = 58.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(fill, RoundedCornerShape(16.dp))
                .border(2.dp, border, RoundedCornerShape(16.dp))
                .combinedClickable(
                    enabled = !ctx.locked,
                    onClick = onClick,
                    onLongClick = { if (bubble != null) showBubble = true },
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
            content = content,
        )
        if (showBubble && bubble != null) {
            LaunchedEffect(Unit) { delay(2500); showBubble = false }
            Popup(popupPositionProvider = AboveProvider, onDismissRequest = { showBubble = false }) {
                Surface(shape = RoundedCornerShape(14.dp), color = Palette.ink, shadowElevation = 6.dp) {
                    Text(bubble, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
        }
    }
}

private val AboveProvider = object : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = (anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2).coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width))
        val y = (anchorBounds.top - popupContentSize.height - 8).coerceAtLeast(0)
        return IntOffset(x, y)
    }
}

/** Petit lien (« Je ne peux pas parler maintenant »). */
@Composable
fun LinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(top = 14.dp), contentAlignment = Alignment.Center) {
        Text(
            text, color = Palette.blue, fontWeight = FontWeight.Bold, fontSize = 15.sp,
            modifier = Modifier.combinedClickable(onClick = onClick).padding(10.dp),
        )
    }
}

@Composable
fun Dimmed(dim: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.alpha(if (dim) 0.35f else 1f)) { content() }
}
