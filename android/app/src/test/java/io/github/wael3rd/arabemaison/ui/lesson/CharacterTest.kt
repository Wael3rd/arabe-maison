package io.github.wael3rd.arabemaison.ui.lesson

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CharacterTest {
    @get:Rule val rule = createComposeRule()

    @Test fun `chaque couple personnage-etat pointe vers une ressource raw existante`() {
        val res = InstrumentationRegistry.getInstrumentation().targetContext.resources
        for (who in Who.values()) for (state in CharState.values()) {
            val id = characterRes(who, state)
            assertThat(id).isNotEqualTo(0)
            res.openRawResource(id).use { assertThat(it.read()).isAtLeast(0) }
        }
    }

    @Test fun `Youssef n'a pas de niveau et retombe sur content`() {
        assertThat(characterRes(Who.YOUSSEF, CharState.NIVEAU)).isEqualTo(characterRes(Who.YOUSSEF, CharState.CONTENT))
        assertThat(effectiveState(Who.YOUSSEF, CharState.NIVEAU)).isEqualTo(CharState.CONTENT)
        assertThat(effectiveState(Who.SARAH, CharState.NIVEAU)).isEqualTo(CharState.NIVEAU)
    }

    @Test fun `moins d'animations - pose fixe = pose sur nombre d'images`() {
        assertThat(poseProgress(CharState.REPOS)).isEqualTo(0f)
        assertThat(poseProgress(CharState.PARLE)).isEqualTo(28f / 48f)
        assertThat(poseProgress(CharState.TRISTE)).isEqualTo(45f / 90f)
        assertThat(poseProgress(CharState.NIVEAU)).isEqualTo(45f / 84f)
        for (s in CharState.values()) assertThat(poseProgress(s)).isIn(com.google.common.collect.Range.closedOpen(0f, 1f))
    }

    @Test fun `affichage sans plantage, animations normales et reduites, 72 a 150 dp`() {
        rule.setContent {
            for (reduce in listOf(false, true)) CompositionLocalProvider(LocalReduceMotion provides reduce) {
                Character(Who.SARAH, CharState.FETE, Modifier.size(150.dp))
                Mascot(MascotMood.SAD, Modifier.size(72.dp), Who.YOUSSEF)
            }
        }
        rule.waitForIdle()
    }
}
