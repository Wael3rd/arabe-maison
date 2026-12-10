package io.github.wael3rd.arabemaison.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.data.InMemoryProgressRepository
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.sync.CloudUser
import io.github.wael3rd.arabemaison.sync.SignOutResult
import io.github.wael3rd.arabemaison.sync.SyncState
import io.github.wael3rd.arabemaison.sync.SyncStatus
import io.github.wael3rd.arabemaison.ui.common.formatDateTime
import io.github.wael3rd.arabemaison.ui.parent.AccountTab
import io.github.wael3rd.arabemaison.ui.parent.BackupsTab
import io.github.wael3rd.arabemaison.ui.parent.KidsTab
import io.github.wael3rd.arabemaison.ui.parent.ParentScreen
import io.github.wael3rd.arabemaison.ui.parent.PinDialog
import io.github.wael3rd.arabemaison.ui.parent.noAccountReminder
import io.github.wael3rd.arabemaison.ui.theme.AppTheme
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.ZoneOffset

/** Espace parent : ce qui protège la progression (comptes, copies protégées, rappel sans compte). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ParentDataSafetyUiTest {
    @get:Rule val rule = createComposeRule()

    private val signedIn = CloudUser("uidConnecte", "parent@example.com")

    private fun host(env: TestEnv, scroll: Boolean = true, content: @Composable () -> Unit) {
        runBlocking { env.load() }
        rule.setContent {
            CompositionLocalProvider(LocalApp provides env.app, LocalReduceMotion provides true) {
                AppTheme {
                    if (scroll) Column(Modifier.verticalScroll(rememberScrollState())) { content() } else content()
                    PinDialog(env.app)
                }
            }
        }
    }

    private fun inDialog(text: String) = rule.onNode(hasText(text, substring = true) and hasAnyAncestor(isDialog()))

    // ---------------------------------------------------------------- point 6

    @Test fun `autre compte - jamais l'identifiant brut`() {
        val env = TestEnv(configured = true)
        runBlocking { env.repo.addProfile("Hana", "🐧", "#DDF0FB") }
        env.account.status.value = SyncStatus(state = SyncState.ERROR, user = signedIn, mismatchAccount = "uidSecretA42")
        host(env) { AccountTab() }
        rule.onNodeWithTag("mismatch").assertExists()
        rule.onAllNodesWithText("uidSecretA42", substring = true, useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithText("d'un autre compte Google que celui qui est connecté", substring = true).assertExists()
    }

    @Test fun `deconnexion - confirmation sans prenom reste comprehensible`() {
        val env = TestEnv(configured = true)
        env.account.status.value = SyncStatus(state = SyncState.OK, user = signedIn)
        env.account.signOutResult = SignOutResult.NeedsConfirmation(emptyList())
        host(env) { AccountTab() }
        rule.onNodeWithTag("sign-out").performClick()
        inDialog("SE DÉCONNECTER").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("needs-text").assertExists()
        inDialog("La suppression d'un profil, faite sur cet appareil, n'est pas encore arrivée dans le compte").assertExists()
        rule.onAllNodesWithText("compte : .", substring = true).assertCountEquals(0)
    }

    @Test fun `deconnexion - confirmation avec prenoms`() {
        val env = TestEnv(configured = true)
        env.account.status.value = SyncStatus(state = SyncState.OK, user = signedIn)
        env.account.signOutResult = SignOutResult.NeedsConfirmation(listOf("Hana", "Adam"))
        host(env) { AccountTab() }
        rule.onNodeWithTag("sign-out").performClick()
        inDialog("SE DÉCONNECTER").performClick()
        rule.waitForIdle()
        inDialog("pas encore envoyés au compte : Hana, Adam.").assertExists()
        inDialog("copie protégée").assertExists()
    }

    // ---------------------------------------------------------------- point 2

    @Test fun `mise de cote - les progres non envoyes sont dits avant`() {
        val env = TestEnv(configured = true)
        runBlocking { env.repo.addProfile("Hana", "🐧", "#DDF0FB") } // jamais envoyé
        env.account.status.value = SyncStatus(state = SyncState.ERROR, user = signedIn, mismatchAccount = "uidA")
        host(env) { AccountTab() }
        rule.onNodeWithTag("set-aside").performClick()
        inDialog("pas encore arrivés dans leur compte : Hana.").assertExists()
        inDialog("copie protégée").assertExists()
        assertThat(env.account.setAsideCalls).isEqualTo(0)
        inDialog("METTRE DE CÔTÉ QUAND MÊME").performClick()
        rule.waitForIdle()
        assertThat(env.account.setAsideCalls).isEqualTo(1)
    }

    @Test fun `mise de cote - tout est envoye, confirmation simple`() {
        val env = TestEnv(configured = true)
        runBlocking {
            val p = env.repo.addProfile("Hana", "🐧", "#DDF0FB")
            env.repo.confirmSent(mapOf(p.id to p))
        }
        env.account.status.value = SyncStatus(state = SyncState.ERROR, user = signedIn, mismatchAccount = "uidA")
        host(env) { AccountTab() }
        rule.onNodeWithTag("set-aside").performClick()
        inDialog("Mettre ces profils de côté ?").assertExists()
        rule.onAllNodesWithText("copie protégée", substring = true).assertCountEquals(0)
    }

    /** Dépôt en mémoire dont une copie vient d'un autre compte et est protégée. */
    private class OtherAccountRepo(clock: AppClock) : InMemoryProgressRepository(clock, "dtest") {
        val kept = MutableStateFlow<Set<Long>>(emptySet())
        val deleted = mutableListOf<Long>()
        override suspend fun backupFromOtherAccount(backupId: Long) = true
        override fun keptBackups(): Flow<Set<Long>> = kept
        override suspend fun deleteBackup(backupId: Long) { deleted += backupId; kept.value = kept.value - backupId }
    }

    @Test fun `copies - restaurer une copie d'un autre compte demande confirmation, la copie protegee se supprime a la main`() {
        val clock = FixedClock()
        val repo = OtherAccountRepo(clock)
        val env = TestEnv(clock, repo = repo)
        val id = runBlocking { repo.addProfile("Hana", "🐧", "#DDF0FB"); repo.backupNow("déconnexion") }
        repo.kept.value = setOf(id)
        host(env) { BackupsTab() }
        rule.onNodeWithTag("kept-$id").assertExists()
        rule.onNodeWithTag("restore-$id").performClick()
        rule.waitForIdle()
        inDialog("Copie d'un autre compte").assertExists()
        inDialog("un autre compte Google que celui d'aujourd'hui").assertExists()
        inDialog("ANNULER").performClick()
        rule.onNodeWithTag("delete-backup-$id").performClick()
        inDialog("ne pourront plus être retrouvés").assertExists()
        inDialog("SUPPRIMER LA COPIE").performClick()
        rule.waitForIdle()
        assertThat(repo.deleted).containsExactly(id)
        rule.onNodeWithTag("kept-$id").assertDoesNotExist()
    }

    // ---------------------------------------------------------------- point 4

    @Test fun `import - la version web connectee ou a connecter ne s'importe pas`() {
        val env = TestEnv()
        host(env) { KidsTab() }
        rule.onNodeWithTag("import-web-warning").assertExists()
        rule.onNodeWithText("Si la version web est connectée à un compte Google, ou si tu comptes l'y connecter un jour, n'importe pas son fichier", substring = true).assertExists()
        rule.onNodeWithText("connecte-toi plutôt ici avec ce même compte", substring = true).assertExists()
    }

    // ---------------------------------------------------------------- point 5

    @Test fun `rappel sans compte - tant qu'il y a de la progression et pas de compte`() {
        val env = TestEnv()
        val p = runBlocking { env.repo.addProfile("Hana", "🐧", "#DDF0FB") }
        host(env, scroll = false) { ParentScreen(onClose = {}) }
        rule.onNodeWithTag("no-account-reminder").assertDoesNotExist() // rien à perdre encore
        runBlocking { env.repo.updateProfile(p.id) { ProfileOps.addXp(it, 10, env.clock.today()) } }
        rule.waitForIdle()
        rule.onNodeWithTag("no-account-reminder").assertExists()
        rule.onNodeWithText("Sans compte Google, la progression n'existe que sur ce téléphone", substring = true).assertExists()
        rule.onNodeWithText("Aucun export pour l'instant.", substring = true).assertExists()
        env.account.status.value = SyncStatus(state = SyncState.OK, user = signedIn)
        rule.waitForIdle()
        rule.onNodeWithTag("no-account-reminder").assertDoesNotExist()
    }

    private class ExportedRepo(clock: AppClock, at: Long) : InMemoryProgressRepository(clock, "dtest") {
        override val lastExportAt: StateFlow<Long> = MutableStateFlow(at)
    }

    @Test fun `rappel sans compte - heure du dernier export`() {
        val clock = FixedClock()
        val at = clock.at - 3 * 86_400_000L
        val env = TestEnv(clock, configured = true, repo = ExportedRepo(clock, at))
        runBlocking { val p = env.repo.addProfile("Hana", "🐧", "#DDF0FB"); env.repo.updateProfile(p.id) { ProfileOps.mark(it, "u1w1", true, clock.now()) } }
        host(env, scroll = false) { ParentScreen(onClose = {}) }
        rule.onNodeWithText("connecte-toi ou exporte une copie de temps en temps", substring = true).assertExists()
        rule.onNodeWithText("Dernier export : ${formatDateTime(at, ZoneOffset.UTC)}.", substring = true).assertExists()
        assertThat(noAccountReminder(false, 0, ZoneOffset.UTC)).isEqualTo(
            "Sans compte Google, la progression n'existe que sur ce téléphone : exporte une copie de temps en temps (onglet 👧 Enfants › ⬇️ Tout exporter). Aucun export pour l'instant.",
        )
    }
}
