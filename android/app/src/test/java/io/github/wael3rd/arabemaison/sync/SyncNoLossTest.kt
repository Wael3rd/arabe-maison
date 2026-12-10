package io.github.wael3rd.arabemaison.sync

import io.github.wael3rd.arabemaison.data.LOST_WRITE_MESSAGE
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.model.ProfileCodec
import io.github.wael3rd.arabemaison.domain.sync.CloudUser
import io.github.wael3rd.arabemaison.domain.sync.SyncMerge
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chemins de perte face au compte (suppressions, remises à zéro, documents illisibles, document famille). */
class SyncNoLossTest {
    private val clock = TestClock()
    private val cloud = FakeCloud(clock)
    private val fam = CloudUser("uidFamille", "parent@example.com")
    private fun device(id: String) = NativeDevice(id, cloud, clock)

    @Suppress("UNCHECKED_CAST")
    private fun accountGone() = (cloud.families[fam.uid]?.get("gone") as? Map<String, Long>).orEmpty()

    // ------------------------------------------------------------------ point 1 : remise à zéro, suppression

    /** Simple remise à zéro ailleurs : les progrès non envoyés de l'appareil hors ligne survivent (B avait 30). */
    @Test fun plainResetElsewhere_offlineGainsSurvive_withBackup() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val s = a.add("Sara"); a.earn(s.id, 100)
        a.sync(fam); b.sync(fam)
        b.gateway.online = false
        b.earn(s.id, 30)
        a.repo.resetProfile(s.id); a.sync(fam)
        b.gateway.online = true
        repeat(2) { b.sync(fam); a.sync(fam) }
        assertEquals(1, b.byId(s.id)!!.rev)
        assertEquals(30, b.byId(s.id)!!.xp)
        assertEquals(30, a.byId(s.id)!!.xp)
        assertEquals(30, cloud.xp(fam.uid, s.id))
        assertTrue(b.repo.backups().first().any { it.reason.contains("remise à zéro venue du compte") && it.summary.contains("Sara 130 XP") })
    }

    /** Sans progrès en attente, la remise à zéro du compte s'applique comme dans la PWA (et une copie est faite). */
    @Test fun resetElsewhere_nothingPending_appliedAsIs() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val s = a.add("Sara"); a.earn(s.id, 100)
        a.sync(fam); b.sync(fam)
        a.repo.resetProfile(s.id); a.sync(fam)
        b.sync(fam)
        assertEquals(0, b.byId(s.id)!!.xp)
        assertTrue(b.repo.backups().first().any { it.reason.contains("remise à zéro venue du compte") })
        val w = cloud.writes
        b.sync(fam); a.sync(fam)
        assertEquals(w, cloud.writes)
    }

    /** Restauration faite hors ligne d'un profil supprimé ailleurs : la suppression du compte ne l'efface plus. */
    @Test fun restoredOffline_thenAccountDeletion_keepsTheRestoredProfile() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val s = a.add("Sara"); a.earn(s.id, 40)
        a.sync(fam); b.sync(fam)
        val file = a.repo.exportAllJson()
        b.gateway.online = false
        a.repo.removeProfile(s.id); a.sync(fam)
        // B ne sait pas encore que Sara est supprimée ; le parent y restaure un fichier avec plus de progrès.
        a.repo.importJson(file) // (sur A, le profil supprimé revient sous un nouvel identifiant)
        val bigger = ProfileCodec.encodeLocalString(
            ProfileCodec.decodeImport(file).profiles.single().let { ProfileOps.addXp(it, 7, clock.today()) },
        )
        b.repo.importJson(bigger)
        assertTrue(s.id in b.pending)
        b.gateway.online = true
        repeat(2) { b.sync(fam); a.sync(fam) }
        val keptId = SyncMerge.keptId(s.id, mapOf(s.id to 0L))
        assertNull(b.byId(s.id))
        assertTrue(b.repo.state.value.profiles.single { it.name == "Sara" }.xp >= 47)
        // Les deux restaurations (A en ligne, B hors ligne) retombent sur le même profil : un seul « Sara ».
        assertEquals(listOf(keptId), b.repo.state.value.profiles.map { it.id })
        assertEquals(listOf(keptId), a.repo.state.value.profiles.map { it.id })
        assertEquals(b.byId(keptId)!!.xp, a.byId(keptId)!!.xp)
        assertTrue(s.id in accountGone())
    }

    /** Deux appareils gardent chacun leurs progrès sur un profil supprimé : un seul profil, rien compté deux fois. */
    @Test fun deletedElsewhere_twoOfflineDevices_convergeOnOneKeptProfile() = runBlocking {
        val a = device("dA"); val b = device("dB"); val c = device("dC")
        val s = a.add("Sara"); a.earn(s.id, 10)
        a.sync(fam); b.sync(fam); c.sync(fam)
        b.gateway.online = false; c.gateway.online = false
        b.earn(s.id, 3); c.earn(s.id, 4)
        a.repo.removeProfile(s.id); a.sync(fam)
        b.gateway.online = true; c.gateway.online = true
        repeat(2) { b.sync(fam); c.sync(fam); a.sync(fam) }
        val keptId = SyncMerge.keptId(s.id, mapOf(s.id to 0L))
        for (d in listOf(a, b, c)) {
            assertEquals("profils sur ${d.deviceId}", listOf(keptId), d.repo.state.value.profiles.map { it.id })
            assertEquals("XP sur ${d.deviceId}", 17, d.byId(keptId)!!.xp)
        }
        assertEquals(17, cloud.xp(fam.uid, keptId))
    }

    /** Remise à zéro arrivée pendant la passe (entre la lecture et la transaction) : rien n'est écrasé ni perdu. */
    @Test fun resetDuringPass_transactionWritesNothing_nextPassKeepsGains() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val s = a.add("Sara"); a.earn(s.id, 100)
        a.sync(fam); b.sync(fam)
        b.earn(s.id, 30)
        a.repo.resetProfile(s.id)
        cloud.interleave = { a.sync(fam) }
        b.sync(fam)
        assertEquals("la remise à zéro de A est dans le compte", 1, cloud.profile(fam.uid, s.id)!!.rev)
        assertTrue(s.id in b.pending)
        b.sync(fam); a.sync(fam)
        assertEquals(30, b.byId(s.id)!!.xp)
        assertEquals(30, a.byId(s.id)!!.xp)
    }

    // ------------------------------------------------------------------ point 2 : écriture sur un id inconnu

    @Test fun updateOfUnknownProfile_isNeverSilent() = runBlocking {
        val a = device("dA")
        a.add("Sara")
        a.repo.updateProfile("inconnu") { ProfileOps.addXp(it, 5, clock.today()) }
        assertEquals(listOf("inconnu"), a.repo.lostWrites)
        assertEquals(LOST_WRITE_MESSAGE, a.repo.state.value.storageError)
    }

    // ------------------------------------------------------------------ point 5 : document illisible

    @Test fun unreadableDocument_setAside_neverOverwrittenNorDeleted() = runBlocking {
        val a = device("dA")
        val s = a.add("Sara"); val t = a.add("Tarek")
        a.sync(fam)
        val broken = "{\"name\":\"Sara\",\"xp\":12" // JSON tronqué
        val noId = "{\"name\":\"Tarek\",\"xp\":3}"  // JSON sans id
        cloud.put(fam.uid, s.id, FakeDoc(broken, clock.now(), "dAutre"))
        cloud.put(fam.uid, t.id, FakeDoc(noId, clock.now(), "dAutre"))
        a.earn(s.id, 5); a.earn(t.id, 2)
        repeat(2) { a.sync(fam) }
        assertEquals(broken, cloud.doc(fam.uid, s.id)!!.p)
        assertEquals(noId, cloud.doc(fam.uid, t.id)!!.p)
        assertEquals(setOf(broken, noId), a.repo.quarantined.map { it.second }.toSet())
        assertEquals("une seule copie par texte", 2, a.repo.quarantined.size)
        assertTrue("les progrès restent « à envoyer »", s.id in a.pending && t.id in a.pending)
        assertEquals(5, a.byId(s.id)!!.xp)
        // Même supprimé, un document illisible n'est pas effacé du compte.
        a.repo.removeProfile(s.id); a.sync(fam)
        assertEquals(broken, cloud.doc(fam.uid, s.id)!!.p)
    }

    @Test fun documentBecomingUnreadableDuringTransaction_isNotOverwritten() = runBlocking {
        val a = device("dA")
        val s = a.add("Sara"); a.sync(fam)
        a.earn(s.id, 5)
        cloud.interleave = { cloud.put(fam.uid, s.id, FakeDoc("illisible", clock.now(), "dAutre")) }
        a.sync(fam)
        assertEquals("illisible", cloud.doc(fam.uid, s.id)!!.p)
        assertTrue(a.repo.quarantined.any { it.second == "illisible" })
        assertTrue(s.id in a.pending)
    }

    // ------------------------------------------------------------------ point 6 : document famille

    @Test fun familyPatch_neverCarriesWhatWouldShrinkTheAccount() {
        val p = familyPatch(emptyMap(), null, 0, "parent@example.com", 1)
        assertFalse("gone vide remplacerait celui du compte", "gone" in p)
        assertFalse("pas de code : celui du compte reste", "pin" in p || "pinAt" in p)
        val q = familyPatch(mapOf("x" to 1L), "h", 2, "parent@example.com", 1)
        assertEquals(mapOf("x" to 1L), q["gone"]); assertEquals("h", q["pin"]); assertEquals(2L, q["pinAt"])
    }

    /** Une suppression écrite par un autre appareil pendant la passe n'est pas effacée par un gone vide. */
    @Test fun deletionWrittenDuringPass_survivesFamilyWrite() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val adam = a.add("Adam"); val yas = a.add("Yasmine")
        a.sync(fam); b.sync(fam)
        a.repo.setPinHash("h"); a.earn(adam.id, 3)
        cloud.interleave = { b.repo.removeProfile(yas.id); b.sync(fam) }
        a.sync(fam)
        assertEquals("h", cloud.families[fam.uid]!!["pin"])
        assertTrue("la suppression de B est toujours dans le compte", yas.id in accountGone())
        a.sync(fam)
        assertNull(a.byId(yas.id))
    }

    /** Sur le faux Firestore, la PWA (gone tel quel) efface bien le gone du compte : c'est ce que le natif évite. */
    @Test fun fakeFirestore_emptyMapReplacesOnMerge_likeFirestore() {
        val doc = mutableMapOf<String, Any?>("gone" to mapOf("x" to 1L), "pin" to "h")
        firestoreMergeSet(doc, mapOf("gone" to mapOf("y" to 2L)))
        assertEquals(mapOf("x" to 1L, "y" to 2L), doc["gone"])
        firestoreMergeSet(doc, mapOf("gone" to emptyMap<String, Long>(), "pin" to null))
        assertEquals(emptyMap<String, Long>(), doc["gone"])
        assertNull(doc["pin"])
        assertNotNull(doc)
    }
}
