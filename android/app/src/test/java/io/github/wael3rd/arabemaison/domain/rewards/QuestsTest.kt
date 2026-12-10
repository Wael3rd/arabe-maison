package io.github.wael3rd.arabemaison.domain.rewards

import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.TestSupport
import io.github.wael3rd.arabemaison.domain.Dates
import io.github.wael3rd.arabemaison.domain.model.DoneMark
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.WordStat
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class QuestsTest {
    private val c = TestSupport.content
    private val zone = ZoneOffset.UTC
    private val thu = LocalDate.of(2026, 12, 10) // jeudi
    private val fri = LocalDate.of(2026, 12, 11)
    private fun ms(d: LocalDate, h: Int = 10) = d.atTime(h, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun quest(p: Profile, id: String, d: LocalDate = thu, goal: Int = 20) =
        Quests.catalog(p, c, d, zone, goal).first { it.id == id }

    @Test fun `trois quetes par jour, toujours les memes pour une date`() {
        val p = Profile(id = "p")
        val a = Quests.forDay(p, c, fri, zone, 20)
        assertThat(a).hasSize(3)
        assertThat(Quests.forDay(p, c, fri, zone, 20)).isEqualTo(a)
        assertThat(a.map { it.id }.toSet()).hasSize(3)
    }

    @Test fun `jour de seance la quete de seance est incluse, sinon jamais`() {
        val p = Profile(id = "p")
        for (i in 0L until 28) {
            val d = thu.plusDays(i)
            val ids = Quests.forDay(p, c, d, zone, 20).map { it.id }
            if (Quests.sessionDay(d) != null) assertThat(ids).contains("seance") else assertThat(ids).doesNotContain("seance")
        }
    }

    @Test fun `les quetes changent d'un jour a l'autre`() {
        val p = Profile(id = "p")
        val sets = (0L until 14).map { Quests.forDay(p, c, thu.plusDays(it), zone, 20).map { q -> q.id } }.toSet()
        assertThat(sets.size).isGreaterThan(5)
    }

    @Test fun `objectif du jour suit l'XP du jour`() {
        val k = Dates.key(thu)
        assertThat(quest(Profile(id = "p", days = mapOf(k to 12)), "goal").progress).isEqualTo(12)
        assertThat(quest(Profile(id = "p", days = mapOf(k to 12)), "goal").done).isFalse()
        assertThat(quest(Profile(id = "p", days = mapOf(k to 20)), "goal").done).isTrue()
        assertThat(quest(Profile(id = "p", days = mapOf(k to 19)), "goal").done).isFalse()
        // l'XP d'hier ne compte pas
        assertThat(quest(Profile(id = "p", days = mapOf(Dates.key(thu.minusDays(1)) to 90)), "goal").progress).isEqualTo(0)
    }

    @Test fun `etapes reussies aujourd'hui seulement`() {
        val p = Profile(id = "p", done = mapOf(
            "u1-learn1" to DoneMark(1, ms(thu)), "u1-learn2" to DoneMark(1, ms(thu, 20)), "u1-dialogue" to DoneMark(1, ms(thu.minusDays(1))),
        ))
        assertThat(quest(p, "step1").done).isTrue()
        assertThat(quest(p, "step2").done).isTrue()
        assertThat(quest(p, "learn").done).isTrue()
        assertThat(quest(p, "dialogue").done).isFalse()
    }

    @Test fun `quete de seance compte une etape du jour de seance`() {
        val mardi = Profile(id = "p", done = mapOf("u1-learn1" to DoneMark(1, ms(thu))))
        assertThat(quest(mardi, "seance").done).isFalse() // jeudi = dialogue, pas mots nouveaux
        val jeudi = Profile(id = "p", done = mapOf("u1-dialogue" to DoneMark(1, ms(thu))))
        assertThat(quest(jeudi, "seance").done).isTrue()
    }

    @Test fun `mots reviser et mots bien connus`() {
        val words = (1..8).associate { "u1w$it" to WordStat(s = if (it <= 5) 3 else 1, n = 2, t = ms(thu)) } +
            ("u1w9" to WordStat(5, 3, ms(thu.minusDays(2))))
        val p = Profile(id = "p", words = words)
        assertThat(quest(p, "words8").progress).isEqualTo(8)
        assertThat(quest(p, "words8").done).isTrue()
        assertThat(quest(p, "words15").done).isFalse()
        assertThat(quest(p, "strong5").done).isTrue()
        assertThat(quest(Profile(id = "p", words = words.filterKeys { it != "u1w1" && it != "u1w2" && it != "u1w3" }), "words8").progress).isEqualTo(5)
    }

    @Test fun `changement de jour remet les quetes a zero`() {
        val k = Dates.key(thu)
        val p = Profile(id = "p", days = mapOf(k to 30), done = mapOf("u1-learn1" to DoneMark(1, ms(thu))), words = mapOf("u1w1" to WordStat(3, 1, ms(thu))))
        assertThat(quest(p, "goal", thu).done).isTrue()
        for (id in listOf("goal", "step1", "words8", "played", "xp50")) assertThat(quest(p, id, fri).progress).isEqualTo(0)
    }

    @Test fun `la progression affichee ne depasse pas la cible`() {
        val q = quest(Profile(id = "p", days = mapOf(Dates.key(thu) to 90)), "goal")
        assertThat(q.shown).isEqualTo(20)
        assertThat(q.progress).isEqualTo(90)
    }

    @Test fun `le fuseau decide du jour d'une etape`() {
        val late = thu.minusDays(1).atTime(23, 30).toInstant(ZoneOffset.UTC).toEpochMilli() // hier 23h30 UTC = jeudi 00h30 à Paris
        val p = Profile(id = "p", done = mapOf("u1-learn1" to DoneMark(1, late)))
        assertThat(Quests.catalog(p, c, thu, java.time.ZoneId.of("Europe/Paris"), 20).first { it.id == "step1" }.done).isTrue()
        assertThat(Quests.catalog(p, c, thu, zone, 20).first { it.id == "step1" }.done).isFalse()
    }
}
