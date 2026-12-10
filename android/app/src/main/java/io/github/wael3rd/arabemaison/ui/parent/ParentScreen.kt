package io.github.wael3rd.arabemaison.ui.parent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.common.ContentMaxWidth
import io.github.wael3rd.arabemaison.ui.common.formatDateTime
import io.github.wael3rd.arabemaison.ui.common.pressable
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette

private val TABS = listOf("📒 Carnet", "👧 Enfants", "⚙️ Réglages", "👤 Compte", "🗂️ Sauvegardes", "ℹ️ À propos")

/** Il y a quelque chose à perdre : des XP, une étape, un mot. */
internal fun hasProgress(profiles: List<Profile>) = profiles.any { it.xp > 0 || it.done.isNotEmpty() || it.words.isNotEmpty() }

/**
 * Rappel de l'espace parent tant qu'aucun compte n'est connecté : désinstaller l'appli ou perdre le téléphone
 * emporterait toute la progression. [lastExport] : date du dernier fichier enregistré (0 : aucun).
 */
internal fun noAccountReminder(configured: Boolean, lastExport: Long, zone: java.time.ZoneId): String {
    val advice = if (configured) "connecte-toi ou exporte une copie de temps en temps" else "exporte une copie de temps en temps (onglet 👧 Enfants › ⬇️ Tout exporter)"
    val last = if (lastExport > 0) "Dernier export : ${formatDateTime(lastExport, zone)}." else "Aucun export pour l'instant."
    return "Sans compte Google, la progression n'existe que sur ce téléphone : $advice. $last"
}

/** Espace parent (derrière le code) : six onglets, bandeau rouge si une écriture locale a échoué. */
@Composable
fun ParentScreen(onClose: () -> Unit) {
    val app = LocalApp.current
    val st by app.state.collectAsState()
    val account by app.account.status.collectAsState()
    val lastExport by app.repo.lastExportAt.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    DisposableEffect(Unit) { onDispose { app.speaker.stop() } }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(Palette.card).border(1.dp, Palette.line).padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("🔒 Espace parent", Modifier.weight(1f), color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 19.sp)
            ChunkyButton("Fermer", onClose, small = true, modifier = Modifier.testTag("parent-close"))
        }
        st.storageError?.let { err ->
            Text(
                "⚠️ Une écriture sur l'appareil a échoué : $err. Ne ferme pas l'appli et exporte la progression (onglet Enfants).",
                Modifier.fillMaxWidth().background(Palette.red).padding(12.dp).testTag("storage-error"),
                color = androidx.compose.ui.graphics.Color.White, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
            )
        }
        if (account.user == null && hasProgress(st.profiles)) {
            Text(
                noAccountReminder(app.account.configured, lastExport, app.clock.zone()),
                Modifier.fillMaxWidth().background(Palette.sand).padding(horizontal = 14.dp, vertical = 8.dp).testTag("no-account-reminder"),
                color = Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            )
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TABS.forEachIndexed { i, label ->
                val on = i == tab
                Text(
                    label,
                    Modifier.background(if (on) Palette.blue else Palette.card, RoundedCornerShape(50)).border(2.dp, if (on) Palette.blueDark else Palette.line, RoundedCornerShape(50))
                        .pressable({ tab = i }, role = Role.Tab).semantics { selected = on }.padding(horizontal = 16.dp, vertical = 10.dp).testTag("ptab-$i"),
                    color = if (on) androidx.compose.ui.graphics.Color.White else Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = ContentMaxWidth + 80.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (tab) {
                    0 -> CarnetTab()
                    1 -> KidsTab()
                    2 -> SettingsTab()
                    3 -> AccountTab()
                    4 -> BackupsTab()
                    else -> AboutTab()
                }
            }
        }
    }
}
