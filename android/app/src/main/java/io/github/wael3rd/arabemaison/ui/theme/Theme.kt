package io.github.wael3rd.arabemaison.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Palette de l'appli (reprise de css/app.css de la PWA : c'est notre identité, pas celle de la référence).
 * CONTRAT : noms figés ; le worker écrans peut ajuster les valeurs et brancher les polices.
 */
object Palette {
    val green = Color(0xFF22B573); val greenDark = Color(0xFF16875A); val greenLight = Color(0xFFD7F5E6)
    val blue = Color(0xFF2D9CDB); val blueDark = Color(0xFF1D72A6); val blueLight = Color(0xFFDDF0FB)
    val orange = Color(0xFFFF9F1C); val orangeDark = Color(0xFFD97F00)
    val red = Color(0xFFFF5A5F); val redDark = Color(0xFFD63A40); val redLight = Color(0xFFFFE3E4)
    val gold = Color(0xFFFFC83D); val goldDark = Color(0xFFE0A800)
    val purple = Color(0xFF9B6DFF)
    val ink = Color(0xFF2F3437); val ink2 = Color(0xFF6B7378); val ink3 = Color(0xFFA3AAAE)
    val line = Color(0xFFE6E1D8); val lineDark = Color(0xFFD3CCBF)
    val bg = Color(0xFFFFF9F0); val card = Color.White; val sand = Color(0xFFF5E6CC)
    val disabled = Color(0xFFE5E5E5); val disabledDark = Color(0xFFCFCFCF); val disabledText = Color(0xFFAFAFAF)
}

object Dimens {
    val radius: Dp = 18.dp
    val buttonDepth: Dp = 5.dp
}

/** Polices : Nunito pour le latin, Noto Naskh Arabic pour l'arabe. PROVISOIRE : polices système. */
object AppFonts {
    var latin: FontFamily = FontFamily.SansSerif
    var arabic: FontFamily = FontFamily.Serif
}

/** Échelle du texte (réglage d'accessibilité), 1.0 = normal. */
val LocalTextScale = staticCompositionLocalOf { 1f }
/** Animations réduites (réglage d'accessibilité). */
val LocalReduceMotion = staticCompositionLocalOf { false }

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Palette.green, onPrimary = Color.White, secondary = Palette.blue, onSecondary = Color.White,
            background = Palette.bg, onBackground = Palette.ink, surface = Palette.card, onSurface = Palette.ink,
            error = Palette.red, outline = Palette.line,
        ),
        content = content,
    )
}
