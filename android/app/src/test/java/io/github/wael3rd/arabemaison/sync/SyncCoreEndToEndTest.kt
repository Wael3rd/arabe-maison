package io.github.wael3rd.arabemaison.sync

import io.github.wael3rd.arabemaison.domain.model.ProfileCodec
import io.github.wael3rd.arabemaison.domain.sync.CloudUser
import io.github.wael3rd.arabemaison.domain.sync.SyncOutcome
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SyncCore de bout en bout : plusieurs appareils (dépôts en mémoire, deviceIds différents) sur un faux
 * compte Firestore partagé. Chaque test vérifie qu'aucun progrès n'est perdu ni compté deux fois.
 */
class SyncCoreEndToEndTest {
    private val clock = TestClock()
    private val cloud = FakeCloud(clock)
    private val fam = CloudUser("uidFamille", "parent@example.com")
    private val other = CloudUser("uidAutre", "autre@example.com")

    private fun device(id: String) = NativeDevice(id, cloud, clock)

    @Test
    fun threeDevicesConverge_xpNeverCountedTwice() = runBlocking {
        val a = device("dA"); val b = device("dB"); val c = device("dC")
        val adam = a.add("Adam")
        a.earn(adam.id, 10)
        a.sync(fam)
        b.sync(fam); c.sync(fam)
        assertEquals(10, b.byId(adam.id)!!.xp)
        b.earn(adam.id, 5); c.earn(adam.id, 7); a.earn(adam.id, 1)
        // Des passes dans tous les ordres, plusieurs fois : le total ne bouge plus une fois atteint.
        repeat(3) { for (d in listOf(c, a, b, b, c, a)) d.sync(fam) }
        for (d in listOf(a, b, c)) {
            val p = d.byId(adam.id)!!
            assertEquals("XP sur ${d.deviceId}", 23, p.xp)
            assertEquals(23, p.days.values.sum())
            assertEquals(23, p.weeks.values.sum())
            assertTrue("rien à envoyer sur ${d.deviceId}", d.pending.isEmpty())
        }
        assertEquals(23, cloud.xp(fam.uid, adam.id))
        // Plus rien à écrire : les passes suivantes n'écrivent pas.
        val w = cloud.writes
        for (d in listOf(a, b, c)) d.sync(fam)
        assertEquals(w, cloud.writes)
    }

    @Test
    fun wordsAndHeartsAndStepsConverge() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val p = a.add("Yasmine")
        a.sync(fam); b.sync(fam)
        a.learnWord(p.id, "u1w1", ok = true)
        b.learnWord(p.id, "u1w1", ok = false) // plus récent : l'emporte
        b.learnWord(p.id, "u1w2", ok = true)
        a.repo.updateProfile(p.id) { it.copy(done = it.done + ("u1-learn1" to io.github.wael3rd.arabemaison.domain.model.DoneMark(1, clock.now()))) }
        repeat(2) { a.sync(fam); b.sync(fam) }
        val pa = a.byId(p.id)!!; val pb = b.byId(p.id)!!
        assertEquals(pa.words, pb.words)
        assertEquals(0, pa.words["u1w1"]!!.s)
        assertEquals(1, pa.words["u1w2"]!!.s)
        assertTrue(pb.done.containsKey("u1-learn1"))
    }

    @Test
    fun offlineThenBack_nothingLost() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val p = a.add("Zayd")
        a.sync(fam); b.sync(fam)
        a.gateway.online = false
        a.earn(p.id, 8)
        val failed = runCatching { a.sync(fam) }
        assertTrue("hors ligne : la passe échoue", failed.isFailure)
        assertEquals(8, a.byId(p.id)!!.xp)
        assertTrue("reste « à envoyer »", p.id in a.pending)
        b.earn(p.id, 4); b.sync(fam)
        a.gateway.online = true
        a.sync(fam); b.sync(fam)
        assertEquals(12, a.byId(p.id)!!.xp)
        assertEquals(12, b.byId(p.id)!!.xp)
        assertEquals(12, cloud.xp(fam.uid, p.id))
        assertTrue(a.pending.isEmpty())
    }

    @Test
    fun resetPropagates_thenNewProgressSurvives() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val p = a.add("Inès")
        a.earn(p.id, 30); a.sync(fam); b.sync(fam)
        assertEquals(30, b.byId(p.id)!!.xp)
        a.repo.resetProfile(p.id)
        assertTrue("copie avant remise à zéro", a.repo.backups().first().any { it.reason.contains("remise à zéro") })
        a.sync(fam); b.sync(fam)
        assertEquals(0, b.byId(p.id)!!.xp)
        assertEquals(1, b.byId(p.id)!!.rev)
        b.earn(p.id, 6); b.sync(fam); a.sync(fam)
        assertEquals(6, a.byId(p.id)!!.xp)
        assertEquals(6, cloud.xp(fam.uid, p.id))
    }

    @Test
    fun deletionPropagates() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val p = a.add("Sarah"); val q = a.add("Adam")
        a.sync(fam); b.sync(fam)
        assertNotNull(b.byId(p.id))
        a.repo.removeProfile(p.id)
        assertTrue(a.repo.syncSnapshot().goneDirty)
        a.sync(fam)
        assertFalse(a.repo.syncSnapshot().goneDirty)
        assertNull("document supprimé du compte", cloud.doc(fam.uid, p.id))
        @Suppress("UNCHECKED_CAST")
        assertTrue(p.id in (cloud.families[fam.uid]!!["gone"] as Map<String, Long>))
        b.sync(fam)
        assertNull(b.byId(p.id))
        assertNotNull(b.byId(q.id))
        // Un appareil qui avait encore le profil ne le fait pas revenir.
        b.sync(fam); a.sync(fam)
        assertNull(cloud.doc(fam.uid, p.id))
    }

    @Test
    fun restoreAfterDeletion_comesBackOnAllDevices_withoutDoubling() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val p = a.add("Éléa")
        a.earn(p.id, 20); a.sync(fam); b.sync(fam)
        b.earn(p.id, 5); b.sync(fam); a.sync(fam)
        a.repo.removeProfile(p.id)
        a.sync(fam); b.sync(fam)
        assertNull(b.byId(p.id))
        val backup = a.repo.backups().first().first { it.reason.contains("suppression") }
        a.repo.restoreBackup(backup.id)
        val restored = a.repo.state.value.profiles.single { it.name == "Éléa" }
        assertTrue("nouvel identifiant (l'ancien est supprimé)", restored.id != p.id)
        assertEquals(25, restored.xp)
        a.sync(fam); b.sync(fam)
        assertEquals(25, b.byId(restored.id)!!.xp)
        // Le même fichier restauré aussi sur B : pas de double comptage.
        val file = a.repo.exportAllJson()
        b.repo.importJson(file)
        repeat(2) { a.sync(fam); b.sync(fam) }
        val onB = b.repo.state.value.profiles.filter { it.name == "Éléa" }
        assertEquals(1, onB.size)
        assertEquals(25, onB.single().xp)
        assertEquals(25, cloud.xp(fam.uid, restored.id))
    }

    @Test
    fun restoreAfterReset_bringsProgressBackEverywhere() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val p = a.add("Adam")
        a.earn(p.id, 40); a.sync(fam); b.sync(fam)
        b.earn(p.id, 2); b.sync(fam); a.sync(fam)
        a.repo.resetProfile(p.id)
        a.sync(fam); b.sync(fam)
        assertEquals(0, b.byId(p.id)!!.xp)
        val backup = a.repo.backups().first().first { it.reason.contains("remise à zéro") }
        a.repo.restoreBackup(backup.id)
        assertEquals(42, a.byId(p.id)!!.xp)
        repeat(2) { a.sync(fam); b.sync(fam) }
        assertEquals(42, b.byId(p.id)!!.xp)
        assertEquals(42, cloud.xp(fam.uid, p.id))
    }

    @Test
    fun twoAccounts_neverMixed() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val p = a.add("Adam"); a.earn(p.id, 10); a.sync(fam)
        val q = b.add("Yasmine"); b.earn(q.id, 3); b.sync(other)
        val writes = cloud.writes
        // Le parent se connecte avec l'autre compte sur A : rien n'est mélangé, rien n'est écrit.
        val out = a.sync(other)
        assertTrue(out is SyncOutcome.AccountMismatch)
        assertEquals(fam.uid, (out as SyncOutcome.AccountMismatch).localAccount)
        assertEquals(writes, cloud.writes)
        assertEquals(listOf(q.id), cloud.profiles[other.uid]!!.keys.toList())
        assertEquals(listOf("Adam"), a.repo.state.value.profiles.map { it.name })
        // Mise de côté (copie), puis le compte « autre » arrive seul.
        a.repo.clearProfilesAfterBackup("autre compte")
        assertTrue(a.repo.backups().first().any { it.summary.contains("Adam") })
        a.sync(other)
        assertEquals(listOf("Yasmine"), a.repo.state.value.profiles.map { it.name })
        assertEquals(listOf(p.id), cloud.profiles[fam.uid]!!.keys.toList())
        assertEquals(10, cloud.xp(fam.uid, p.id))
    }

    @Test
    fun deletionsOfOneAccount_neverWrittenIntoAnother() = runBlocking {
        val a = device("dA")
        val p = a.add("Adam"); a.sync(fam)
        a.repo.removeProfile(p.id); a.sync(fam)
        assertTrue(a.repo.state.value.profiles.isEmpty())
        val b = device("dB"); b.add("Yasmine"); b.sync(other)
        assertTrue(a.sync(other) is SyncOutcome.Done)
        @Suppress("UNCHECKED_CAST")
        val goneOther = (cloud.families[other.uid]?.get("gone") as? Map<String, Long>).orEmpty()
        assertFalse(p.id in goneOther)
        assertEquals(listOf("Yasmine"), a.repo.state.value.profiles.map { it.name })
    }

    @Test
    fun unknownFieldsOfAccount_keptAfterNativeWrites() = runBlocking {
        val a = device("dA")
        val p = a.add("Adam"); a.sync(fam)
        // Une version future de la PWA ajoute des champs au profil et à la famille.
        val raw = cloud.raw(fam.uid, p.id)!!.with("badges", JsonObject(mapOf("or" to JsonPrimitive(3))))
        cloud.put(fam.uid, p.id, FakeDoc(raw.toString(), clock.now(), "dpwa-futur"))
        cloud.families.getOrPut(fam.uid) { mutableMapOf() }["reglagesFamille"] = "gardé"
        a.sync(fam)
        a.earn(p.id, 9)
        a.repo.setPinHash("abc")
        a.sync(fam)
        assertEquals(9, cloud.xp(fam.uid, p.id))
        assertEquals(JsonObject(mapOf("or" to JsonPrimitive(3))), cloud.raw(fam.uid, p.id)!!["badges"])
        assertEquals("gardé", cloud.families[fam.uid]!!["reglagesFamille"])
        assertEquals("abc", cloud.families[fam.uid]!!["pin"])
    }

    @Test
    fun newestParentCodeWins() = runBlocking {
        val a = device("dA"); val b = device("dB")
        a.add("Adam"); a.sync(fam); b.sync(fam)
        a.repo.setPinHash("hashA"); clock.advance()
        b.repo.setPinHash("hashB"); clock.advance() // plus récent
        a.sync(fam); b.sync(fam); a.sync(fam)
        assertEquals("hashB", a.repo.syncSnapshot().pinHash)
        assertEquals("hashB", cloud.families[fam.uid]!!["pin"])
        a.repo.setPinHash("hashA2"); clock.advance()
        a.sync(fam); b.sync(fam)
        assertEquals("hashA2", b.repo.syncSnapshot().pinHash)
    }

    @Test
    fun firstSync_twinByFirstName_mergesWithoutDoubling() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val p = a.add("Inès"); a.earn(p.id, 15); a.sync(fam)
        // Sur B, avant toute connexion, un profil « ines » a été créé et a joué.
        val local = b.add("ines"); b.earn(local.id, 4)
        b.sync(fam)
        val onB = b.repo.state.value.profiles
        assertEquals(1, onB.size)
        assertEquals(p.id, onB.single().id)
        assertEquals(19, onB.single().xp)
        a.sync(fam)
        assertEquals(19, a.byId(p.id)!!.xp)
        assertEquals(19, cloud.xp(fam.uid, p.id))
    }

    @Test
    fun firstSync_twinRenamed_butWriteFails_staysToSend() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val p = a.add("Inès"); a.earn(p.id, 15); a.sync(fam)
        val local = b.add("ines"); b.earn(local.id, 4)
        b.gateway.failWrites = true
        assertTrue(runCatching { b.sync(fam) }.isFailure)
        val onB = b.repo.state.value.profiles.single()
        assertEquals(p.id, onB.id)
        assertEquals(19, onB.xp)
        assertTrue("le profil jumelé reste « à envoyer »", p.id in b.pending)
        b.gateway.failWrites = false
        b.sync(fam)
        assertEquals(19, cloud.xp(fam.uid, p.id))
        assertFalse(p.id in b.pending)
    }

    @Test
    fun concurrentTransaction_otherDeviceWritesBetweenReadAndWrite_nothingLost() = runBlocking {
        val a = device("dA"); val b = device("dB")
        val p = a.add("Adam"); a.sync(fam); b.sync(fam)
        a.earn(p.id, 10); b.earn(p.id, 7)
        b.learnWord(p.id, "u2w1", true)
        // Pendant la transaction de A, B écrit : la transaction de A est rejouée et fusionne.
        cloud.interleave = { b.sync(fam) }
        a.sync(fam)
        assertTrue("la transaction a été rejouée", cloud.retries > 0)
        assertEquals(17, cloud.xp(fam.uid, p.id))
        b.sync(fam)
        assertEquals(17, a.byId(p.id)!!.xp)
        assertEquals(17, b.byId(p.id)!!.xp)
        assertNotNull(a.byId(p.id)!!.words["u2w1"])
    }

    @Test
    fun pwaDeviceWritingInParallel_convergesWithoutLossOrEndlessRewrites() = runBlocking {
        val n = device("dnat"); val w = PwaDevice("dpwa1234", cloud, clock)
        // La famille utilisait déjà la PWA : le compte a été créé par elle.
        val adam = w.add("Adam"); w.earn(adam.id, 50); w.sync(fam)
        assertEquals(w.toRemote(w.byId(adam.id)!!), cloud.doc(fam.uid, adam.id)!!.p)
        // L'appli native arrive sur le même compte, avec un profil créé hors ligne du même prénom.
        val local = n.add("adam"); n.earn(local.id, 5)
        n.sync(fam)
        assertEquals(55, n.byId(adam.id)!!.xp)
        // Les deux jouent et synchronisent, la PWA écrivant pendant la transaction native.
        n.earn(adam.id, 3); w.earn(adam.id, 4)
        val yas = w.add("Yasmine"); w.earn(yas.id, 2)
        cloud.interleave = { w.sync(fam) }
        n.sync(fam)
        repeat(3) { w.sync(fam); n.sync(fam) }
        assertEquals(62, n.byId(adam.id)!!.xp)
        assertEquals(62, w.byId(adam.id)!!.xp)
        assertEquals(62, cloud.xp(fam.uid, adam.id))
        assertEquals(2, n.byId(yas.id)!!.xp)
        // Plus d'aller-retour : ni la PWA ni l'appli native ne réécrivent.
        val writes = cloud.writes
        repeat(3) { w.sync(fam); n.sync(fam) }
        assertEquals("aucune réécriture sans fin", writes, cloud.writes)
        assertTrue(n.pending.isEmpty())
    }

    @Test
    fun pwaProfileWithMissingFields_noEndlessRewrites() = runBlocking {
        // Profil d'une PWA sans « created » ni « hmt » : la PWA compare le texte JSON et réécrit dès qu'il
        // diffère. Si l'appli native réécrivait à son tour ces champs à chaque passe, ce serait sans fin.
        val n = device("dnat"); val w = PwaDevice("dpwa1234", cloud, clock, omit = setOf("created", "hmt"))
        val p = w.add("Sarah"); w.earn(p.id, 5); w.sync(fam)
        n.sync(fam); n.earn(p.id, 2); n.sync(fam)
        repeat(2) { w.sync(fam); n.sync(fam) }
        val writes = cloud.writes
        repeat(4) { w.sync(fam); n.sync(fam) }
        assertEquals("aucune réécriture sans fin", writes, cloud.writes)
        assertEquals(7, cloud.xp(fam.uid, p.id))
        assertEquals(7, n.byId(p.id)!!.xp)
        assertEquals(7, w.byId(p.id)!!.xp)
        assertTrue(n.pending.isEmpty())
    }

    @Test
    fun oldPwaDocument_readTolerantly_andNotRewritten() = runBlocking {
        val n = device("dnat"); val w = PwaDevice("dpwa1234", cloud, clock)
        val p = w.add("Sarah"); w.earn(p.id, 5); w.sync(fam)
        val raw = cloud.raw(fam.uid, p.id)!!
        val old = JsonObject(raw + ("checks" to JsonObject(mapOf("u10" to JsonPrimitive(1)))))
        cloud.put(fam.uid, p.id, FakeDoc(old.toString(), clock.now(), "dvieux"))
        val before = cloud.writes
        repeat(3) { n.sync(fam) }
        assertEquals(before, cloud.writes)
        assertEquals(true, n.byId(p.id)!!.checks["u10"])
        assertEquals(5, n.byId(p.id)!!.xp)
    }

    @Test
    fun encodedRemoteDocumentIsAcceptedByRules() = runBlocking {
        val a = device("dA")
        val p = a.add("Adam"); a.earn(p.id, 1); a.sync(fam)
        val doc = cloud.doc(fam.uid, p.id)!!
        assertTrue(doc.p.length < 900_000)
        assertEquals("dA", doc.by)
        val r = ProfileCodec.decodeLocal(doc.p)!!
        assertFalse("pas de champ mine dans le compte", "mine" in cloud.raw(fam.uid, p.id)!!)
        assertEquals(1, r.dev["dA"]!!.xp)
    }
}
