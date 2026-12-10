package io.github.wael3rd.arabemaison.domain.rewards

import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.TestSupport
import io.github.wael3rd.arabemaison.domain.Dates
import io.github.wael3rd.arabemaison.domain.engine.NodeType
import io.github.wael3rd.arabemaison.domain.engine.PathEngine
import io.github.wael3rd.arabemaison.domain.model.DoneMark
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.WordStat
import org.junit.Test
import java.time.LocalDate

class BadgesTest {
    private val c = TestSupport.content
    private val today = LocalDate.of(2026, 12, 10)
    private fun earned(p: Profile, id: String) = Badges.all(p, c, today).first { it.id == id }.earned
    private fun known(n: Int) = Profile(id = "p", words = c.allWords.take(n).associate { it.id to WordStat(3, 3, 1) })
    private fun played(n: Int, gapAt: Int? = null): Profile {
        val days = (0 until n).filter { it != gapAt }.associate { Dates.key(today.minusDays(it.toLong() + 5)) to 10 } // loin d'aujourd'hui
        return Profile(id = "p", created = "2020-01-01", days = days)
    }
    private fun unitsDone(n: Int): Profile {
        val ids = c.units.take(n).flatMap { u -> PathEngine.unitNodes(u).filter { it.type != NodeType.DEFI }.map { it.id } }
        return Profile(id = "p", done = ids.associateWith { DoneMark(1, 1) })
    }

    @Test fun `quinze badges aux identifiants uniques`() {
        val l = Badges.all(Profile(id = "p"), c, today)
        assertThat(l).hasSize(15)
        assertThat(l.map { it.id }.toSet()).hasSize(15)
        assertThat(l.none { it.earned }).isTrue()
    }

    @Test fun `premier pas`() {
        assertThat(earned(Profile(id = "p"), "step1")).isFalse()
        assertThat(earned(Profile(id = "p", done = mapOf("u1-learn1" to DoneMark(1, 1))), "step1")).isTrue()
    }

    @Test fun `mots bien connus au seuil et juste en dessous`() {
        for ((n, id) in listOf(1 to "word1", 10 to "word10", 50 to "word50", 100 to "word100")) {
            assertThat(earned(known(n - 1), id)).isFalse()
            assertThat(earned(known(n), id)).isTrue()
        }
    }

    @Test fun `un mot de force 2 ne compte pas`() {
        assertThat(earned(Profile(id = "p", words = mapOf("u1w1" to WordStat(2, 5, 1))), "word1")).isFalse()
    }

    @Test fun `unites finies au seuil et juste en dessous`() {
        for ((n, id) in listOf(1 to "unit1", 3 to "unit3", 6 to "unit6", 12 to "unit12")) {
            assertThat(earned(unitsDone(n - 1), id)).isFalse()
            assertThat(earned(unitsDone(n), id)).isTrue()
        }
    }

    @Test fun `une unite a une etape manquante n'est pas finie`() {
        val p = unitsDone(1)
        val missing = p.done.keys.first()
        assertThat(earned(p.copy(done = p.done - missing), "unit1")).isFalse()
    }

    @Test fun `series au seuil et juste en dessous`() {
        for ((n, id) in listOf(3 to "streak3", 7 to "streak7", 30 to "streak30")) {
            assertThat(earned(played(n - 1), id)).isFalse()
            assertThat(earned(played(n), id)).isTrue()
        }
        assertThat(earned(played(7, gapAt = 3), "streak7")).isFalse() // un trou casse le record
    }

    @Test fun `defi valide`() {
        assertThat(earned(Profile(id = "p", done = mapOf("u1-review" to DoneMark(1, 1))), "defi")).isFalse()
        assertThat(earned(Profile(id = "p", done = mapOf("u1-defi" to DoneMark(1, 1))), "defi")).isTrue()
    }

    @Test fun `unite maitrisee quand tous ses mots sont bien connus`() {
        val u = c.units.first { it.vocab.isNotEmpty() }
        val all = u.vocab.associate { it.id to WordStat(3, 3, 1) }
        assertThat(earned(Profile(id = "p", words = all), "master")).isTrue()
        assertThat(earned(Profile(id = "p", words = all - u.vocab.last().id), "master")).isFalse()
    }

    @Test fun `1000 XP`() {
        assertThat(earned(Profile(id = "p", xp = 999), "xp1000")).isFalse()
        assertThat(earned(Profile(id = "p", xp = 1000), "xp1000")).isTrue()
    }

    @Test fun `niveaux du fennec aux paliers`() {
        val steps = Badges.LEVEL_STEPS
        assertThat(steps).hasSize(10)
        assertThat(Badges.level(0).level).isEqualTo(1)
        steps.forEachIndexed { i, s ->
            assertThat(Badges.level(s).level).isEqualTo(i + 1)
            if (s > 0) assertThat(Badges.level(s - 1).level).isEqualTo(i)
        }
        assertThat(Badges.level(10_000).level).isEqualTo(10)
        assertThat(steps.last()).isAtMost(c.allWords.size) // le niveau 10 reste atteignable
    }

    @Test fun `barre vers le niveau suivant et echelle`() {
        val l = Badges.level(10) // entre 5 et 15
        assertThat(l.level).isEqualTo(2)
        assertThat(l.fraction).isWithin(0.001f).of(0.5f)
        assertThat(l.remaining).isEqualTo(5)
        assertThat(Badges.level(500).fraction).isEqualTo(1f)
        assertThat(Badges.level(0).scale).isLessThan(Badges.level(500).scale)
        assertThat(Badges.level(500).scale).isWithin(0.001f).of(1.15f)
    }
}
