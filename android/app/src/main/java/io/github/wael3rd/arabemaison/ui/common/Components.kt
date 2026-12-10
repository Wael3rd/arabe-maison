package io.github.wael3rd.arabemaison.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette

enum class ButtonKind(val face: Color, val depth: Color, val text: Color) {
    GREEN(Palette.green, Palette.greenDark, Color.White),
    BLUE(Palette.blue, Palette.blueDark, Color.White),
    RED(Palette.red, Palette.redDark, Color.White),
    GOLD(Palette.gold, Palette.goldDark, Color(0xFF5A4100)),
    GHOST(Color.White, Palette.lineDark, Palette.blue),
}

/**
 * Bouton « 3D » de l'appli (enfoncé au toucher). CONTRAT : signature figée, rendu ajustable.
 */
@Composable
fun ChunkyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.GREEN,
    enabled: Boolean = true,
    small: Boolean = false,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val shape = RoundedCornerShape(if (small) 12.dp else 16.dp)
    val face = if (enabled) kind.face else Palette.disabled
    val depth = if (enabled) kind.depth else Palette.disabledDark
    val drop = if (pressed && enabled) 1.dp else 5.dp
    // propagateMinConstraints : un bouton demandé en pleine largeur est cliquable sur toute sa largeur.
    Box(modifier.padding(bottom = 5.dp).semantics(mergeDescendants = true) {}, propagateMinConstraints = true) {
        Box(
            Modifier.matchParentSize().offset(y = 5.dp).background(depth, shape),
        )
        Box(
            Modifier
                .offset(y = 5.dp - drop)
                .defaultMinSize(minHeight = if (small) 40.dp else 52.dp)
                .background(face, shape)
                .then(if (kind == ButtonKind.GHOST) Modifier.border(2.dp, Palette.lineDark, shape) else Modifier)
                .clickable(interactionSource = src, indication = null, enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
                .padding(horizontal = if (small) 14.dp else 22.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text.uppercase(), color = if (enabled) kind.text else Palette.disabledText,
                fontWeight = FontWeight.Black, fontSize = if (small) 14.sp else 17.sp, letterSpacing = 0.6.sp,
                textAlign = TextAlign.Center, fontFamily = AppFonts.latin,
            )
        }
    }
}

/** Texte arabe : bonne police, droite à gauche, interligne large pour les voyelles. CONTRAT : signature figée. */
@Composable
fun ArText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 28.sp,
    color: Color = Palette.ink,
    weight: FontWeight = FontWeight.Normal,
    align: TextAlign = TextAlign.Center,
) {
    Text(
        text, modifier = modifier, color = color,
        style = TextStyle(
            fontFamily = AppFonts.arabic, fontSize = size, fontWeight = weight, lineHeight = size * 1.7f,
            textDirection = TextDirection.Rtl, textAlign = align,
        ),
    )
}
