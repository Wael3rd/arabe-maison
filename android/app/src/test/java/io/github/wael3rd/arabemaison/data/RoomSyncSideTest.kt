package io.github.wael3rd.arabemaison.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.domain.ProfileOps
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Dépôt Room, côté synchro : identifiants changés par la synchro, écritures perdues, documents illisibles. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RoomSyncSideTest {
    @get:Rule val tmp = TemporaryFolder()
    private val devices = mutableListOf<Device>()
    private fun device(name: String = "a.db") = Device(File(tmp.root, name), FakeClock()).also { devices += it }

    @After fun closeAll() { devices.forEach { runCatching { it.db.close() } } }

    /** Le jumelage de la synchro change l'id pendant une leçon : les réponses suivantes vont au profil jumelé. */
    @Test fun idChangedBySync_writesFollow() = runBlocking {
        val d = device()
        val old = d.repo.addProfile("Sara", "🐱", "#2a9d8f")
        d.repo.applySync { s ->
            s.copy(
                profiles = s.profiles.map { if (it.id == old.id) it.copy(id = "pCompte") else it },
                dirtyIds = setOf("pCompte"),
                aliases = mapOf(old.id to "pCompte"),
            )
        }
        d.repo.updateProfile(old.id) { ProfileOps.addXp(it, 50, d.clock.today()) }
        assertThat(d.repo.state.value.profiles.single().xp).isEqualTo(50)
        assertThat(d.repo.resolveProfileId(old.id)).isEqualTo("pCompte")
        assertThat(d.repo.state.value.storageError).isNull()
        // Écrit sur le disque sous le nouvel identifiant.
        d.reopen()
        d.repo.load()
        assertThat(d.repo.state.value.profiles.single { it.id == "pCompte" }.xp).isEqualTo(50)
    }

    /** Une écriture sur un profil introuvable n'est jamais tue : journal + erreur visible. */
    @Test fun unknownProfile_writeReported() = runBlocking {
        val d = device()
        d.repo.addProfile("Sara", "🐱", "#2a9d8f")
        d.repo.updateProfile("disparu") { ProfileOps.addXp(it, 5, d.clock.today()) }
        assertThat(d.repo.state.value.storageError).isEqualTo(LOST_WRITE_MESSAGE)
        assertThat(d.log.lines.any { it.first == "erreur" && it.second.contains("disparu") }).isTrue()
    }

    /** Document du compte illisible : une copie dans la table des données illisibles, une fois, et au journal. */
    @Test fun remoteDocumentQuarantinedOnce() = runBlocking {
        val d = device()
        d.repo.load()
        repeat(3) { d.repo.quarantineRemote("compte:uid/profils/pS", "{tronqué", "illisible") }
        val rows = d.quarantine()
        assertThat(rows.map { it.raw }).containsExactly("{tronqué")
        assertThat(d.log.lines.count { it.second.contains("{tronqué") }).isEqualTo(1)
    }
}
