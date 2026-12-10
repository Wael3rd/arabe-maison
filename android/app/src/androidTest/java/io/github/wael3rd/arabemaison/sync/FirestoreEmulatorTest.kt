package io.github.wael3rd.arabemaison.sync

import android.content.Context
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import io.github.wael3rd.arabemaison.BuildConfig
import io.github.wael3rd.arabemaison.data.InMemoryProgressRepository
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.model.ProfileCodec
import io.github.wael3rd.arabemaison.domain.sync.CloudUser
import io.github.wael3rd.arabemaison.domain.sync.SyncCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZoneId

/**
 * Le vrai FirestoreCloudGateway sur l'émulateur Firebase (projet demo-arabe-maison, règles firestore.rules
 * du dépôt), depuis l'émulateur Android (hôte 10.0.2.2). Deux « appareils » = deux FirebaseApp distinctes
 * dans le même processus, chacune avec sa connexion et son Firestore.
 *
 * Lancer : android/tools/sync/run-emulator-tests.sh (démarre l'émulateur Firebase puis
 * ./gradlew connectedDebugAndroidTest -Parabe.emulatorHost=10.0.2.2 ...). Sans hôte d'émulateur, ignoré.
 */
@RunWith(AndroidJUnit4::class)
class FirestoreEmulatorTest {

    companion object {
        private val host = BuildConfig.FIREBASE_EMULATOR_HOST
        private lateinit var ctx: Context
        private val run = java.lang.Long.toString(System.currentTimeMillis(), 36)

        @BeforeClass @JvmStatic
        fun setUp() {
            assumeTrue("émulateur Firebase non demandé (-Parabe.emulatorHost)", host.isNotEmpty())
            allowCleartextToEmulator()
            ctx = InstrumentationRegistry.getInstrumentation().targetContext
        }

        /**
         * L'émulateur Auth parle en HTTP simple ; Android l'interdit par défaut et le manifeste de l'appli ne
         * doit pas l'autoriser en production. Le test l'autorise pour son propre processus seulement
         * (API cachée, permise par `settings put global hidden_api_policy 1` dans le script de lancement).
         */
        private fun allowCleartextToEmulator() {
            runCatching {
                val c = Class.forName("android.security.NetworkSecurityPolicy")
                val policy = c.getMethod("getInstance").invoke(null)
                c.getMethod("setCleartextTrafficPermitted", Boolean::class.javaPrimitiveType).invoke(policy, true)
            }.onFailure { Log.w("FirestoreEmulatorTest", "HTTP simple non autorisé : ${it.message}") }
        }
    }

    private class Clock : AppClock {
        override fun now() = System.currentTimeMillis()
        override fun zone(): ZoneId = ZoneId.of("Europe/Paris")
    }

    /** Un appareil : sa FirebaseApp, sa connexion, son dépôt, son SyncCore sur le vrai Firestore (émulateur). */
    private inner class Device(val name: String, sub: String) {
        val app: FirebaseApp = FirebaseSetup.app(ctx, "$name-$run-$sub", host)
        val db: FirebaseFirestore = FirebaseFirestore.getInstance(app)
        val auth = FirebaseAuthPort(FirebaseAuth.getInstance(app))
        val user: CloudUser = runBlocking { auth.signInWithGoogleIdToken(EmulatorTokenSource.fakeGoogleIdToken("$sub-$run", "$sub-$run@example.com")) }
        val gateway = FirestoreCloudGateway(db)
        val clock = Clock()
        val repo = InMemoryProgressRepository(clock, "d$name")
        val core = SyncCore(repo, gateway)
        suspend fun sync() = core.syncOnce(user)
        fun byName(n: String) = repo.state.value.profiles.first { it.name == n }
        suspend fun earn(id: String, xp: Int) = repo.updateProfile(id) { ProfileOps.addXp(it, xp, clock.today()) }
    }

    @Test
    fun projectIsTheDemoOne_neverTheRealOne() {
        val d = Device("A", "projet")
        assertEquals("demo-arabe-maison", d.app.options.projectId)
        assertTrue(d.app.options.projectId!!.startsWith("demo-"))
    }

    @Test
    fun twoDevices_writesAcceptedByRules_crossRead_noDoubleCount() = runBlocking {
        val a = Device("A", "famille1"); val b = Device("B", "famille1")
        assertEquals("même compte Google -> même famille", a.user.uid, b.user.uid)
        val adam = a.repo.addProfile("Adam", "🐱", "#2a9d8f")
        a.earn(adam.id, 10)
        a.sync()
        b.sync()
        assertEquals(10, b.byName("Adam").xp)
        b.earn(adam.id, 5)
        b.sync(); a.sync(); b.sync()
        assertEquals(15, a.byName("Adam").xp)
        assertEquals(15, b.byName("Adam").xp)
        assertTrue(a.repo.state.value.dirtyIds.isEmpty() && b.repo.state.value.dirtyIds.isEmpty())

        // Le document a la forme exacte de la PWA : { p: texte JSON, at: nombre, by: appareil }.
        val snap = a.db.collection("familles").document(a.user.uid).collection("profils").document(adam.id).get(Source.SERVER).await()
        val p = snap.get("p")
        assertTrue("p est un texte", p is String)
        assertTrue(snap.get("at") is Number)
        assertTrue(snap.getString("by") in setOf("dA", "dB"))
        val remote = ProfileCodec.json.parseToJsonElement(p as String).jsonObject
        assertTrue("pas de mine dans le compte", "mine" !in remote)
        val dev = remote["dev"]!!.jsonObject
        assertEquals(setOf("dA", "dB"), dev.keys)
        assertEquals(15, ProfileCodec.decodeLocal(remote)!!.dev.values.sumOf { it.xp })
    }

    @Test
    fun rulesRefuseAnotherFamily_andANonTextProfile() = runBlocking {
        val a = Device("A", "famille2")
        val intruder = Device("X", "intrus2")
        a.repo.addProfile("Sarah", "🦁", "#e76f51")
        a.sync()
        try {
            intruder.gateway.readProfiles(a.user.uid)
            fail("une autre famille ne doit rien lire")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
            assertEquals("Accès refusé par la base (règles Firestore à vérifier).", SyncEngine.explain(e, true))
        }
        try {
            a.db.collection("familles").document(a.user.uid).collection("profils").document("pnontexte")
                .set(mapOf("p" to 5)).await()
            fail("les règles exigent p texte")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    @Test
    fun concurrentTransactions_fromTwoDevices_noLostUpdate() = runBlocking {
        val a = Device("A", "famille3"); val b = Device("B", "famille3")
        val uid = a.user.uid
        val jobs = (1..8).flatMap { i ->
            listOf(a to "a$i", b to "b$i").map { (d, token) ->
                async(Dispatchers.IO) {
                    d.gateway.transactProfile(uid, "pconc", d.repo.deviceId()) { cur ->
                        val o = cur?.let { ProfileCodec.json.parseToJsonElement(it).jsonObject }
                        val list = (o?.get("tokens") as? JsonArray).orEmpty() + JsonPrimitive(token)
                        JsonObject(mapOf("id" to JsonPrimitive("pconc"), "tokens" to JsonArray(list))).toString()
                    }
                }
            }
        }
        jobs.awaitAll()
        val final = a.gateway.readProfiles(uid)["pconc"]!!
        val tokens = (ProfileCodec.json.parseToJsonElement(final).jsonObject["tokens"] as JsonArray).map { (it as JsonPrimitive).content }
        assertEquals("aucune écriture perdue", 16, tokens.size)
        assertEquals(16, tokens.toSet().size)
    }

    @Test
    fun bothDevicesSyncAtTheSameTime_totalIsExact() = runBlocking {
        val a = Device("A", "famille4"); val b = Device("B", "famille4")
        val p = a.repo.addProfile("Inès", "🐼", "#264653")
        a.sync(); b.sync()
        var expected = 0
        repeat(4) { round ->
            a.earn(p.id, 3 + round); b.earn(p.id, 2); expected += 5 + round
            listOf(async(Dispatchers.IO) { a.sync() }, async(Dispatchers.IO) { b.sync() }).awaitAll()
        }
        a.sync(); b.sync(); a.sync()
        assertEquals(expected, a.byName("Inès").xp)
        assertEquals(expected, b.byName("Inès").xp)
    }

    @Test
    fun familyDocument_mergedNotReplaced() = runBlocking {
        val a = Device("A", "famille5")
        val ref = a.db.collection("familles").document(a.user.uid)
        ref.set(mapOf("futurReglage" to "gardé", "gone" to mapOf("pvieux" to 1L))).await()
        a.gateway.mergeFamily(a.user.uid, mapOf("pnouveau" to 2L), "hash", 3L, "parent@example.com")
        val snap = ref.get(Source.SERVER).await()
        assertEquals("gardé", snap.getString("futurReglage"))
        @Suppress("UNCHECKED_CAST")
        val gone = snap.get("gone") as Map<String, Any>
        assertEquals(setOf("pvieux", "pnouveau"), gone.keys)
        val fam = a.gateway.readFamily(a.user.uid)!!
        assertEquals("hash", fam.pin)
        assertEquals(3L, fam.pinAt)
    }
}
