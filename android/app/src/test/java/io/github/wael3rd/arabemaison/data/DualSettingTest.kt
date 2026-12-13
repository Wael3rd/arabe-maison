package io.github.wael3rd.arabemaison.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.domain.model.ProfileCodec
import io.github.wael3rd.arabemaison.domain.model.Settings
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** La bascule « Littéraire | Tunisien » et le record du défi éclair sont des réglages de l'appareil, gardés d'une ouverture à l'autre. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class DualSettingTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun `bascule et record gardes apres reouverture`() = runBlocking {
        val d = Device(File(tmp.root, "a.db"), FakeClock())
        try {
            d.repo.load()
            assertThat(d.repo.state.value.settings.view).isEqualTo("ar")
            d.repo.updateSettings { it.copy(view = "tn", abcBest = mapOf("p1" to 12)) }
            d.reopen()
            d.repo.load()
            assertThat(d.repo.state.value.settings.view).isEqualTo("tn")
            assertThat(d.repo.state.value.settings.abcBest).containsExactly("p1", 12)
            assertThat(d.repo.state.value.profiles).isEmpty() // un réglage, pas de la progression
        } finally { d.db.close() }
    }

    @Test fun `reglages enregistres avant la bascule - litteraire par defaut, rien d'autre ne change`() {
        val old = """{"voiceName":"x","rate":0.7,"dailyGoal":40,"unlockAll":true}"""
        val s = ProfileCodec.json.decodeFromString<Settings>(old)
        assertThat(s.view).isEqualTo("ar")
        assertThat(s.abcBest).isEmpty()
        assertThat(s).isEqualTo(Settings(voiceName = "x", rate = 0.7f, dailyGoal = 40, unlockAll = true))
    }
}
