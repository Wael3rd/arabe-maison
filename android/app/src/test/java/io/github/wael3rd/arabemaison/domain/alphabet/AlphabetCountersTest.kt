package io.github.wael3rd.arabemaison.domain.alphabet

import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.TestSupport
import io.github.wael3rd.arabemaison.domain.model.DoneMark
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.WordStat
import io.github.wael3rd.arabemaison.domain.rewards.Badges
import io.github.wael3rd.arabemaison.domain.rewards.Quests
import io.github.wael3rd.arabemaison.ui.home.Stats
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** La progression de l'alphabet (ab:…) est comptée à part : aucun compteur du cours ne la voit. */
class AlphabetCountersTest {
    private val c = TestSupport.content
    private val thu = LocalDate.of(2026, 12, 10)
    private val today = thu.atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    /** Un profil qui n'a pratiqué que l'alphabet aujourd'hui : 20 lettres revues, 3 étapes faites. */
    private val abcOnly = Profile(
        "p",
        words = Alphabet.CORE.take(20).associate { it.id to WordStat(4, 4, today) },
        done = Alphabet.ETAPES.take(3).associate { it.id to DoneMark(1, today) },
    )

    @Test fun `mots bien connus et etapes reussies sans l'alphabet`() {
        assertThat(Stats.knownWords(abcOnly)).isEqualTo(0)
        assertThat(Stats.lessonsDone(abcOnly)).isEqualTo(0)
        val w = c.allWords.first()
        val mixed = abcOnly.copy(words = abcOnly.words + (w.id to WordStat(3, 3, today)), done = abcOnly.done + ("u1-learn1" to DoneMark(1, today)))
        assertThat(Stats.knownWords(mixed)).isEqualTo(1)
        assertThat(Stats.lessonsDone(mixed)).isEqualTo(1)
        assertThat(Alphabet.knownAll(mixed.words)).isEqualTo(20)
    }

    @Test fun `quetes - etapes et mots du jour sans l'alphabet`() {
        val qs = Quests.catalog(abcOnly, c, thu, ZoneOffset.UTC, 20).associateBy { it.id }
        for (id in listOf("step1", "step2", "learn", "dialogue", "words8", "words15", "strong5", "seance")) {
            assertThat(qs.getValue(id).progress).isEqualTo(0)
        }
    }

    @Test fun `badges et niveau du fennec sans l'alphabet`() {
        val b = Badges.all(abcOnly, c, thu).associateBy { it.id }
        assertThat(b.getValue("step1").earned).isFalse()
        assertThat(b.getValue("word1").earned).isFalse()
        assertThat(b.getValue("word10").earned).isFalse()
        assertThat(Badges.level(Stats.knownWords(abcOnly)).level).isEqualTo(1)
    }
}
