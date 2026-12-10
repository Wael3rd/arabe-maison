package io.github.wael3rd.arabemaison.ui.parent

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.sync.SignOutResult
import io.github.wael3rd.arabemaison.sync.SyncState
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.common.AppCard
import io.github.wael3rd.arabemaison.ui.common.AppDialog
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.common.ConfirmDialog
import io.github.wael3rd.arabemaison.ui.common.DialogButtons
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.common.Title
import io.github.wael3rd.arabemaison.ui.common.formatDateTime
import io.github.wael3rd.arabemaison.ui.common.rememberSignIn
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette

/** Compte famille : état, connexion, synchro, déconnexion sûre, profils d'un autre compte. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountTab() {
    val app = LocalApp.current
    val st by app.account.status.collectAsState()
    val local by app.state.collectAsState()
    val signIn = rememberSignIn()
    var confirmOut by remember { mutableStateOf(false) }
    var needs by remember { mutableStateOf<List<String>?>(null) }
    var confirmAside by remember { mutableStateOf(false) }

    if (!app.account.configured) {
        AppCard {
            Title("👤 Compte famille", size = 20)
            Muted("La connexion avec Google n'est pas encore activée sur cette version de l'appli. En attendant, la progression reste sur cet appareil.", Modifier.padding(top = 6.dp))
            Muted("Pour ne rien risquer, exporte-la de temps en temps : onglet 👧 Enfants › ⬇️ Tout exporter. Les copies automatiques de l'appli sont dans 🗂️ Sauvegardes.", Modifier.padding(top = 8.dp))
        }
        return
    }
    // Jamais l'identifiant brut du compte : le parent ne le reconnaîtrait pas.
    if (st.mismatchAccount != null) {
        AppCard(background = Palette.redLight, border = Palette.red, modifier = Modifier.testTag("mismatch")) {
            Text("⚠️ Ces profils appartiennent à un autre compte", color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 16.sp)
            Muted("Les profils de cet appareil viennent d'un autre compte Google que celui qui est connecté. Pour ne rien mélanger, mets-les de côté : une copie est gardée et rien n'est perdu.", Modifier.padding(vertical = 6.dp), size = 14)
            ChunkyButton("Mettre ces profils de côté", { confirmAside = true }, kind = ButtonKind.RED, small = true, modifier = Modifier.testTag("set-aside"))
        }
    }
    val user = st.user
    AppCard {
        Title("👤 Compte famille", size = 20)
        if (user != null) {
            Muted("Connecté avec ${user.email}${if (user.name.isNotBlank()) " (${user.name})" else ""}.", Modifier.padding(top = 6.dp), color = Palette.ink)
            Muted("La progression de tous les profils suit ce compte : connecte-toi avec la même adresse sur un autre appareil et tout y est.", Modifier.padding(top = 6.dp), size = 14)
            Muted(
                when (st.state) {
                    SyncState.SYNCING -> "Synchronisation en cours…"
                    SyncState.ERROR -> "⚠️ ${st.error ?: "Synchro impossible pour l'instant"}"
                    else -> if (st.lastSync > 0) "✅ Dernière synchro : ${formatDateTime(st.lastSync, app.clock.zone())}" else "Pas encore synchronisé."
                }, Modifier.padding(top = 6.dp), size = 14,
            )
            if (st.pendingCount > 0) Muted("${st.pendingCount} profil${if (st.pendingCount > 1) "s" else ""} à envoyer au compte.", Modifier.padding(top = 2.dp).testTag("pending"), size = 14, color = Palette.orangeDark)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                ChunkyButton("🔄 Synchroniser maintenant", { app.launch { val r = app.account.syncNow(); app.toast(if (r.state == SyncState.ERROR) "Synchro impossible : ${r.error ?: "pas de connexion"}" else "Progression synchronisée") } }, kind = ButtonKind.BLUE, small = true, modifier = Modifier.testTag("sync-now"))
                ChunkyButton("Se déconnecter", { confirmOut = true }, kind = ButtonKind.GHOST, small = true, modifier = Modifier.testTag("sign-out"))
            }
        } else {
            Muted("Connecte-toi avec ton compte Google : la progression des enfants est sauvegardée et retrouvée sur tous tes appareils (tablette, téléphone…). Chaque famille utilise sa propre adresse.", Modifier.padding(top = 6.dp))
            Muted("À la première connexion, les profils de cet appareil sont ajoutés au compte sans rien perdre ; un profil du même prénom qu'un profil déjà dans le compte est fusionné avec lui.", Modifier.padding(top = 6.dp), size = 14)
            if (st.pendingCount > 0) Muted("${st.pendingCount} profil${if (st.pendingCount > 1) "s" else ""} seront envoyés à la connexion.", Modifier.padding(top = 4.dp).testTag("pending"), size = 14)
            ChunkyButton("Se connecter avec Google", signIn, Modifier.padding(top = 10.dp).testTag("sign-in"), kind = ButtonKind.BLUE)
        }
    }
    if (confirmOut) ConfirmDialog(
        "Se déconnecter ?", "La progression reste dans le compte. Les profils disparaissent de cet appareil jusqu'à la prochaine connexion ; une copie de sauvegarde est gardée juste avant.",
        okText = "Se déconnecter", danger = true, onDismiss = { confirmOut = false },
        onConfirm = {
            confirmOut = false
            app.launch {
                when (val r = app.account.signOut(false)) {
                    SignOutResult.Done -> app.toast("Déconnecté")
                    is SignOutResult.NeedsConfirmation -> needs = r.names
                }
            }
        },
    )
    needs?.let { all ->
        // La synchro glisse une ligne « suppression pas encore écrite » parmi les prénoms : on la traite à part.
        val names = all - io.github.wael3rd.arabemaison.sync.SyncEngine.GONE_UNSENT
        AppDialog({ needs = null }) {
            Title(if (names.isEmpty()) "Un changement n'est pas encore parti" else "Des progrès ne sont pas encore partis", size = 20)
            if (names.isEmpty()) {
                // Rien à envoyer côté progrès : seule une suppression de profil attend encore le compte.
                Muted("La suppression d'un profil, faite sur cet appareil, n'est pas encore arrivée dans le compte.", Modifier.testTag("needs-text"))
                Muted("Le plus sûr est d'attendre la synchro. Si tu te déconnectes quand même, aucun progrès n'est perdu, mais ce profil pourra réapparaître à la prochaine connexion.")
            } else {
                Muted("Ces profils ont des progrès pas encore envoyés au compte : ${names.joinToString(", ")}.", Modifier.testTag("needs-text"))
                Muted("Le plus sûr est d'attendre la synchro. Si tu te déconnectes quand même, ces progrès sont gardés dans une copie protégée (onglet Sauvegardes) qui ne s'efface pas toute seule : rien n'est perdu.")
            }
            DialogButtons {
                ChunkyButton("Attendre", { needs = null; app.launch { app.account.syncNow() } }, small = true)
                ChunkyButton("Se déconnecter quand même", { needs = null; app.launch { app.account.signOut(true); app.toast("Déconnecté, copie gardée") } }, kind = ButtonKind.RED, small = true, modifier = Modifier.testTag("force-sign-out"))
            }
        }
    }
    if (confirmAside) {
        // Comme pour la déconnexion : des progrès pas encore arrivés dans leur compte se disent avant de partir.
        val unsent = local.profiles.filter { it.id in local.dirtyIds }.map { it.name }
        ConfirmDialog(
            if (unsent.isEmpty()) "Mettre ces profils de côté ?" else "Des progrès ne sont pas encore partis",
            if (unsent.isEmpty()) "Les profils de cet appareil quittent la liste (une copie est gardée dans Sauvegardes), puis le compte connecté est utilisé."
            else "Ces profils ont des progrès pas encore arrivés dans leur compte : ${unsent.joinToString(", ")}. Si tu les mets de côté, " +
                "ces progrès sont gardés dans une copie protégée (onglet Sauvegardes) qui ne s'efface pas toute seule : reconnecte l'autre compte, puis restaure-la pour les y envoyer.",
            okText = if (unsent.isEmpty()) "Mettre de côté" else "Mettre de côté quand même", danger = true, onDismiss = { confirmAside = false },
            onConfirm = { confirmAside = false; app.launch { app.account.setAsideLocalProfilesForNewAccount(); app.toast("Profils mis de côté") } },
        )
    }
}
