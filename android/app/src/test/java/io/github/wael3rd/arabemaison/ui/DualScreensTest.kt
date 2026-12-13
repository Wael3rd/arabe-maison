package io.github.wael3rd.arabemaison.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.domain.engine.Exercise
import io.github.wael3rd.arabemaison.domain.engine.SessionBuilder
import io.github.wael3rd.arabemaison.ui.home.PracticeTab
import io.github.wael3rd.arabemaison.ui.lesson.ExerciseCtx
import io.github.wael3rd.arabemaison.ui.lesson.ExerciseView
import io.github.wael3rd.arabemaison.ui.lesson.FakeFeedback
import io.github.wael3rd.arabemaison.ui.lesson.FakeSpeech
import io.github.wael3rd.arabemaison.ui.lesson.Talker
import io.github.wael3rd.arabemaison.ui.theme.AppTheme
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Bascule « Littéraire | Tunisien » : texte affiché, voix, réglage commun gardé. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class DualScreensTest {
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

    @Test fun `bascule - liste Mes mots, texte affiche, voix et reglage garde`() {
        val env = kid()
        host(env) { PracticeTab(onPractice = {}) }
        val w = SessionBuilder.practicePool(env.app.content.value!!, env.repo.state.value.me!!).first { it.tn.isNotEmpty() && it.tn != it.ar }
        val list = rule.onNode(hasScrollAction())
        list.performScrollToNode(hasTestTag("dual-row-${w.id}"))
        rule.onNode(hasText(w.ar) and hasAnyAncestor(hasTestTag("dual-row-${w.id}"))).assertExists()
        rule.onNode(hasText(w.tn) and hasAnyAncestor(hasTestTag("dual-row-${w.id}"))).assertDoesNotExist()
        list.performScrollToNode(hasTestTag("dual-tn"))
        rule.onNodeWithTag("dual-tn").performClick()
        rule.waitForIdle()
        assertThat(env.repo.state.value.settings.view).isEqualTo("tn")
        list.performScrollToNode(hasTestTag("dual-row-${w.id}"))
        rule.onNode(hasText(w.tn) and hasAnyAncestor(hasTestTag("dual-row-${w.id}"))).assertExists()
        rule.onNode(hasText(w.ar) and hasAnyAncestor(hasTestTag("dual-row-${w.id}"))).assertDoesNotExist()
        rule.onNode(hasContentDescription("Écouter") and hasAnyAncestor(hasTestTag("dual-row-${w.id}"))).performClick()
        assertThat(env.speaker.spoken.last()).isEqualTo(w.tn)
    }

    @Test fun `bascule - carte Nouveau mot, basculer fait entendre l'autre langue`() {
        val env = kid()
        runBlocking { env.load() }
        val w = env.app.content.value!!.allWords.first { it.tn.isNotEmpty() && it.tn != it.ar }
        val solo = env.app.content.value!!.allWords.firstOrNull { it.tn.isEmpty() }
        host(env) {
            val st by env.app.state.collectAsState()
            val talker = remember { Talker(env.speaker, true) }
            val ctx = ExerciseCtx(
                talker = talker, feedback = FakeFeedback(), settings = st.settings, speech = FakeSpeech(), verdict = null,
                meaning = { null }, onAnswer = {}, onMatchPair = { _, _ -> }, onMatchDone = {}, onSkip = {}, onCantSpeak = {}, onCantListen = {},
                onView = { m -> env.app.launch { env.repo.updateSettings { it.copy(view = m) } } },
            )
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ExerciseView(Exercise.Intro(w), ctx)
                if (solo != null) ExerciseView(Exercise.Intro(solo), ctx)
            }
        }
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        assertThat(env.speaker.spoken).contains(w.ar)
        rule.onNode(hasTestTag("intro-ar") and hasText(w.ar)).assertExists()
        rule.onNodeWithTag("dual-tn").performClick()
        rule.waitForIdle()
        assertThat(env.speaker.spoken.last()).isEqualTo(w.tn)
        rule.onNode(hasTestTag("intro-ar") and hasText(w.tn)).assertExists()
        assertThat(env.repo.state.value.settings.view).isEqualTo("tn")
        // Le 🔊 lit le texte affiché.
        rule.onNode(hasContentDescription("Écouter") and hasAnyAncestor(hasTestTag("intro-card") and hasAnyDescendant(hasTestTag("dual-switch")))).performClick()
        assertThat(env.speaker.spoken.last()).isEqualTo(w.tn)
        rule.onNodeWithTag("dual-ar").performClick()
        rule.waitForIdle()
        assertThat(env.speaker.spoken.last()).isEqualTo(w.ar)
        // Un mot sans tunisien : pas de bascule, littéraire seul (une seule bascule à l'écran).
        if (solo != null) rule.onNode(hasTestTag("intro-ar") and hasText(solo.ar)).assertExists()
    }
}
