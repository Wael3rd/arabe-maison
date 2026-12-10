package io.github.wael3rd.arabemaison.ui.rewards

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.wael3rd.arabemaison.TestSupport
import io.github.wael3rd.arabemaison.domain.Dates
import io.github.wael3rd.arabemaison.domain.model.DoneMark
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.WordStat
import io.github.wael3rd.arabemaison.domain.rewards.Badges
import io.github.wael3rd.arabemaison.domain.rewards.Quests
import io.github.wael3rd.arabemaison.ui.theme.AppTheme
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h2000dp-xxhdpi")
class RewardsUiTest {
    @get:Rule val rule = createComposeRule()

    private val c = TestSupport.content
    private val today = LocalDate.of(2026, 12, 10)

    @Test fun `la carte des quetes, la section des badges et le niveau s'affichent`() {
        val at = today.atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val p = Profile(
            id = "p", xp = 30, days = mapOf(Dates.key(today) to 30),
            done = mapOf("u1-dialogue" to DoneMark(1, at)),
            words = c.allWords.take(12).associate { it.id to WordStat(3, 3, at) },
        )
        val quests = Quests.forDay(p, c, today, ZoneOffset.UTC, 20)
        rule.setContent {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                AppTheme {
                    Column {
                        QuestsCard(quests)
                        FennecLevelCard(Badges.level(12))
                        BadgesSection(Badges.all(p, c, today))
                    }
                }
            }
        }
        rule.onNodeWithText("Quêtes du jour").assertIsDisplayed()
        quests.forEach { rule.onNodeWithTag("quest-${it.id}").assertExists() }
        rule.onNode(androidx.compose.ui.test.hasTestTag("quest-check-seance"), useUnmergedTree = true).assertExists() // jeudi : dialogue fait aujourd'hui
        rule.onNodeWithText("Fennec niveau 2").assertExists()
        rule.onNodeWithText("Mes badges").assertExists()
        rule.onNodeWithTag("badge-word10").assertExists()
        rule.onNode(hasContentDescription("Badge Premier mot, obtenu")).assertExists()
        rule.onNode(hasContentDescription("Badge 100 mots, pas encore : Connaître bien 100 mots")).assertExists()
    }
}
