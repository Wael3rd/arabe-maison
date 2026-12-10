package io.github.wael3rd.arabemaison.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import io.github.wael3rd.arabemaison.data.db.AppDatabase
import io.github.wael3rd.arabemaison.data.db.ProfileRow
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.ProfileCodec
import io.github.wael3rd.arabemaison.domain.model.Settings
import io.github.wael3rd.arabemaison.domain.sync.SyncMerge
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class FakeClock(var ms: Long = 1_741_000_000_000L) : AppClock {
    override fun now() = ms++ // monotone : deux profils créés à la suite n'ont jamais le même id
    override fun zone(): ZoneId = ZoneOffset.UTC
    fun advanceDays(n: Long) { ms += n * 86_400_000L }
}

class ListLog : DiagnosticsLog {
    val lines = mutableListOf<Pair<String, String>>()
    override fun add(level: String, message: String) { lines += level to message }
    override fun recent() = kotlinx.coroutines.flow.flowOf(emptyList<LogEntry>())
    override suspend fun exportText() = lines.joinToString("\n")
}

/** Un appareil : une base sur fichier, qu'on peut fermer et rouvrir. */
class Device(private val file: File, val clock: FakeClock, val log: ListLog = ListLog()) {
    lateinit var db: AppDatabase
    lateinit var repo: RoomProgressRepository
    init { open() }
    fun open() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.databaseBuilder(ctx, AppDatabase::class.java, file.absolutePath).build()
        repo = RoomProgressRepository(db, clock, log)
    }
    fun reopen() { db.close(); open() }
    suspend fun backups() = repo.backups().first()
    suspend fun quarantine() = db.dao().allQuarantine()
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RoomProgressRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()
    private val devices = mutableListOf<Device>()

    private fun device(name: String = "a.db", clock: FakeClock = FakeClock()) =
        Device(File(tmp.root, name), clock).also { devices += it }

    @After fun closeAll() { devices.forEach { runCatching { it.db.close() } } }

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResource("fixtures/pwa/$name")!!.readText()

    private fun source(name: String): List<Profile> = ProfileCodec.decodeImport(fixture(name)).profiles
    private fun sourceJson(name: String): List<JsonObject> = when (val r = ProfileCodec.json.parseToJsonElement(fixture(name))) {
        is JsonArray -> r.map { it as JsonObject }
        else -> listOf(r as JsonObject)
    }

    private fun assertSameProgress(actual: Profile, expected: Profile, label: String) {
        assertWithMessage("$label xp").that(actual.xp).isEqualTo(expected.xp)
        assertWithMessage("$label days").that(actual.days).isEqualTo(expected.days)
        assertWithMessage("$label weeks").that(actual.weeks).isEqualTo(expected.weeks)
        assertWithMessage("$label done").that(actual.done).isEqualTo(expected.done)
        assertWithMessage("$label words").that(actual.words).isEqualTo(expected.words)
        assertWithMessage("$label hearts").that(actual.hearts).isEqualTo(expected.hearts)
        assertWithMessage("$label freezes").that(actual.freezes).isEqualTo(expected.freezes)
        assertWithMessage("$label frozen").that(actual.frozen).isEqualTo(expected.frozen)
        assertWithMessage("$label checks").that(actual.checks).isEqualTo(expected.checks)
        assertWithMessage("$label created").that(actual.created).isEqualTo(expected.created)
        assertWithMessage("$label name").that(actual.name).isEqualTo(expected.name)
        assertWithMessage("$label rev").that(actual.rev).isEqualTo(expected.rev)
    }

    private val importable = listOf(
        "v1-premiere-version.json", "v2-synchro-github.json", "v3-compte-firebase.json",
        "sauvegarde-un-profil.json", "compte-champ-inconnu.json", "remis-a-zero.json",
    )

    // ------------------------------------------------------------------ fixtures de la PWA

    @Test fun chaqueFixtureImporteeResteIdentique(): Unit = runBlocking {
        for (name in importable) {
            val d = device("fx-$name.db")
            val src = source(name)
            assertThat(src).isNotEmpty()
            val r = d.repo.importJson(fixture(name))
            assertWithMessage(name).that(r.rejected).isEqualTo(0)
            assertWithMessage(name).that(r.added).isEqualTo(src.size)
            for (s in src) {
                val got = d.repo.state.value.profiles.first { it.id == s.id }
                assertSameProgress(got, s, name)
            }
            // et après fermeture / réouverture
            d.reopen()
            d.repo.load()
            for (s in src) assertSameProgress(d.repo.state.value.profiles.first { it.id == s.id }, s, "$name (rouvert)")
        }
    }

    @Test fun champInconnuReecritTelQuel(): Unit = runBlocking {
        val d = device()
        d.repo.importJson(fixture("compte-champ-inconnu.json"))
        val id = source("compte-champ-inconnu.json").single().id
        val expected = sourceJson("compte-champ-inconnu.json").single()["futur"]
        assertThat(expected).isNotNull()
        suspend fun check(where: String) {
            val out = ProfileCodec.json.parseToJsonElement(d.repo.exportProfileJson(id)) as JsonObject
            assertWithMessage(where).that(out["futur"]).isEqualTo(expected)
        }
        check("après import")
        d.repo.updateProfile(id) { ProfileOps.addXp(it, 5, d.clock.today()) }
        check("après changement")
        d.reopen(); d.repo.load()
        check("après réouverture")
        assertThat(ProfileCodec.json.parseToJsonElement(d.repo.exportAllJson()).toString()).contains("badges")
    }

    @Test fun exportProfilEstLeFormatLocalDeLaPwa(): Unit = runBlocking {
        val d = device()
        d.repo.importJson(fixture("sauvegarde-un-profil.json"))
        val p = d.repo.state.value.profiles.single()
        // Format local de la PWA ; le compteur de l'appareil est rangé sous son identifiant (mine vide).
        assertThat(d.repo.exportProfileJson(p.id)).isEqualTo(ProfileCodec.encodeProfileFile(p, d.repo.deviceId()))
        // et le fichier se réimporte sans perte sur un autre appareil
        val e = device("b.db")
        e.repo.importJson(d.repo.exportProfileJson(p.id))
        assertSameProgress(e.repo.state.value.profiles.single(), source("sauvegarde-un-profil.json").single(), "réimport")
    }

    @Test fun exportToutRelisible(): Unit = runBlocking {
        val d = device()
        d.repo.importJson(fixture("v1-premiere-version.json"))
        val e = device("b.db")
        val r = e.repo.importJson(d.repo.exportAllJson())
        assertThat(r.added).isEqualTo(2)
        for (s in source("v1-premiere-version.json")) assertSameProgress(e.repo.state.value.profiles.first { it.id == s.id }, s, "export complet")
    }

    // ------------------------------------------------------------------ survie à la réouverture

    @Test fun toutSurvitALaReouverture(): Unit = runBlocking {
        val d = device()
        val id = d.repo.addProfile("Aya", "🦊", "#ff8a3d").id
        d.repo.updateProfile(id) {
            var p = ProfileOps.addXp(it, 30, d.clock.today())
            p = ProfileOps.mark(p, "u1w3", true, d.clock.now())
            ProfileOps.complete(p, "u1-learn1", d.clock.now()).copy(checks = mapOf("u10" to true))
        }
        d.repo.select(id)
        d.repo.setPinHash("abc123")
        d.repo.updateSettings { it.copy(rate = 0.7f, dailyGoal = 40) }
        val gone = d.repo.addProfile("Bob", "🐼", "#4da3ff").id
        d.repo.removeProfile(gone)
        val deviceId = d.repo.deviceId()
        val before = d.repo.state.value
        assertThat(deviceId).matches("d[0-9a-z]{8}")

        d.reopen()
        assertThat(d.repo.state.value.loaded).isFalse()
        d.repo.load()
        val after = d.repo.state.value
        assertThat(after.profiles).isEqualTo(before.profiles)
        assertThat(after.currentId).isEqualTo(id)
        assertThat(after.pinHash).isEqualTo("abc123")
        assertThat(after.pinAt).isEqualTo(before.pinAt)
        assertThat(after.settings).isEqualTo(Settings(rate = 0.7f, dailyGoal = 40))
        assertThat(after.gone).isEqualTo(before.gone)
        assertThat(after.gone).containsKey(gone)
        assertThat(after.dirtyIds).isEqualTo(before.dirtyIds)
        assertThat(d.repo.deviceId()).isEqualTo(deviceId) // jamais changé
        assertThat(after.storageError).isNull()
        d.repo.setPinHash(null)
        d.reopen()
        assertThat(d.repo.syncSnapshot().pinHash).isNull()
        assertThat(d.repo.syncSnapshot().pinAt).isEqualTo(0L)
    }

    @Test fun syncSnapshotEtCompteSurvivent(): Unit = runBlocking {
        val d = device()
        d.repo.addProfile("Aya", "🦊", "#fff")
        d.repo.applySync { it.copy(accountUid = "uid1", syncedOnce = setOf("uid1"), goneDirty = true, gone = mapOf("x" to 5L)) }
        d.reopen(); d.repo.load()
        val s = d.repo.syncSnapshot()
        assertThat(s.accountUid).isEqualTo("uid1")
        assertThat(s.syncedOnce).containsExactly("uid1")
        assertThat(s.goneDirty).isTrue()
        assertThat(s.gone).containsExactly("x", 5L)
        assertThat(s.dirtyIds).hasSize(1) // applySync a gardé le dirty existant
    }

    // ------------------------------------------------------------------ lecture tolérante

    @Test fun ligneIllisibleEnQuarantaineLesAutresSeChargent(): Unit = runBlocking {
        val d = device()
        d.repo.importJson(fixture("v1-premiere-version.json"))
        val raw = fixture("ligne-illisible.txt")
        d.db.dao().upsertProfiles(listOf(ProfileRow("pme5f6a9", raw, 9, false)))
        d.reopen()
        d.repo.load()
        val st = d.repo.state.value
        assertThat(st.loaded).isTrue()
        assertThat(st.profiles.map { it.id }).containsExactly("pm7k2x9a1", "pm7k3b0c2")
        assertThat(d.quarantine().map { it.raw }).containsExactly(raw)
        assertThat(d.quarantine().single().source).isEqualTo("profils:pme5f6a9")
        // la ligne n'est ni écrasée ni supprimée par les écritures suivantes
        d.repo.updateProfile("pm7k2x9a1") { it.copy(hearts = 1) }
        d.repo.removeProfile("pm7k3b0c2")
        assertThat(d.db.dao().allProfiles().first { it.id == "pme5f6a9" }.json).isEqualTo(raw)
        // et elle n'est pas remise en quarantaine à chaque ouverture
        d.reopen(); d.repo.load()
        assertThat(d.quarantine()).hasSize(1)
        assertThat(d.log.lines.any { it.second.contains("illisible") }).isTrue()
    }

    @Test fun fichierIllisibleImporteEstGardeEnQuarantaine(): Unit = runBlocking {
        val d = device()
        val r = d.repo.importJson(fixture("ligne-illisible.txt"))
        assertThat(r.rejected).isEqualTo(1)
        assertThat(d.quarantine().single().source).isEqualTo("import")
        assertThat(d.repo.state.value.profiles).isEmpty()
    }

    @Test fun reglageIllisibleEnQuarantaineEtDefautsRendus(): Unit = runBlocking {
        val d = device()
        d.repo.addProfile("Aya", "🦊", "#fff")
        d.db.dao().upsertKv(listOf(io.github.wael3rd.arabemaison.data.db.KvRow("settings", "{pas du json")))
        d.reopen(); d.repo.load()
        assertThat(d.repo.state.value.settings).isEqualTo(Settings())
        assertThat(d.repo.state.value.profiles).hasSize(1)
        assertThat(d.quarantine().single().source).isEqualTo("kv:settings")
    }

    // ------------------------------------------------------------------ copies et restauration

    private suspend fun profileWithXp(d: Device, xp: Int = 50): String {
        val id = d.repo.addProfile("Aya", "🦊", "#ff8a3d").id
        d.repo.updateProfile(id) { ProfileOps.mark(ProfileOps.addXp(it, xp, d.clock.today()), "u1w3", true, d.clock.now()) }
        return id
    }

    @Test fun copieAvantRemiseAZeroEtSuppression(): Unit = runBlocking {
        val d = device()
        val id = profileWithXp(d)
        d.repo.resetProfile(id)
        val afterReset = d.backups()
        val bk = afterReset.first { it.reason == "avant remise à zéro" }
        assertThat(bk.summary).contains("50 XP")
        assertThat(d.repo.state.value.profiles.single().xp).isEqualTo(0)
        d.repo.removeProfile(id)
        val bk2 = d.backups().first { it.reason == "avant suppression" }
        assertThat(bk2.profileCount).isEqualTo(1)
        assertThat(d.repo.state.value.profiles).isEmpty()
        assertThat(d.repo.state.value.gone).containsKey(id)
    }

    @Test fun copieAvantImportEtClear(): Unit = runBlocking {
        val d = device()
        profileWithXp(d)
        d.repo.importJson(fixture("sauvegarde-un-profil.json"))
        assertThat(d.backups().map { it.reason }).contains("avant import")
        d.repo.clearProfilesAfterBackup("avant déconnexion")
        val st = d.repo.state.value
        assertThat(st.profiles).isEmpty()
        val bk = d.backups().first { it.reason == "avant déconnexion" }
        assertThat(bk.profileCount).isEqualTo(2)
        // la copie rend tout
        d.repo.restoreBackup(bk.id)
        assertThat(d.repo.state.value.profiles).hasSize(2)
    }

    @Test fun restaurerApresSuppressionRendLeProfilSousUnNouvelId(): Unit = runBlocking {
        val d = device()
        val id = profileWithXp(d)
        d.repo.removeProfile(id)
        val bk = d.backups().first { it.reason == "avant suppression" }
        val r = d.repo.restoreBackup(bk.id)
        assertThat(r.renamed).isEqualTo(1)
        val p = d.repo.state.value.profiles.single()
        assertThat(p.id).isNotEqualTo(id)
        assertThat(p.name).isEqualTo("Aya")
        assertThat(p.xp).isEqualTo(50)
        assertThat(p.words["u1w3"]?.s).isEqualTo(1)
        assertThat(d.repo.state.value.dirtyIds).contains(p.id)
        // une seconde restauration ne crée pas un deuxième profil et ne double rien
        d.repo.restoreBackup(bk.id)
        assertThat(d.repo.state.value.profiles.single().xp).isEqualTo(50)
        // supprimé de nouveau, il revient encore (autre id), la suppression ne le reprend pas
        d.repo.removeProfile(p.id)
        d.repo.restoreBackup(bk.id)
        val p2 = d.repo.state.value.profiles.single()
        assertThat(p2.id).isNotIn(listOf(id, p.id))
        assertThat(p2.xp).isEqualTo(50)
        d.reopen(); d.repo.load()
        assertThat(d.repo.state.value.profiles.single().xp).isEqualTo(50)
    }

    @Test fun restaurerApresRemiseAZeroRendLesXp(): Unit = runBlocking {
        val d = device()
        val id = profileWithXp(d, 80)
        d.repo.resetProfile(id)
        assertThat(d.repo.state.value.profiles.single().rev).isEqualTo(1)
        val bk = d.backups().first { it.reason == "avant remise à zéro" }
        val r = d.repo.restoreBackup(bk.id)
        assertThat(r.merged).isEqualTo(1)
        val p = d.repo.state.value.profiles.single()
        assertThat(p.id).isEqualTo(id)
        assertThat(p.xp).isEqualTo(80)
        assertThat(p.mine.xp).isEqualTo(80)
        assertThat(p.rev).isEqualTo(1) // la remise à zéro ne l'emporte pas, mais ne revient pas en arrière non plus
        assertThat(p.words).containsKey("u1w3")
    }

    @Test fun restaurerDeuxFoisNeDoublePasLesXp(): Unit = runBlocking {
        val d = device()
        val id = profileWithXp(d, 80)
        val bk = d.backupNowId("manuelle")
        d.repo.restoreBackup(bk)
        d.repo.restoreBackup(bk)
        d.repo.restoreBackup(bk)
        assertThat(d.repo.state.value.profiles.single { it.id == id }.xp).isEqualTo(80)
        // même chose avec un fichier de la PWA importé plusieurs fois
        val e = device("b.db")
        repeat(3) { e.repo.importJson(fixture("v3-compte-firebase.json")) }
        assertThat(e.repo.state.value.profiles.single().xp).isEqualTo(110)
    }

    private suspend fun Device.backupNowId(reason: String) = repo.backupNow(reason).also { assertThat(it).isGreaterThan(0L) }

    @Test fun memeFichierSurDeuxAppareilsPuisFusionNeDoublePas(): Unit = runBlocking {
        for (name in importable) {
            val a = device("a-$name.db"); val b = device("b-$name.db")
            a.repo.importJson(fixture(name)); b.repo.importJson(fixture(name))
            val da = a.repo.deviceId(); val db = b.repo.deviceId()
            assertThat(da).isNotEqualTo(db)
            for (s in source(name)) {
                val pa = a.repo.state.value.profiles.first { it.id == s.id }
                val pb = b.repo.state.value.profiles.first { it.id == s.id }
                val remoteB = ProfileCodec.decodeLocal(ProfileCodec.encodeRemote(pb, db))!!
                val merged = SyncMerge.mergeInto(pa, remoteB, da)
                assertWithMessage("$name xp").that(merged.xp).isEqualTo(s.xp)
                assertWithMessage("$name days").that(merged.days).isEqualTo(s.days)
                assertWithMessage("$name weeks").that(merged.weeks).isEqualTo(s.weeks)
            }
        }
        // et l'XP gagné ensuite sur un appareil s'ajoute une fois
        val a = device("a2.db"); val b = device("b2.db")
        a.repo.importJson(fixture("v2-synchro-github.json")); b.repo.importJson(fixture("v2-synchro-github.json"))
        val id = "pm8a1d4e3"
        b.repo.updateProfile(id) { ProfileOps.addXp(it, 7, b.clock.today()) }
        val remoteB = ProfileCodec.decodeLocal(ProfileCodec.encodeRemote(b.repo.state.value.profiles.first { it.id == id }, b.repo.deviceId()))!!
        val merged = SyncMerge.mergeInto(a.repo.state.value.profiles.first { it.id == id }, remoteB, a.repo.deviceId())
        assertThat(merged.xp).isEqualTo(65 + 7)
    }

    @Test fun copiesGardeesLes40PlusRecentes(): Unit = runBlocking {
        val d = device()
        profileWithXp(d)
        repeat(45) { d.clock.ms += 1000; d.repo.backupNow("n$it") }
        val l = d.backups()
        assertThat(l).hasSize(40)
        assertThat(l.first().reason).isEqualTo("n44")
        assertThat(l.map { it.reason }).doesNotContain("n0")
    }

    @Test fun copieQuotidienneUneSeuleParJour(): Unit = runBlocking {
        val clock = FakeClock()
        val d = device(clock = clock)
        val id = d.repo.addProfile("Aya", "🦊", "#fff").id // rien à copier avant le premier profil
        assertThat(d.backups()).isEmpty()
        d.repo.updateProfile(id) { ProfileOps.addXp(it, 1, clock.today()) }
        assertThat(d.backups().map { it.reason }).containsExactly("copie du jour")
        repeat(3) { d.repo.updateProfile(id) { ProfileOps.addXp(it, 1, clock.today()) } }
        d.repo.select(id)
        assertThat(d.backups()).hasSize(1)
        d.reopen(); d.repo.load() // même jour, après redémarrage
        assertThat(d.backups()).hasSize(1)
        clock.advanceDays(1)
        d.repo.updateProfile(id) { ProfileOps.addXp(it, 1, clock.today()) }
        d.repo.updateProfile(id) { ProfileOps.addXp(it, 1, clock.today()) }
        assertThat(d.backups()).hasSize(2)
        clock.advanceDays(1)
        d.reopen(); d.repo.load() // nouveau jour : copie au chargement
        assertThat(d.backups()).hasSize(3)
        d.repo.updateProfile(id) { ProfileOps.addXp(it, 1, clock.today()) }
        assertThat(d.backups()).hasSize(3)
    }

    // ------------------------------------------------------------------ « à envoyer »

    @Test fun dirtyIdsPoseRetireGarde(): Unit = runBlocking {
        val d = device()
        val id = d.repo.addProfile("Aya", "🦊", "#fff").id
        assertThat(d.repo.state.value.dirtyIds).containsExactly(id)
        val sent = d.repo.state.value.profiles.single()
        d.repo.confirmSent(mapOf(id to sent))
        assertThat(d.repo.state.value.dirtyIds).isEmpty()
        d.reopen(); d.repo.load()
        assertThat(d.repo.state.value.dirtyIds).isEmpty()

        d.repo.updateProfile(id) { ProfileOps.addXp(it, 10, d.clock.today()) }
        assertThat(d.repo.state.value.dirtyIds).containsExactly(id)
        d.reopen(); d.repo.load()
        assertThat(d.repo.state.value.dirtyIds).containsExactly(id)

        val sent2 = d.repo.state.value.profiles.single()
        d.repo.updateProfile(id) { ProfileOps.addXp(it, 5, d.clock.today()) } // a rechangé entre-temps
        d.repo.confirmSent(mapOf(id to sent2))
        assertThat(d.repo.state.value.dirtyIds).containsExactly(id)
        d.repo.confirmSent(mapOf(id to d.repo.state.value.profiles.single()))
        assertThat(d.repo.state.value.dirtyIds).isEmpty()

        // applySync n'ajoute pas de dirty, et garde ceux qui existent
        val other = d.repo.addProfile("Bob", "🐼", "#000").id
        d.repo.applySync { s -> s.copy(profiles = s.profiles.map { it.copy(hearts = 2) }) }
        assertThat(d.repo.state.value.dirtyIds).containsExactly(other)
        d.reopen(); d.repo.load()
        assertThat(d.repo.state.value.dirtyIds).containsExactly(other)
    }

    @Test fun localChangesEmisSurChangementLocalSeulement(): Unit = runBlocking {
        val d = device()
        var n = 0
        val job = kotlinx.coroutines.GlobalScope.launchCollect(d.repo.localChanges) { n++ }
        kotlinx.coroutines.yield()
        val id = d.repo.addProfile("Aya", "🦊", "#fff").id
        d.repo.select(id)
        d.repo.applySync { it }
        d.repo.confirmSent(emptyMap())
        d.repo.updateProfile(id) { it.copy(hearts = 1) }
        kotlinx.coroutines.delay(200)
        job.cancel()
        assertThat(n).isEqualTo(2)
    }

    // ------------------------------------------------------------------ échecs d'écriture

    @Test fun storageErrorSiLEcritureEchoue(): Unit = runBlocking {
        val d = device()
        val first = d.repo.addProfile("Aya", "🦊", "#fff").id
        assertThat(d.repo.state.value.storageError).isNull()
        d.db.close() // le disque n'est plus joignable
        val second = d.repo.addProfile("Bob", "🐼", "#000").id
        val st = d.repo.state.value
        assertThat(st.profiles.map { it.id }).containsExactly(first, second) // l'enfant n'est pas interrompu
        assertThat(st.storageError).isNotNull()
        assertThat(st.storageError).contains("Impossible d'enregistrer")
        assertThat(d.log.lines.any { it.first == "erreur" && it.second.contains("écriture") }).isTrue()
    }

    @Test fun ecritureSuivanteReecritToutApresUnEchec(): Unit = runBlocking {
        val d = device()
        val first = d.repo.addProfile("Aya", "🦊", "#fff").id
        val sql = d.db.openHelper.writableDatabase
        sql.execSQL("CREATE TRIGGER boom BEFORE INSERT ON profiles BEGIN SELECT RAISE(ABORT, 'disque plein'); END")
        val second = d.repo.addProfile("Bob", "🐼", "#000").id
        d.repo.updateProfile(first) { ProfileOps.addXp(it, 9, d.clock.today()) }
        assertThat(d.repo.state.value.storageError).isNotNull()
        assertThat(d.repo.state.value.profiles).hasSize(2)
        assertThat(d.db.dao().allProfiles().map { it.id }).containsExactly(first) // le disque garde l'état d'avant
        // une copie demandée pendant la panne n'est pas perdue non plus
        d.repo.removeProfile(second)
        sql.execSQL("DROP TRIGGER boom")
        d.repo.updateProfile(first) { ProfileOps.addXp(it, 1, d.clock.today()) }
        assertThat(d.repo.state.value.storageError).isNull()
        d.reopen(); d.repo.load()
        val p = d.repo.state.value.profiles.single()
        assertThat(p.xp).isEqualTo(10)
        assertThat(d.repo.state.value.gone).containsKey(second)
        assertThat(d.backups().map { it.reason }).contains("avant suppression")
    }

    @Test fun baseIllisibleRienNEstEcritPuisRelectureReussit(): Unit = runBlocking {
        val d = device()
        d.repo.addProfile("Aya", "🦊", "#fff")
        val deviceId = d.repo.deviceId()
        val sql = d.db.openHelper.writableDatabase
        sql.execSQL("ALTER TABLE profiles RENAME TO profiles_x") // la lecture échoue
        val repo2 = RoomProgressRepository(d.db, d.clock, d.log)
        repo2.load()
        assertThat(repo2.state.value.loaded).isFalse()
        assertThat(repo2.state.value.storageError).isNotNull()
        repo2.addProfile("Bob", "🐼", "#000") // refusé : on ne recouvre pas ce qu'on n'a pas pu lire
        assertThat(repo2.state.value.profiles).isEmpty()
        assertThat(d.db.dao().allKv().first { it.key == "deviceId" }.value).isEqualTo(deviceId)
        sql.execSQL("ALTER TABLE profiles_x RENAME TO profiles")
        repo2.load() // on réessaie
        assertThat(repo2.state.value.loaded).isTrue()
        assertThat(repo2.state.value.storageError).isNull()
        assertThat(repo2.state.value.profiles.map { it.name }).containsExactly("Aya")
        assertThat(repo2.deviceId()).isEqualTo(deviceId)
    }

    @Test fun journalPlafonneA300(): Unit = runBlocking {
        val d = device()
        val log = RoomDiagnosticsLog(d.db.dao(), d.clock)
        repeat(320) { log.add("info", "ligne $it") }
        log.drain()
        val lines = d.db.dao().allLog()
        assertThat(lines).hasSize(300)
        assertThat(lines.last().message).isEqualTo("ligne 319")
        assertThat(log.exportText()).contains("ligne 319")
        assertThat(log.recent().first().first().message).isEqualTo("ligne 319")
    }

    @Test fun identifiantAppareilDifferentParBaseEtStable(): Unit = runBlocking {
        val a = device("a.db"); val b = device("b.db")
        val ia = a.repo.deviceId(); val ib = b.repo.deviceId()
        assertThat(ia).isNotEqualTo(ib)
        a.reopen()
        assertThat(a.repo.deviceId()).isEqualTo(ia)
        assertThat(Instant.ofEpochMilli(a.clock.now())).isNotNull()
    }
}

private fun kotlinx.coroutines.CoroutineScope.launchCollect(f: kotlinx.coroutines.flow.Flow<Unit>, on: () -> Unit) =
    launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { f.collect { on() } }
