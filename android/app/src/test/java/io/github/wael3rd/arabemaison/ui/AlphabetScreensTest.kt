package io.github.wael3rd.arabemaison.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.domain.alphabet.Alphabet
import io.github.wael3rd.arabemaison.domain.model.DoneMark
import io.github.wael3rd.arabemaison.domain.model.WordStat
import io.github.wael3rd.arabemaison.ui.home.AlphabetTab
import io.github.wael3rd.arabemaison.ui.home.HomeScreen
import io.github.wael3rd.arabemaison.ui.parent.KidsTab
import io.github.wael3rd.arabemaison.ui.theme.AppTheme
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class AlphabetScreensTest {
    @get:Rule val rule = createComposeRule()

    private fun kid(): TestEnv {
        val env = TestEnv()
        runBlocking { val p = env.repo.addProfile("Sami", "🐼", "#DDF0FB"); env.repo.select(p.id) }
        return env
    }

    private fun host(env: TestEnv, content: @Composable () -> Unit) {
        runBlocking { env.load() }
        rule.setContent {
            CompositionLocalProvider(LocalApp provides env.app, LocalReduceMotion provides true) { AppTheme { content() } }
        }
    }

    private fun tab(env: TestEnv, onEtape: (Int) -> Unit = {}, onFlash: () -> Unit = {}) =
        host(env) { AlphabetTab(active = true, onEtape = onEtape, onFlash = onFlash, onPractice = {}) }

    private fun tapTile(id: String) {
        rule.onNodeWithTag("abc-list").performScrollToNode(hasTestTag("abc-tile-$id"))
        rule.onNodeWithTag("abc-tile-$id").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun bounds(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
    /** Taille d'un élément (sa position bouge quand la liste défile, pas sa taille). */
    private fun size(tag: String) = bounds(tag).let { it.width to it.height }

    @Test fun `tableau - 28 lettres en 7 paquets et 3 signes bonus`() {
        val env = kid()
        tab(env)
        for (gi in Alphabet.GROUPS.indices) {
            rule.onNodeWithTag("abc-list").performScrollToNode(hasTestTag("abc-play-$gi"))
            rule.onNodeWithTag("abc-play-$gi").assertExists()
        }
        for (L in Alphabet.LETTERS) {
            rule.onNodeWithTag("abc-list").performScrollToNode(hasTestTag("abc-tile-${L.id}"))
            rule.onNodeWithTag("abc-tile-${L.id}").assertExists()
        }
        // Chaque tuile est dans la ligne de son paquet.
        for ((gi, g) in Alphabet.GROUPS.withIndex()) for (c in g) {
            val L = Alphabet.byL.getValue(c.toString())
            rule.onNodeWithTag("abc-list").performScrollToNode(hasTestTag("abc-tile-${L.id}"))
            rule.onNode(hasTestTag("abc-tile-${L.id}") and hasAnyAncestor(hasTestTag("abc-row-$gi"))).assertExists()
        }
    }

    @Test fun `toucher une lettre la lit par son nom court et l'affiche dans l'encadre`() {
        val env = kid()
        tab(env)
        tapTile("ab:ba")
        assertThat(env.speaker.spoken.last()).isEqualTo("بَا")
        rule.onNodeWithTag("abc-scene").assert(hasText("ba", substring = true)).assert(hasText("« b » comme bateau", substring = true))
        tapTile("ab:hamza")
        assertThat(env.speaker.spoken.last()).isEqualTo("هَمْزَةْ")
        rule.onNodeWithTag("abc-scene").assert(hasText("hamza", substring = true))
    }

    @Test fun `la recitation lit les 28 lettres dans l'ordre, par paquets`() {
        val env = kid()
        tab(env)
        rule.onNodeWithTag("abc-recite").performClick()
        rule.onNode(hasTestTag("abc-recite") and hasContentDescription("Arrêter")).assertExists()
        rule.mainClock.advanceTimeBy(45_000)
        rule.waitForIdle()
        assertThat(env.speaker.spoken).isEqualTo(Alphabet.CORE.map { it.name })
        // Fin : le bouton revient, l'encadré montre la dernière lettre dite.
        rule.onNode(hasTestTag("abc-recite") and hasContentDescription("Réciter l'alphabet")).assertExists()
        rule.onNodeWithTag("abc-scene").assert(hasText("ya", substring = true))
    }

    @Test fun `repete apres moi - le paquet en mode A toi, puis retour a la derniere lettre`() {
        val env = kid()
        tab(env)
        rule.onNodeWithTag("abc-echo").performClick()
        rule.onNodeWithTag("abc-play-0").performClick()
        rule.mainClock.advanceTimeBy(4 * 950L + 300)
        rule.waitForIdle()
        assertThat(env.speaker.spoken).isEqualTo(Alphabet.group(0).map { it.name })
        rule.onNodeWithTag("abc-scene").assert(hasText("À toi !", substring = true))
        rule.mainClock.advanceTimeBy(Alphabet.echoMs(0, slow = false) + 500)
        rule.waitForIdle()
        rule.onNodeWithTag("abc-scene").assert(hasText("tha", substring = true))
        rule.onNode(hasTestTag("abc-scene") and hasText("À toi !", substring = true)).assertDoesNotExist()
    }

    @Test fun `l'encadre et les commandes gardent leurs dimensions, lettre longue ou courte`() {
        val env = kid()
        tab(env)
        tapTile("ab:dal") // nom court, son court
        val scene = size("abc-scene"); val head = size("abc-head"); val now = size("abc-now"); val btn = size("abc-recite")
        val lines = listOf("abc-l1", "abc-l2", "abc-l3").map(::size)
        tapTile("ab:tamarbouta") // nom long en deux mots, son long
        assertThat(size("abc-scene")).isEqualTo(scene)
        assertThat(size("abc-head")).isEqualTo(head)
        assertThat(size("abc-now")).isEqualTo(now)
        assertThat(listOf("abc-l1", "abc-l2", "abc-l3").map(::size)).isEqualTo(lines)
        tapTile("ab:7a") // son sur deux lignes
        assertThat(size("abc-scene")).isEqualTo(scene)
        assertThat(size("abc-head")).isEqualTo(head)
        // Sans défilement, l'encadré ne bouge pas non plus d'une lettre à l'autre.
        val at = bounds("abc-scene")
        rule.onNodeWithTag("abc-tile-ab:ba").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertThat(bounds("abc-scene")).isEqualTo(at)
        // Pendant la récitation (bouton « Arrêter ») et en mode « À toi ! » : mêmes dimensions.
        rule.onNodeWithTag("abc-echo").performClick()
        rule.onNodeWithTag("abc-play-6").performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(5 * 950L + 300)
        rule.waitForIdle()
        rule.onNodeWithTag("abc-scene").assert(hasText("À toi !", substring = true))
        assertThat(size("abc-scene")).isEqualTo(scene)
        assertThat(size("abc-head")).isEqualTo(head)
        assertThat(size("abc-recite")).isEqualTo(btn)
    }

    @Test fun `afficher, toucher, reciter et ouvrir une fiche ne cree aucune entree de progression`() {
        val env = kid()
        tab(env)
        tapTile("ab:alif"); tapTile("ab:ya"); tapTile("ab:lamalif")
        rule.onNodeWithTag("abc-fiche").performClick()
        rule.onNodeWithTag("letter-card").assertExists()
        rule.onNodeWithTag("fiche-close").performClick()
        rule.onNodeWithTag("abc-play-2").performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(10_000)
        rule.waitForIdle()
        val me = env.repo.state.value.me!!
        assertThat(me.words).isEmpty()
        assertThat(me.done).isEmpty()
        assertThat(me.xp).isEqualTo(0)
    }

    @Test fun `apprendre - commencer l'etape 1, defi eclair et etapes suivantes verrouillees`() {
        val env = kid()
        var started: Int? = null
        tab(env, onEtape = { started = it })
        rule.onNodeWithTag("abc-list").performScrollToNode(hasTestTag("abc-flash"))
        rule.onNodeWithText("⚡ DÉFI ÉCLAIR").assertIsNotEnabled()
        rule.onNodeWithTag("abc-known").assert(hasText("0 lettres sur 28 bien connues"))
        rule.onNodeWithText("COMMENCER : ÉTAPE 1").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(started).isEqualTo(0)
        rule.onNodeWithTag("abc-list").performScrollToNode(hasTestTag("abc-etape-1"))
        rule.onNodeWithTag("abc-etape-1").assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick)) // verrouillée
        rule.onNodeWithTag("abc-etape-0").assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
    }

    @Test fun `apprendre - apres l'etape 1, continuer l'etape 2 et defi eclair ouvert`() {
        val env = kid()
        runBlocking {
            env.repo.updateProfile(env.repo.state.value.currentId!!) {
                it.copy(done = mapOf("ab:etape1" to DoneMark(1, 1)), words = Alphabet.CORE.take(4).associate { L -> L.id to WordStat(3, 3, 1) })
            }
        }
        var flash = 0
        var started: Int? = null
        tab(env, onEtape = { started = it }, onFlash = { flash++ })
        rule.onNodeWithTag("abc-list").performScrollToNode(hasTestTag("abc-flash"))
        rule.onNodeWithTag("abc-known").assert(hasText("4 lettres sur 28 bien connues"))
        rule.onNodeWithText("⚡ DÉFI ÉCLAIR").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(flash).isEqualTo(1)
        rule.onNodeWithText("CONTINUER : ÉTAPE 2").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(started).isEqualTo(1)
    }

    @Test fun `onglet Alphabet entre Parcours et Entraine-toi, et changer d'onglet arrete la recitation`() {
        val env = kid()
        host(env) { HomeScreen(onLesson = {}, onPractice = {}, onSwitch = {}, onParent = {}) }
        val path = bounds("tab-PATH"); val abc = bounds("tab-ABC"); val practice = bounds("tab-PRACTICE")
        assertThat(abc.left).isGreaterThan(path.left)
        assertThat(practice.left).isGreaterThan(abc.left)
        rule.onNodeWithTag("tab-ABC").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("abc-recite").performClick()
        rule.mainClock.advanceTimeBy(2_000)
        rule.onNodeWithTag("tab-PRACTICE").performClick()
        rule.waitForIdle()
        val said = env.speaker.spoken.size
        assertThat(said).isAtLeast(1)
        rule.mainClock.advanceTimeBy(10_000)
        rule.waitForIdle()
        assertThat(env.speaker.spoken.size).isEqualTo(said)
    }

    @Test fun `espace parent - lettres comptees a part`() {
        val env = TestEnv()
        runBlocking {
            env.load()
            val w = env.app.content.value!!.allWords.first()
            val p = env.repo.addProfile("Hana", "🐧", "#DDF0FB"); env.repo.select(p.id)
            env.repo.updateProfile(p.id) {
                it.copy(
                    words = mapOf(w.id to WordStat(3, 3, 1), "ab:ba" to WordStat(4, 4, 1), "ab:ta" to WordStat(3, 3, 1), "ab:tha" to WordStat(1, 1, 1)),
                    done = mapOf("u1-learn1" to DoneMark(1, 1), "ab:etape1" to DoneMark(1, 1)),
                )
            }
        }
        host(env) { Column(Modifier.verticalScroll(rememberScrollState())) { KidsTab() } }
        rule.onNodeWithTag("kid-stats-Hana").assert(hasText("1 étapes · 1 mots bien connus · 2 lettres", substring = true))
    }
}
