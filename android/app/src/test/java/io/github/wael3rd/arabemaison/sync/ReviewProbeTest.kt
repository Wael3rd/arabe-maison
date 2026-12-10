package io.github.wael3rd.arabemaison.sync

import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.ProfileCodec
import io.github.wael3rd.arabemaison.domain.model.WordStat
import io.github.wael3rd.arabemaison.domain.sync.CloudUser
import io.github.wael3rd.arabemaison.domain.sync.SyncMerge
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sonde du relecteur, devenue test : chaque scénario constatait une perte (sortie imprimée de la sonde avant
 * correction entre parenthèses). Les scénarios d'import (P1, P1b, P2) et d'identifiant d'appareil cloné (P8)
 * sont traités ailleurs.
 */
class ReviewProbeTest {
    private val clock = TestClock()
    private val cloud = FakeCloud(clock)
    private val fam = CloudUser("uidFamille", "parent@example.com")
    private fun device(id: String) = NativeDevice(id, cloud, clock)

    /** Point 4 du relecteur (avant : le compte gardait defis = 1, valeur périmée de l'appareil). */
    @Test fun p3_unknownField_accountValueWins() = runBlocking {
        val a = device("dA")
        val base = Profile(id = "pS", name = "Sara", words = mapOf("u1w1" to WordStat(1, 1, 1)), extra = buildJsonObject { put("defis", 1) })
        cloud.put(fam.uid, "pS", FakeDoc(ProfileCodec.encodeRemoteString(base, "dP"), clock.now(), "dP"))
        a.sync(fam)
        cloud.put(fam.uid, "pS", FakeDoc(ProfileCodec.encodeRemoteString(base.copy(extra = buildJsonObject { put("defis", 2) }), "dP"), clock.now(), "dP"))
        a.earn("pS", 5)
        a.sync(fam)
        assertEquals(JsonPrimitive(2), cloud.raw(fam.uid, "pS")!!["defis"])
        assertEquals(JsonPrimitive(2), a.byId("pS")!!.extra["defis"])
        assertEquals(5, cloud.xp(fam.uid, "pS"))
    }

    /** Point 8 du relecteur (avant : pin compte = null, pin natif = null). */
    @Test fun p4_parentCodeWithoutDate_adoptedAndNeverErased() = runBlocking {
        cloud.families[fam.uid] = mutableMapOf("gone" to emptyMap<String, Long>(), "pin" to "hash", "pinAt" to 0L)
        val a = device("dA"); a.add("Sara")
        a.sync(fam)
        assertEquals("hash", a.repo.state.value.pinHash)
        assertEquals("hash", cloud.families[fam.uid]!!["pin"])
        // Code oublié : l'appareil efface son code le temps d'en choisir un autre ; une passe à ce moment-là
        // n'efface pas celui du compte.
        a.repo.setPinHash(null)
        a.sync(fam)
        assertEquals("hash", cloud.families[fam.uid]!!["pin"])
    }

    /** Point 1 (avant : B = 100, A = 100 au lieu de 130, mot u9w9 perdu). */
    @Test fun p5_resetThenRestoreElsewhere_offlineGainsKept() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val s = a.add("Sara"); a.earn(s.id, 100)
        a.sync(fam); b.sync(fam)
        b.gateway.online = false
        b.earn(s.id, 30); b.learnWord(s.id, "u9w9", true)
        val before = a.repo.exportAllJson()
        a.repo.resetProfile(s.id)
        a.repo.importJson(before)
        a.sync(fam)
        val copies = b.repo.backups().first().size
        b.gateway.online = true
        repeat(2) { b.sync(fam); a.sync(fam) }
        assertEquals(130, b.byId(s.id)!!.xp)
        assertEquals(130, a.byId(s.id)!!.xp)
        assertEquals(130, cloud.xp(fam.uid, s.id))
        assertNotNull(b.byId(s.id)!!.words["u9w9"])
        assertNotNull(a.byId(s.id)!!.words["u9w9"])
        val newCopies = b.repo.backups().first()
        assertEquals(copies + 1, newCopies.size)
        assertTrue(newCopies.any { it.reason.contains("remise à zéro venue du compte") && it.summary.contains("Sara 130 XP") })
        assertTrue(b.pending.isEmpty())
    }

    /** Point 1, suppression (avant : profil sur B = null, aucune copie). */
    @Test fun p6_deletedElsewhere_unsentProgressKeptUnderNewId() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val s = a.add("Sara"); a.earn(s.id, 100)
        a.sync(fam); b.sync(fam)
        b.gateway.online = false
        b.earn(s.id, 30)
        val nb = b.repo.backups().first().size
        a.repo.removeProfile(s.id); a.sync(fam)
        b.gateway.online = true; b.sync(fam)
        assertNull(b.byId(s.id))
        val kept = b.byId(SyncMerge.keptId(s.id, mapOf(s.id to 0L)))!!
        assertEquals("Sara", kept.name)
        assertEquals(130, kept.xp)
        assertEquals(nb + 1, b.repo.backups().first().size)
        assertTrue(b.repo.backups().first().any { it.reason.contains("suppression venue du compte") })
        // Le profil gardé part dans le compte, la suppression reste : il arrive sur A sous son nouvel identifiant.
        assertEquals(130, cloud.xp(fam.uid, kept.id))
        @Suppress("UNCHECKED_CAST")
        assertTrue(s.id in (cloud.families[fam.uid]!!["gone"] as Map<String, Long>))
        a.sync(fam)
        assertEquals(130, a.byId(kept.id)!!.xp)
        assertNull(a.byId(s.id))
        // Une leçon commencée sous l'ancien identifiant continue d'écrire au bon endroit.
        b.earn(s.id, 5)
        assertEquals(135, b.byId(kept.id)!!.xp)
    }

    /** Point 3 du relecteur (avant : xp = 0, la réponse donnée après le jumelage était perdue). */
    @Test fun p7_twinRenamedDuringLesson_writesFollowTheProfile() = runBlocking {
        val a = device("dA"); val n = device("dN")
        val twin = a.add("Sara"); a.sync(fam)
        val l = n.add("Sara")
        n.sync(fam)
        n.repo.updateProfile(l.id) { ProfileOps.addXp(it, 50, clock.today()) }
        val sara = n.byName("Sara")!!
        assertEquals(twin.id, sara.id)
        assertEquals(50, sara.xp)
        assertEquals(twin.id, n.repo.resolveProfileId(l.id))
        assertTrue(n.repo.lostWrites.isEmpty())
        assertNull(n.repo.state.value.storageError)
        n.sync(fam); a.sync(fam)
        assertEquals(50, a.byId(twin.id)!!.xp)
    }
}
