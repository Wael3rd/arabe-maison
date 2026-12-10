package io.github.wael3rd.arabemaison.ui.parent

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.BuildConfig
import io.github.wael3rd.arabemaison.data.ImportResult
import io.github.wael3rd.arabemaison.domain.model.BackupInfo
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.common.AppCard
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.common.ConfirmDialog
import io.github.wael3rd.arabemaison.ui.common.InfoDialog
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.common.Title
import io.github.wael3rd.arabemaison.ui.common.formatDateTime
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette

/** Sauvegardes locales : liste, restauration (fusion, jamais à l'aveugle), copie manuelle. */
@Composable
fun BackupsTab() {
    val app = LocalApp.current
    val backups by remember { app.repo.backups() }.collectAsState(emptyList())
    var toRestore by remember { mutableStateOf<BackupInfo?>(null) }
    var result by remember { mutableStateOf<ImportResult?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }

    AppCard {
        Title("🗂️ Copies de sauvegarde", size = 20)
        Muted("L'appli garde des copies de la progression : une fois par jour, et juste avant toute remise à zéro, suppression, restauration, import ou déconnexion.", Modifier.padding(vertical = 6.dp), size = 14)
        ChunkyButton("Faire une copie maintenant", { app.launch { runCatching { app.repo.backupNow("manuelle") }.onSuccess { app.toast("Copie faite") }.onFailure { failure = "La copie a échoué : ${it.message}" } } }, kind = ButtonKind.BLUE, small = true, modifier = Modifier.testTag("backup-now"))
    }
    if (backups.isEmpty()) Muted("Pas encore de copie. La première arrive demain, ou tout de suite avec le bouton ci-dessus.", Modifier.testTag("backups-empty"))
    backups.forEach { b ->
        AppCard(Modifier.testTag("backup-${b.id}"), padding = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                    Text(formatDateTime(b.at, app.clock.zone()), color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 16.sp)
                    Muted("${b.reason} · ${b.profileCount} profil${if (b.profileCount > 1) "s" else ""}", size = 13)
                    if (b.summary.isNotBlank()) Muted(b.summary, size = 13, color = Palette.ink3)
                }
                ChunkyButton("Restaurer", { toRestore = b }, kind = ButtonKind.GHOST, small = true, modifier = Modifier.testTag("restore-${b.id}"))
            }
        }
    }
    toRestore?.let { b ->
        ConfirmDialog(
            "Restaurer cette copie ?", "Les profils de la copie du ${formatDateTime(b.at, app.clock.zone())} sont fusionnés avec ceux d'aujourd'hui : rien n'est remplacé à l'aveugle, et une copie de l'état actuel est faite juste avant.",
            okText = "Restaurer", onDismiss = { toRestore = null },
            onConfirm = { toRestore = null; app.launch { runCatching { app.repo.restoreBackup(b.id) }.onSuccess { result = it }.onFailure { failure = "La restauration a échoué : ${it.message}. Rien n'a été modifié." } } },
        )
    }
    result?.let { InfoDialog("Copie restaurée", describe(it), { result = null }) }
    failure?.let { InfoDialog("Oups", it, { failure = null }) }
}

/** À propos : version, identifiant de l'appareil, journal avec copie et partage. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutTab() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val device by produceState("…") { value = runCatching { app.repo.deviceId() }.getOrDefault("inconnu") }
    val log by remember { app.log.recent() }.collectAsState(emptyList())
    AppCard {
        Title("ℹ️ À propos", size = 20)
        Muted("Version ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE}) · ${BuildConfig.BUILD_TYPE}", Modifier.padding(top = 6.dp).testTag("version"), color = Palette.ink)
        Muted("Appareil : $device", Modifier.padding(top = 2.dp).testTag("device-id"), size = 14)
    }
    AppCard {
        Title("Journal", size = 18)
        Muted("Les erreurs récentes de l'appli. Copie-les ou partage-les si quelque chose se comporte bizarrement.", Modifier.padding(vertical = 6.dp), size = 14)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ChunkyButton("Copier", { app.launch { clip.setText(AnnotatedString(app.log.exportText())); app.toast("Journal copié") } }, kind = ButtonKind.GHOST, small = true, modifier = Modifier.testTag("log-copy"))
            ChunkyButton("Partager", {
                app.launch {
                    val text = app.log.exportText()
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, "Journal Arabe à la maison")
                    runCatching { ctx.startActivity(Intent.createChooser(send, "Partager le journal").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }, kind = ButtonKind.GHOST, small = true)
        }
        if (log.isEmpty()) Muted("Rien à signaler.", Modifier.padding(top = 8.dp))
        log.take(60).forEach { e ->
            Text(
                "${formatDateTime(e.at, app.clock.zone())} · ${e.level} · ${e.message}", Modifier.padding(top = 6.dp),
                color = if (e.level.equals("error", true)) Palette.redDark else Palette.ink2, fontFamily = FontFamily.Monospace, fontSize = 12.sp,
            )
        }
    }
}
