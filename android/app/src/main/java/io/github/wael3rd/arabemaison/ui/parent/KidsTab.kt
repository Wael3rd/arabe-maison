package io.github.wael3rd.arabemaison.ui.parent

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.data.ImportResult
import io.github.wael3rd.arabemaison.domain.Dates
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.common.AppCard
import io.github.wael3rd.arabemaison.ui.common.Avatar
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.common.ConfirmDialog
import io.github.wael3rd.arabemaison.ui.common.InfoDialog
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.wael3rd.arabemaison.domain.alphabet.Alphabet
import io.github.wael3rd.arabemaison.ui.home.Stats

/** Texte du résultat d'un import ou d'une restauration. */
fun describe(r: ImportResult): String {
    if (r.total == 0 && r.rejected == 0) return "Rien de nouveau : tout était déjà là."
    val parts = buildList {
        if (r.added > 0) add("${r.added} profil${if (r.added > 1) "s" else ""} ajouté${if (r.added > 1) "s" else ""}")
        if (r.merged > 0) add("${r.merged} fusionné${if (r.merged > 1) "s" else ""} avec un profil existant")
        if (r.renamed > 0) add("${r.renamed} ajouté${if (r.renamed > 1) "s" else ""} sous un autre prénom (même prénom, autre enfant)")
        if (r.rejected > 0) add("${r.rejected} illisible${if (r.rejected > 1) "s" else ""}, laissé${if (r.rejected > 1) "s" else ""} de côté")
    }
    return parts.joinToString(", ").replaceFirstChar { it.uppercase() } + ". Rien n'a été écrasé."
}

/** Enfants : renommer, statistiques, cœurs, jour de repos, export, remise à zéro, suppression ; import et export global. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KidsTab() {
    val app = LocalApp.current
    val st by app.state.collectAsState()
    val ctx = LocalContext.current
    var exportJob by remember { mutableStateOf<(suspend () -> String)?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    /** Fichier d'un autre compte, en attente de la confirmation du parent. */
    var otherAccountFile by remember { mutableStateOf<String?>(null) }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        val job = exportJob; exportJob = null
        if (uri != null && job != null) app.launch {
            runCatching {
                val text = job()
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray(Charsets.UTF_8)) } }
                runCatching { app.repo.noteExported() } // pour le rappel « sans compte » de l'espace parent
            }.onSuccess { app.toast("Fichier enregistré") }.onFailure { app.log.add("error", "Export : ${it.message}"); result = "L'export a échoué : ${it.message}" }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) app.launch {
            runCatching {
                val text = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) } }
                if (app.repo.fileFromOtherAccount(text)) { otherAccountFile = text; null } else app.repo.importJson(text)
            }.onSuccess { r -> if (r != null) result = describe(r) }.onFailure { app.log.add("error", "Import : ${it.message}"); result = "Fichier illisible : rien n'a été modifié." }
        }
    }

    if (st.profiles.isEmpty()) Muted("Aucun profil pour l'instant. Les enfants se créent depuis l'écran « Qui joue ? ».")
    st.profiles.forEach { p -> KidCard(p, onExport = { exportJob = { app.repo.exportProfileJson(p.id) }; create.launch("progression-${p.name}.json") }) }
    AppCard {
        Text("Fichiers de progression", color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 16.sp)
        Muted("Importe un fichier de la version web ou de cette appli : les profils sont fusionnés, rien n'est écrasé (une copie est faite avant).", Modifier.padding(vertical = 6.dp), size = 14)
        Muted("Si la version web est connectée à un compte Google, ou si tu comptes l'y connecter un jour, n'importe pas son fichier : connecte-toi plutôt ici avec ce même compte (onglet 👤 Compte), la progression arrive toute seule et les XP ne sont pas comptés deux fois.", Modifier.padding(bottom = 6.dp).testTag("import-web-warning"), size = 14)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ChunkyButton("⬆️ Importer", { open.launch(arrayOf("*/*")) }, kind = ButtonKind.GHOST, small = true, modifier = Modifier.testTag("import"))
            ChunkyButton("⬇️ Tout exporter", { exportJob = { app.repo.exportAllJson() }; create.launch("arabe-maison-tout.json") }, kind = ButtonKind.GHOST, small = true, modifier = Modifier.testTag("export-all"))
        }
    }
    otherAccountFile?.let { text ->
        ConfirmDialog(
            "Fichier d'un autre compte", "Ce fichier a été exporté quand ses profils appartenaient à un autre compte Google que celui de cet appareil. L'importer ajoute ses profils au compte d'ici.",
            okText = "Importer quand même", danger = true, onDismiss = { otherAccountFile = null },
            onConfirm = {
                otherAccountFile = null
                app.launch { runCatching { app.repo.importJson(text) }.onSuccess { result = describe(it) }.onFailure { app.log.add("error", "Import : ${it.message}"); result = "Fichier illisible : rien n'a été modifié." } }
            },
        )
    }
    result?.let { InfoDialog("Résultat", it, { result = null }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KidCard(p: Profile, onExport: () -> Unit) {
    val app = LocalApp.current
    var name by remember(p.id, p.name) { mutableStateOf(p.name) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    val today = app.today()
    val todayKey = Dates.key(today)
    val rested = p.frozen[todayKey] == true
    val streak = ProfileOps.streak(p, today).second
    val hearts = ProfileOps.hearts(p, app.clock.now()).second
    AppCard(Modifier.testTag("kid-${p.name}")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(p.avatar, p.color, 48.dp)
            OutlinedTextField(name, { if (it.length <= 20) name = it }, Modifier.weight(1f).testTag("kid-name"), singleLine = true, shape = RoundedCornerShape(14.dp), label = { Text("Prénom") })
        }
        if (name.trim().isNotEmpty() && name.trim() != p.name) ChunkyButton("Renommer", { app.launch { app.repo.editIdentity(p.id, name = name.trim()); app.toast("Prénom changé") } }, Modifier.padding(top = 6.dp), small = true)
        Muted(
            "⚡ ${p.xp} XP · 🔥 $streak jour${if (streak > 1) "s" else ""} · ${Stats.lessonsDone(p)} étapes · ${Stats.knownWords(p)} mots bien connus · " +
                "${Alphabet.knownAll(p.words)} lettres · ❤️ $hearts",
            Modifier.padding(vertical = 8.dp).testTag("kid-stats-${p.name}"), size = 14,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ChunkyButton("❤️ Remplir les cœurs", { val now = app.clock.now(); app.update(p.id) { ProfileOps.refillHearts(it, now) }; app.toast("Cœurs remplis") }, kind = ButtonKind.GHOST, small = true)
            ChunkyButton(if (rested) "🛌 Repos posé aujourd'hui" else "🛌 Jour de repos", {
                app.update(p.id) { it.copy(frozen = it.frozen + (todayKey to true)) }; app.toast("Jour de repos posé : la série est protégée")
            }, kind = ButtonKind.GHOST, small = true, enabled = !rested, modifier = Modifier.testTag("rest-${p.name}"))
            ChunkyButton("⬇️ Exporter", onExport, kind = ButtonKind.GHOST, small = true)
            ChunkyButton("Remettre à zéro", { confirmReset = true }, kind = ButtonKind.RED, small = true)
            ChunkyButton("Supprimer", { sure = false; confirmDelete = true }, kind = ButtonKind.RED, small = true, modifier = Modifier.testTag("delete-${p.name}"))
        }
    }
    if (confirmReset) ConfirmDialog(
        "Remettre à zéro ?", "Toute la progression de ${p.name} sera effacée (XP, série, mots, étapes). Une copie de sauvegarde est gardée juste avant, dans l'onglet Sauvegardes.",
        okText = "Effacer", danger = true, onDismiss = { confirmReset = false },
        onConfirm = { confirmReset = false; app.launch { app.repo.resetProfile(p.id); app.toast("${p.name} est remis à zéro") } },
    )
    if (confirmDelete) AppDialogDelete(p.name, sure, { sure = it }, { confirmDelete = false }) {
        confirmDelete = false; app.launch { app.repo.removeProfile(p.id); app.toast("${p.name} est supprimé") }
    }
}

@Composable
private fun AppDialogDelete(name: String, sure: Boolean, onSure: (Boolean) -> Unit, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    io.github.wael3rd.arabemaison.ui.common.AppDialog(onDismiss) {
        io.github.wael3rd.arabemaison.ui.common.Title("Supprimer $name ?", size = 22)
        Muted("Le profil disparaît de cet appareil et de tous les appareils du compte. Une copie de sauvegarde est gardée juste avant, dans l'onglet Sauvegardes.")
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(sure, onSure, Modifier.testTag("delete-sure"))
            Text("Oui, je veux supprimer $name", color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        }
        io.github.wael3rd.arabemaison.ui.common.DialogButtons {
            ChunkyButton("Annuler", onDismiss, kind = ButtonKind.GHOST, small = true)
            ChunkyButton("Supprimer", onConfirm, kind = ButtonKind.RED, small = true, enabled = sure, modifier = Modifier.testTag("delete-confirm"))
        }
    }
}
