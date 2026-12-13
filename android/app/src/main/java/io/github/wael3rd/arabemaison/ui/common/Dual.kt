package io.github.wael3rd.arabemaison.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.domain.model.Settings
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette

/**
 * Bascule « Littéraire | Tunisien » (js/dual.js) : un mot ou une réplique s'affiche et se lit dans l'une ou l'autre
 * langue. Le choix est commun à toute l'appli (Settings.view, réglage de l'appareil, non synchronisé).
 * Pas de bascule dans les questions des exercices : elle donnerait la réponse.
 */
object Dual {
    const val AR = "ar"
    const val TN = "tn"
    /** Rouge tunisien. */
    val tnRed = Color(0xFFD9101F)

    fun mode(s: Settings): String = if (s.view == TN) TN else AR

    /** Couleur du texte et du bord (vert foncé pour le littéraire, rouge pour le tunisien). */
    fun color(mode: String): Color = if (mode == TN) tnRed else Palette.greenDark
    /** Fond d'une carte bilingue. */
    fun background(mode: String): Color = if (mode == TN) Color(0xFFFFF1F1) else Color(0xFFEEF9F3)
}

/** Langue affichée et changement de langue. Le changement s'affiche tout de suite, avant même d'être enregistré. */
class DualState(val mode: String, val select: (String) -> Unit)

@Composable
fun rememberDual(saved: String, save: (String) -> Unit): DualState {
    var pending by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(saved) { if (saved == pending) pending = null }
    return DualState(pending ?: saved) { m -> if (m != (pending ?: saved)) { pending = m; save(m) } }
}

/** Les deux boutons en pilule. */
@Composable
fun DualSwitch(mode: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val pill = RoundedCornerShape(999.dp)
    Row(
        modifier.background(Color(0xFFF1EEE8), pill).border(2.dp, Palette.line, pill).padding(4.dp)
            .selectableGroup().semantics { contentDescription = "Langue affichée" }.testTag("dual-switch"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DualButton("Littéraire", mode == Dual.AR, Dual.color(Dual.AR), Modifier.testTag("dual-ar")) { onSelect(Dual.AR) }
        DualButton("🇹🇳 Tunisien", mode == Dual.TN, Dual.color(Dual.TN), Modifier.testTag("dual-tn")) { onSelect(Dual.TN) }
    }
}

@Composable
private fun DualButton(label: String, on: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    val pill = RoundedCornerShape(999.dp)
    Box(modifier.selectable(selected = on, role = Role.RadioButton, onClick = onClick)) {
        // Ombre portée du bouton choisi (0 3px 0 rgba(0,0,0,.18)), puis sa face.
        if (on) Box(Modifier.matchParentSize().offset(y = 3.dp).background(Color(0x2E000000), pill))
        Box(
            Modifier.defaultMinSize(minHeight = 44.dp).background(if (on) color else Color.Transparent, pill)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = if (on) Color.White else Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 16.sp)
        }
    }
}
