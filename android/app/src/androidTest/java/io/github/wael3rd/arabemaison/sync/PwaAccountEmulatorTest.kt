package io.github.wael3rd.arabemaison.sync

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import io.github.wael3rd.arabemaison.BuildConfig
import io.github.wael3rd.arabemaison.data.InMemoryProgressRepository
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.sync.SyncCore
import io.github.wael3rd.arabemaison.domain.sync.SyncOutcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZoneId

/**
 * L'appli native sur un compte créé par la VRAIE PWA (tools/sync/pwa-on-emulator.mjs seed) dans l'émulateur
 * Firebase. Ignoré sans l'argument d'instrumentation pwaSub (le script run-emulator-tests.sh le donne).
 */
@RunWith(AndroidJUnit4::class)
class PwaAccountEmulatorTest {
    @Test
    fun nativeJoinsAPwaAccount_withoutLosingAnything() = runBlocking {
        val sub = InstrumentationRegistry.getArguments().getString("pwaSub").orEmpty()
        assumeTrue("compte PWA non préparé", sub.isNotEmpty() && BuildConfig.FIREBASE_EMULATOR_HOST.isNotEmpty())
        runCatching {
            val c = Class.forName("android.security.NetworkSecurityPolicy")
            c.getMethod("setCleartextTrafficPermitted", Boolean::class.javaPrimitiveType).invoke(c.getMethod("getInstance").invoke(null), true)
        }.onFailure { Log.w("PwaAccountEmulatorTest", "HTTP simple : ${it.message}") }

        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val app = FirebaseSetup.app(ctx, "natif-pwa-$sub", BuildConfig.FIREBASE_EMULATOR_HOST)
        val user = FirebaseAuthPort(FirebaseAuth.getInstance(app))
            .signInWithGoogleIdToken(EmulatorTokenSource.fakeGoogleIdToken(sub, "$sub@example.com"))
        val clock = object : AppClock {
            override fun now() = System.currentTimeMillis()
            override fun zone(): ZoneId = ZoneId.systemDefault()
        }
        val repo = InMemoryProgressRepository(clock, "dnatif01")
        val core = SyncCore(repo, FirestoreCloudGateway(FirebaseFirestore.getInstance(app)))

        assertTrue(core.syncOnce(user) is SyncOutcome.Done)
        val adam = repo.state.value.profiles.first { it.name == "Adam" }
        assertEquals(12, adam.xp)
        assertEquals(7, repo.state.value.profiles.first { it.name == "Yasmine" }.xp)
        assertEquals("hash-pwa", repo.syncSnapshot().pinHash)
        assertTrue(adam.words.containsKey("u1w1"))

        repo.updateProfile(adam.id) { ProfileOps.mark(ProfileOps.addXp(it, 5, clock.today()), "u2w1", true, clock.now()) }
        val zayd = repo.addProfile("Zayd", "🐼", "#264653")
        repo.updateProfile(zayd.id) { ProfileOps.addXp(it, 3, clock.today()) }
        core.syncOnce(user)
        core.syncOnce(user)
        assertEquals(17, repo.state.value.profiles.first { it.id == adam.id }.xp)
        assertTrue(repo.state.value.dirtyIds.none { id -> repo.state.value.profiles.any { it.id == id } })
    }
}
