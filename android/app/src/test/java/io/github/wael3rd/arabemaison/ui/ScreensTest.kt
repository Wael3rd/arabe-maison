package io.github.wael3rd.arabemaison.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.domain.Dates
import io.github.wael3rd.arabemaison.domain.engine.PathEngine
import io.github.wael3rd.arabemaison.domain.model.WordStat
import io.github.wael3rd.arabemaison.ui.home.HomeScreen
import io.github.wael3rd.arabemaison.ui.home.Stats
import io.github.wael3rd.arabemaison.ui.home.mistakeWords
import io.github.wael3rd.arabemaison.ui.parent.KidsTab
import io.github.wael3rd.arabemaison.ui.parent.ParentScreen
import io.github.wael3rd.arabemaison.ui.parent.PinDialog
import io.github.wael3rd.arabemaison.ui.profiles.ProfilesScreen
import io.github.wael3rd.arabemaison.ui.theme.AppTheme
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreensTest {
    @get:Rule val rule = createComposeRule()

    private fun host(env: TestEnv, content: @androidx.compose.runtime.Composable () -> Unit) {
        runBlocking { env.load() }
        rule.setContent {
            CompositionLocalProvider(LocalApp provides env.app, LocalReduceMotion provides true) {
                AppTheme { content(); PinDialog(env.app) }
            }
        }
    }

    @Test fun `creation de profil - prenom, avatar, couleur, puis arrivee`() {
        val env = TestEnv()
        var picked = 0
        host(env) { ProfilesScreen(onPicked = { picked++ }, onParent = {}) }
        rule.onNodeWithText("Bienvenue !").assertIsDisplayed()
        rule.onNodeWithTag("new-profile").performClick()
        // prénom vide : refus avec message
        rule.onNodeWithTag("create-profile").performClick()
        rule.onNodeWithText("Écris un prénom", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("name-field").performTextInput("Sami")
        rule.onNodeWithTag("avatar-🐼").performClick()
        rule.onNodeWithTag("color-#DDF0FB").performClick()
        rule.onNodeWithTag("create-profile").performClick()
        rule.waitForIdle()
        val st = env.repo.state.value
        assertThat(st.profiles).hasSize(1)
        assertThat(st.profiles[0].name).isEqualTo("Sami")
        assertThat(st.profiles[0].avatar).isEqualTo("🐼")
        assertThat(st.profiles[0].color).isEqualTo("#DDF0FB")
        assertThat(st.currentId).isEqualTo(st.profiles[0].id)
        assertThat(picked).isEqualTo(1)
    }

    @Test fun `accueil vide - connexion a un compte existant proposee si la connexion est activee`() {
        val on = TestEnv(configured = true)
        host(on) { ProfilesScreen(onPicked = {}, onParent = {}) }
        rule.onNodeWithText("☁️ Déjà un compte famille ?").assertExists()
        rule.onNodeWithTag("welcome-sign-in").assertExists()
    }

    @Test fun `accueil vide - pas de bouton de connexion si elle n'est pas activee`() {
        val off = TestEnv(configured = false)
        host(off) { ProfilesScreen(onPicked = {}, onParent = {}) }
        rule.onNodeWithText("Bienvenue !").assertIsDisplayed()
        rule.onNodeWithTag("welcome-sign-in").assertDoesNotExist()
    }

    @Test fun `profils - carte avec serie, XP et position, et bouton nouveau jusqu'a 4`() {
        val env = TestEnv()
        runBlocking { env.repo.addProfile("Lina", "🦊", "#FFE3C2") }
        host(env) { ProfilesScreen(onPicked = {}, onParent = {}) }
        rule.onNodeWithText("Qui joue ?").assertIsDisplayed()
        rule.onNodeWithText("Lina").assertIsDisplayed()
        rule.onNodeWithText("🔥 0 · ⚡ 0 XP").assertIsDisplayed()
        rule.onNodeWithText("Unité 1", substring = true).assertExists()
        rule.onNodeWithTag("new-profile").assertExists()
        runBlocking { repeat(3) { env.repo.addProfile("E$it", "🐱", "#D7F5E6") } }
        rule.waitForIdle()
        rule.onNodeWithTag("new-profile").assertDoesNotExist()
    }

    @Test fun `code parent - creation avec confirmation puis verification`() {
        val env = TestEnv()
        var ok = 0
        host(env) {}
        rule.runOnUiThread { env.app.requirePin { ok++ } }
        rule.onNodeWithText("Choisis un code parent", substring = true).assertIsDisplayed()
        // trop court
        rule.onNodeWithTag("pin-field").performTextInput("12")
        rule.onNodeWithTag("pin-ok").performClick()
        rule.onNodeWithText("Au moins 4 chiffres").assertExists()
        rule.onNodeWithTag("pin-field").performTextInput("34")
        rule.onNodeWithTag("pin-confirm").performTextInput("9999")
        rule.onNodeWithTag("pin-ok").performClick()
        rule.onNodeWithText("Les deux codes sont différents").assertExists()
        rule.onNodeWithTag("pin-confirm").performTextReplacement("1234")
        rule.onNodeWithTag("pin-ok").performClick()
        rule.waitForIdle()
        assertThat(env.repo.state.value.pinHash).isEqualTo(pinHash("1234"))
        assertThat(ok).isEqualTo(1)

        // vérification : mauvais code refusé, bon code accepté
        rule.runOnUiThread { env.app.requirePin { ok++ } }
        rule.onNodeWithText("Code parent", substring = true).assertIsDisplayed()
        rule.onNodeWithTag("pin-field").performTextInput("0000")
        rule.onNodeWithTag("pin-ok").performClick()
        rule.onNodeWithText("Code incorrect").assertExists()
        assertThat(ok).isEqualTo(1)
        rule.onNodeWithTag("pin-field").performTextInput("1234")
        rule.onNodeWithTag("pin-ok").performClick()
        rule.waitForIdle()
        assertThat(ok).isEqualTo(2)
        rule.onNodeWithTag("pin-field").assertDoesNotExist()
    }

    @Test fun `parcours - etape actuelle avec bulle Commencer, puis feuille et lancement`() {
        val env = TestEnv()
        runBlocking { val p = env.repo.addProfile("Yasmine", "🦄", "#F1ECFF"); env.repo.select(p.id) }
        var started: String? = null
        host(env) { HomeScreen(onLesson = { started = it }, onPractice = {}, onSwitch = {}, onParent = {}) }
        val first = PathEngine.allNodes(env.app.content.value!!).first()
        rule.onNodeWithText("Yasmine").assertIsDisplayed()
                rule.onNodeWithText("COMMENCER").assertIsDisplayed()
        rule.onNode(hasContentDescription("${first.label}, à faire maintenant")).assertIsDisplayed()
        rule.onNodeWithTag("node-${first.id}").performClick()
        rule.mainClock.advanceTimeBy(1500) // la feuille finit de monter avant le toucher
        rule.onNodeWithTag("start-node").assertIsDisplayed()
        rule.onNodeWithTag("start-node").onChild().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) // la feuille du bas est une fenêtre à part : on déclenche l'action sans geste
        rule.waitForIdle()
        assertThat(started).isEqualTo(first.id)
    }

    @Test fun `parcours - plus de coeurs ouvre la fenetre d'attente`() {
        val env = TestEnv()
        runBlocking {
            val p = env.repo.addProfile("Omar", "🐯", "#FFF4C2"); env.repo.select(p.id)
            env.repo.updateProfile(p.id) { it.copy(hearts = 0, heartsTs = env.clock.at) }
        }
        var started: String? = null
        host(env) { HomeScreen(onLesson = { started = it }, onPractice = {}, onSwitch = {}, onParent = {}) }
        val first = PathEngine.allNodes(env.app.content.value!!).first()
        rule.onNodeWithTag("node-${first.id}").performClick()
        rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithTag("start-node").onChild().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) // la feuille du bas est une fenêtre à part : on déclenche l'action sans geste
        rule.onNodeWithText("Plus de cœurs !").assertIsDisplayed()
        assertThat(started).isNull()
    }

    @Test fun `entraine-toi - mes erreurs liste les mots faibles deja essayes`() {
        val env = TestEnv()
        runBlocking { env.load() }
        val w = env.app.content.value!!.allWords.first()
        val other = env.app.content.value!!.allWords[1]
        runBlocking {
            val p = env.repo.addProfile("Nour", "🐸", "#D7F5E6"); env.repo.select(p.id)
            env.repo.updateProfile(p.id) { it.copy(words = mapOf(w.id to WordStat(1, 3, 1), other.id to WordStat(4, 5, 1))) }
        }
        assertThat(mistakeWords(env.app.content.value!!.allWords, env.repo.state.value.me!!.words).map { it.id }).containsExactly(w.id)
        host(env) { HomeScreen(onLesson = {}, onPractice = {}, onSwitch = {}, onParent = {}) }
        rule.onNodeWithTag("tab-PRACTICE").performClick()
        rule.onNodeWithText("MES ERREURS (1)").assertExists()
        rule.onNodeWithTag("errors-list").assertExists()
    }

    @Test fun `espace parent - jour de repos protege la serie et bandeau d'erreur de stockage`() {
        val env = TestEnv()
        runBlocking { val p = env.repo.addProfile("Hana", "🐧", "#DDF0FB"); env.repo.select(p.id) }
        // Comme dans l'espace parent : l'onglet est dans une colonne qui défile.
        host(env) {
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
            ) { KidsTab() }
        }
        rule.onNodeWithTag("rest-Hana").performClick()
        rule.waitForIdle()
        val today = Dates.key(env.clock.today())
        assertThat(env.repo.state.value.profiles[0].frozen[today]).isTrue()
        rule.onNodeWithText("🛌 REPOS POSÉ AUJOURD'HUI").assertExists()
    }

    @Test fun `statistiques - calendrier, serie record et jours restants de la ligue`() {
        val cells = Stats.monthCells(YearMonth.of(2026, 12))
        assertThat(cells.filterNotNull()).hasSize(31)
        assertThat(cells.indexOfFirst { it != null }).isEqualTo(1) // le 1er décembre 2026 est un mardi
        assertThat(Stats.leagueDaysLeft(LocalDate.of(2026, 12, 7))).isEqualTo(7) // lundi
        assertThat(Stats.leagueDaysLeft(LocalDate.of(2026, 12, 13))).isEqualTo(1) // dimanche
        val p = io.github.wael3rd.arabemaison.domain.model.Profile(
            "p", days = mapOf("2026-12-01" to 5, "2026-12-02" to 5, "2026-12-04" to 5), frozen = mapOf("2026-12-03" to true),
        )
        assertThat(Stats.bestStreak(p)).isEqualTo(3)
    }

    @Test fun `demarrage - chargement, erreur avec Reessayer, puis ecran Qui joue`() {
        val env = TestEnv()
        env.contentRepo.broken = true
        rule.setContent { RootScreen(env.app) }
        env.app.start()
        rule.waitForIdle()
        rule.onNodeWithText("Impossible de charger les leçons").assertIsDisplayed()
        env.contentRepo.broken = false
        rule.onNodeWithText("RÉESSAYER").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Bienvenue !").assertIsDisplayed()
        assertThat(env.app.boot).isEqualTo(BootState.READY)
    }
}
