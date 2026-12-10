package io.github.wael3rd.arabemaison.sync

import android.app.Activity
import io.github.wael3rd.arabemaison.domain.sync.CloudUser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeAuth(initial: CloudUser?) : AuthPort {
    val flow = MutableStateFlow(initial)
    override val user: StateFlow<CloudUser?> = flow
    var signOuts = 0
    override suspend fun signInWithGoogleIdToken(idToken: String): CloudUser = CloudUser("uid-$idToken", "$idToken@example.com").also { flow.value = it }
    override suspend fun reauthenticateWithGoogleIdToken(idToken: String) {}
    override suspend fun signOut() { signOuts++; flow.value = null }
}

class FakeTokens : GoogleIdTokenSource {
    var cleared = 0
    override suspend fun idToken(activity: Activity): String? = "jeton"
    override suspend fun clear() { cleared++ }
}

class FakeSignals : SyncSignals {
    var online = true
    var foreground = true
    var onForeground: () -> Unit = {}
    var onBackground: () -> Unit = {}
    var onOnline: () -> Unit = {}
    override fun isOnline() = online
    override fun isForeground() = foreground
    override fun start(onForeground: () -> Unit, onBackground: () -> Unit, onOnline: () -> Unit) {
        this.onForeground = onForeground; this.onBackground = onBackground; this.onOnline = onOnline
    }
}

/** Le moteur (déclencheurs, une passe à la fois, déconnexion sûre) avec un faux compte. */
class SyncEngineTest {
    private val clock = TestClock()
    private val cloud = FakeCloud(clock)
    private val fam = CloudUser("uidFamille", "parent@example.com")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After fun tearDown() { scope.cancel() }

    private class Rig(val device: NativeDevice, val engine: SyncEngine, val auth: FakeAuth, val tokens: FakeTokens, val signals: FakeSignals)

    private fun rig(id: String, user: CloudUser? = fam, configured: Boolean = true, pushDelayMs: Long = 100): Rig {
        val d = NativeDevice(id, cloud, clock)
        val auth = FakeAuth(user); val tokens = FakeTokens(); val signals = FakeSignals()
        val e = SyncEngine(
            d.repo, d.gateway, auth, tokens, signals, SyncConfig(configured), clock, scope,
            pushDelayMs = pushDelayMs, liveDelayMs = 50, pollMs = 60_000, passTimeoutMs = 5_000,
        )
        return Rig(d, e, auth, tokens, signals)
    }

    private suspend fun eventually(what: String, check: () -> Boolean) {
        withTimeout(5_000) { while (!check()) delay(20) }
        assertTrue(what, check())
    }

    @Test
    fun signOut_withUnsentProgress_asksFirst_thenForcedSignOutKeepsACopy() = runBlocking {
        val r = rig("dA")
        val adam = r.device.add("Adam")
        r.device.earn(adam.id, 10)
        assertEquals(SyncState.OK, r.engine.syncNow().state)
        r.device.earn(adam.id, 5)
        r.device.gateway.online = false // les 5 XP ne peuvent pas partir

        val ask = r.engine.signOut(force = false)
        assertEquals(SignOutResult.NeedsConfirmation(listOf("Adam")), ask)
        assertEquals("rien n'est effacé", 15, r.device.byId(adam.id)!!.xp)
        assertEquals(fam, r.auth.user.value)
        assertEquals(0, r.auth.signOuts)

        assertEquals(SignOutResult.Done, r.engine.signOut(force = true))
        assertTrue(r.device.repo.state.value.profiles.isEmpty())
        assertNull(r.auth.user.value)
        assertEquals(1, r.tokens.cleared)
        val copy = r.device.repo.backups().first().first { it.reason == "déconnexion" }
        assertTrue("une copie existe : ${copy.summary}", copy.summary.contains("Adam 15 XP"))
        assertEquals(10, cloud.xp(fam.uid, adam.id))

        // Le parent se reconnecte et restaure la copie : rien n'est perdu ni compté deux fois.
        r.device.gateway.online = true
        r.auth.flow.value = fam
        r.engine.syncNow()
        assertEquals(10, r.device.byId(adam.id)!!.xp)
        r.device.repo.restoreBackup(copy.id)
        r.engine.syncNow()
        assertEquals(15, r.device.byId(adam.id)!!.xp)
        assertEquals(15, cloud.xp(fam.uid, adam.id))
    }

    @Test
    fun signOut_allSent_noQuestion_profilesStayInAccount() = runBlocking {
        val r = rig("dA")
        val p = r.device.add("Sarah"); r.device.earn(p.id, 3)
        assertEquals(SignOutResult.Done, r.engine.signOut(force = false))
        assertTrue(r.device.repo.state.value.profiles.isEmpty())
        assertEquals(3, cloud.xp(fam.uid, p.id))
        assertEquals(SyncState.OFF, r.engine.status.value.state)
    }

    @Test
    fun signOut_withUnwrittenDeletion_asksFirst() = runBlocking {
        val r = rig("dA")
        val p = r.device.add("Sarah"); val q = r.device.add("Adam")
        r.engine.syncNow()
        r.device.gateway.online = false
        r.device.repo.removeProfile(p.id)
        // Seule la suppression n'est pas partie : la liste le dit au lieu d'être vide.
        assertEquals(SignOutResult.NeedsConfirmation(listOf(SyncEngine.GONE_UNSENT)), r.engine.signOut(force = false))
        assertEquals(listOf(q.id), r.device.repo.state.value.profiles.map { it.id })
    }

    @Test
    fun otherAccount_nothingMixed_thenSetAside() = runBlocking {
        val r = rig("dA")
        val p = r.device.add("Adam"); r.device.earn(p.id, 4)
        r.engine.syncNow()
        val other = CloudUser("uidAutre", "autre@example.com")
        val b = NativeDevice("dB", cloud, clock)
        val y = b.add("Yasmine"); b.sync(other)
        r.auth.flow.value = other
        val st = r.engine.syncNow()
        assertEquals(SyncState.ERROR, st.state)
        assertEquals(fam.uid, st.mismatchAccount)
        assertEquals(SyncEngine.MISMATCH, st.error)
        assertEquals(listOf(y.id), cloud.profiles[other.uid]!!.keys.toList())
        assertEquals(listOf("Adam"), r.device.repo.state.value.profiles.map { it.name })

        r.engine.setAsideLocalProfilesForNewAccount()
        assertEquals(listOf("Yasmine"), r.device.repo.state.value.profiles.map { it.name })
        assertNull(r.engine.status.value.mismatchAccount)
        assertTrue(r.device.repo.backups().first().any { it.summary.contains("Adam 4 XP") })
        assertEquals(4, cloud.xp(fam.uid, p.id))
    }

    @Test
    fun manyRequestsDuringAPass_onlyOneReplay() = runBlocking {
        val r = rig("dA")
        r.device.add("Adam")
        val gate = CompletableDeferred<Unit>()
        r.device.gateway.gate = gate
        val calls = (1..10).map { scope.async { r.engine.syncNow() } }
        eventually("une passe a commencé") { r.device.gateway.reads >= 1 }
        delay(100)
        gate.complete(Unit)
        calls.awaitAll()
        assertEquals("une passe + une seule passe rejouée", 2, r.device.gateway.reads)
        assertEquals(SyncState.OK, r.engine.status.value.state)
    }

    @Test
    fun triggers_localChangeIsPushed_andOtherDevicesArriveLive() = runBlocking {
        val r = rig("dA")
        val p = r.device.add("Adam")
        r.engine.start()
        eventually("premier envoi") { cloud.doc(fam.uid, p.id) != null }
        r.device.earn(p.id, 6)
        eventually("envoi groupé après un changement local") { cloud.xp(fam.uid, p.id) == 6 }
        eventually("plus rien à envoyer") { r.engine.status.value.pendingCount == 0 }
        // Un autre appareil écrit : l'écoute en direct ramène ses progrès sans action.
        val b = NativeDevice("dB", cloud, clock)
        b.sync(fam); b.earn(p.id, 4); b.sync(fam)
        eventually("écoute en direct") { r.device.byId(p.id)?.xp == 10 }
        // Retour du réseau.
        r.device.gateway.online = false; r.signals.online = false
        r.device.earn(p.id, 1)
        delay(300)
        assertEquals(10, cloud.xp(fam.uid, p.id))
        assertEquals(1, r.engine.status.value.pendingCount)
        r.device.gateway.online = true; r.signals.online = true
        r.signals.onOnline()
        eventually("envoi au retour du réseau") { cloud.xp(fam.uid, p.id) == 11 }
    }

    @Test
    fun goingToBackground_sendsWhatIsWaiting() = runBlocking {
        val r = rig("dA", pushDelayMs = 60_000) // l'envoi groupé n'aurait lieu que dans une minute
        val p = r.device.add("Adam")
        r.engine.start()
        eventually("premier envoi") { cloud.doc(fam.uid, p.id) != null && r.engine.status.value.state == SyncState.OK }
        delay(400) // la passe relancée par l'écoute de notre propre écriture se termine (et n'écrit rien)
        r.device.earn(p.id, 2)
        delay(200)
        assertEquals(0, cloud.xp(fam.uid, p.id))
        r.signals.onBackground()
        eventually("envoi au départ en arrière-plan") { cloud.xp(fam.uid, p.id) == 2 }
    }

    @Test
    fun notConfigured_saysSoClearly() = runBlocking {
        val r = rig("dA", user = null, configured = false)
        assertFalse(r.engine.configured)
        assertEquals(SyncEngine.NOT_CONFIGURED, r.engine.status.value.error)
        assertEquals(SyncState.OFF, r.engine.syncNow().state)
    }

    @Test
    fun offline_isExplainedInFrench() = runBlocking {
        val r = rig("dA")
        r.signals.online = false
        val st = r.engine.syncNow()
        assertEquals(SyncState.ERROR, st.state)
        assertEquals("Pas de connexion pour l’instant.", st.error)
        r.signals.online = true
        r.device.gateway.online = false
        assertEquals("hors ligne", r.engine.syncNow().error)
    }
}
