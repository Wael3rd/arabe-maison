package io.github.wael3rd.arabemaison.sync

import io.github.wael3rd.arabemaison.domain.sync.CloudUser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Histoires aléatoires (graines fixes) : 3 appareils natifs et 1 PWA simulée jouent, coupent le réseau,
 * synchronisent dans le désordre et pendant les transactions des autres. À tout moment aucun compteur du
 * compte ne baisse ; à la fin, tout le monde a exactement les XP gagnés (ni perdus, ni comptés deux fois).
 */
class SyncRandomizedTest {
    private val fam = CloudUser("uidFamille", "parent@example.com")

    @Test
    fun randomHistories_neverLoseNorDoubleCount() = runBlocking {
        var steps = 0
        for (seed in 1..150) {
            val rnd = Random(seed)
            val clock = TestClock()
            val cloud = FakeCloud(clock)
            val natives = (1..3).map { NativeDevice("dnat$it", cloud, clock) }
            val pwa = PwaDevice("dpwa${seed % 7}", cloud, clock)
            val ids = listOf("Adam", "Yasmine").map { natives[0].add(it).id }
            natives[0].sync(fam)
            for (d in natives.drop(1)) d.sync(fam)
            pwa.sync(fam)
            val earned = ids.associateWith { 0 }.toMutableMap()
            val seen = mutableMapOf<String, Int>() // profil/appareil -> plus grand compteur vu dans le compte

            suspend fun syncOf(i: Int) = runCatching { if (i < 3) natives[i].sync(fam) else pwa.sync(fam) }
            fun checkMonotonic(step: Int) {
                for (id in ids) {
                    val p = cloud.profile(fam.uid, id) ?: continue
                    for ((d, c) in p.dev) {
                        val k = "$id/$d"
                        assertTrue("graine $seed étape $step : compteur $k a baissé (${c.xp} < ${seen[k]})", c.xp >= (seen[k] ?: 0))
                        seen[k] = c.xp
                    }
                }
            }

            repeat(45) { step ->
                val who = rnd.nextInt(4)
                val id = ids[rnd.nextInt(ids.size)]
                when (rnd.nextInt(8)) {
                    0, 1, 2 -> {
                        val x = rnd.nextInt(1, 20)
                        if (who < 3) natives[who].earn(id, x) else pwa.earn(id, x)
                        earned[id] = earned.getValue(id) + x
                    }
                    3 -> if (who < 3) natives[who].learnWord(id, "u1w${rnd.nextInt(4)}", rnd.nextBoolean())
                    4, 5 -> syncOf(who)
                    6 -> if (who < 3) natives[who].gateway.online = !natives[who].gateway.online
                    7 -> {
                        val other = (who + 1 + rnd.nextInt(3)) % 4
                        cloud.interleave = { syncOf(other) }
                        syncOf(who)
                        cloud.interleave = null
                    }
                }
                if (rnd.nextInt(10) == 0) clock.advance(rnd.nextLong(1, 8) * 3_600_000) // changer de jour parfois
                checkMonotonic(step)
                steps++
            }
            // Retour du réseau partout, quelques tours de synchro.
            natives.forEach { it.gateway.online = true }
            repeat(3) { for (i in 0..3) syncOf(i).getOrThrow() }
            checkMonotonic(-1)

            for (id in ids) {
                val want = earned.getValue(id)
                assertEquals("graine $seed : compte, $id", want, cloud.xp(fam.uid, id))
                for (d in natives) {
                    val p = d.byId(id)!!
                    assertEquals("graine $seed : ${d.deviceId}, $id", want, p.xp)
                    assertEquals("graine $seed : jours ${d.deviceId}", want, p.days.values.sum())
                    assertEquals("graine $seed : mots ${d.deviceId}", natives[0].byId(id)!!.words, p.words)
                }
                assertEquals("graine $seed : PWA, $id", want, pwa.byId(id)!!.xp)
            }
            for (d in natives) assertTrue("graine $seed : plus rien à envoyer sur ${d.deviceId}", d.pending.none { p -> d.byId(p) != null })
            // Convergence : plus aucune écriture.
            val w = cloud.writes
            repeat(2) { for (i in 0..3) syncOf(i).getOrThrow() }
            assertEquals("graine $seed : réécritures après convergence", w, cloud.writes)
        }
        println("Histoires aléatoires : 150 graines, $steps étapes")
    }
}
