package io.github.wael3rd.arabemaison.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import io.github.wael3rd.arabemaison.data.db.AppDatabase
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.model.Counter
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.ProfileCodec
import io.github.wael3rd.arabemaison.domain.sync.CloudUser
import io.github.wael3rd.arabemaison.domain.sync.SyncCore
import io.github.wael3rd.arabemaison.domain.sync.SyncOutcome
import io.github.wael3rd.arabemaison.sync.FakeCloud
import io.github.wael3rd.arabemaison.sync.FakeGateway
import io.github.wael3rd.arabemaison.sync.PwaDevice
import io.github.wael3rd.arabemaison.sync.TestClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Chemins de perte ou de double comptage côté stockage (relecture « zéro perte ») :
 *  1. base copiée d'un téléphone à l'autre (même identifiant d'appareil sur deux appareils) ;
 *  2. copies et exports rattachés à un compte, copies protégées de la rotation ;
 *  3. fichier d'un profil réimporté (ici, sur un autre appareil du compte, dans la PWA) ;
 *  et la migration de la base 1 -> 2.
 * Appareils réels : base Room sur fichier, marqueur d'installation sur fichier, SyncCore sur un faux compte partagé.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class DataSafetyTest {
    @get:Rule val tmp = TemporaryFolder()
    private val clock = TestClock()
    private val cloud = FakeCloud(clock)
    private val fam = CloudUser("uidFamille", "parent@example.com")
    private val other = CloudUser("uidAutre", "autre@example.com")
    private val opened = mutableListOf<Phone>()

    @After fun closeAll() { opened.forEach { runCatching { it.db.close() } } }

    /** Un téléphone avec l'appli native : base Room sur fichier + marqueur d'installation (noBackupFilesDir). */
    inner class Phone(val name: String) {
        val dbFile = File(tmp.root, "$name.db")
        val markerFile = File(tmp.root, "$name-no_backup/installation")
        val log = ListLog()
        lateinit var db: AppDatabase
        lateinit var repo: RoomProgressRepository
        private val gateway = FakeGateway(cloud)
        private lateinit var core: SyncCore
        init { open() }

        fun open() {
            val ctx = ApplicationProvider.getApplicationContext<Context>()
            db = Room.databaseBuilder(ctx, AppDatabase::class.java, dbFile.absolutePath).addMigrations(*AppDatabase.MIGRATIONS).build()
            repo = RoomProgressRepository(db, clock, log, marker = FileInstallMarker(markerFile))
            core = SyncCore(repo, gateway)
            opened += this
        }
        fun close() = db.close()
        suspend fun sync(u: CloudUser = fam) = core.syncOnce(u)
        suspend fun add(n: String): Profile = repo.addProfile(n, "🐱", "#2a9d8f").also { clock.advance() }
        suspend fun earn(id: String, xp: Int) { repo.updateProfile(id) { ProfileOps.addXp(it, xp, clock.today()) }; clock.advance() }
        fun byId(id: String) = repo.state.value.profiles.firstOrNull { it.id == id }
        suspend fun backups() = repo.backups().first()
        suspend fun kept() = repo.keptBackups().first()
    }

    /** Copie la base (et ses fichiers -wal / -shm) d'un téléphone fermé vers un autre nom : ce que fait un transfert. */
    private fun cloneDb(from: Phone, to: String) {
        from.close()
        tmp.root.listFiles()!!.filter { it.name.startsWith(from.dbFile.name) }.forEach {
            it.copyTo(File(tmp.root, to + ".db" + it.name.removePrefix(from.dbFile.name)), overwrite = true)
        }
        from.open()
    }

    // ================================================================== 1. identifiant d'appareil

    @Test fun baseCopieeSansMarqueur_nouvelIdentifiant_etLesXpDesDeuxTelephonesSAdditionnent(): Unit = runBlocking {
        val a = Phone("a")
        val s = a.add("Sara"); a.earn(s.id, 100); a.sync()
        val idA = a.repo.deviceId()
        assertThat(a.markerFile.readText()).isEqualTo(idA)

        cloneDb(a, "b") // le nouveau téléphone reçoit la base, pas le marqueur
        val b = Phone("b")
        b.repo.load()
        val idB = b.repo.deviceId()
        assertThat(idB).isNotEqualTo(idA)
        assertThat(a.repo.deviceId()).isEqualTo(idA) // l'appareil d'origine ne change pas
        val copy = b.byId(s.id)!!
        assertThat(copy.xp).isEqualTo(100) // rien ne bouge à l'écran
        assertThat(copy.mine).isEqualTo(Counter())
        assertThat(copy.dev[idA]!!.xp).isEqualTo(100) // l'historique reste sous l'identifiant d'origine
        assertThat(b.log.lines.any { it.second.contains("autre installation") }).isTrue()

        b.sync()
        a.earn(s.id, 30); b.earn(s.id, 50)
        repeat(2) { a.sync(); b.sync() }
        assertThat(a.byId(s.id)!!.xp).isEqualTo(180)
        assertThat(b.byId(s.id)!!.xp).isEqualTo(180)
        assertThat(cloud.xp(fam.uid, s.id)).isEqualTo(180)
        assertThat(a.byId(s.id)!!.days.values.sum()).isEqualTo(180)

        // le nouvel identifiant est ensuite stable (marqueur posé)
        b.close(); b.open(); b.repo.load()
        assertThat(b.repo.deviceId()).isEqualTo(idB)
        assertThat(b.markerFile.readText()).isEqualTo(idB)
    }

    @Test fun baseSansMarqueurSansCompte_totauxIntactsPuisCompteJuste(): Unit = runBlocking {
        // Base d'une version d'avant le marqueur (ou transférée) : pas encore de compte, deux enfants.
        val a = Phone("a")
        val s = a.add("Sara"); a.earn(s.id, 40)
        val y = a.add("Yanis")
        a.repo.updateProfile(y.id) { ProfileOps.mark(ProfileOps.addXp(it, 12, clock.today()), "u1w1", true, clock.now()) }
        val before = a.repo.state.value.profiles
        val oldId = a.repo.deviceId()
        val bk = a.repo.backupNow("manuelle")
        a.close(); a.markerFile.delete(); a.open(); a.repo.load()
        val newId = a.repo.deviceId()
        assertThat(newId).isNotEqualTo(oldId)
        val after = a.repo.state.value.profiles
        for (p in before) {
            val q = after.first { it.id == p.id }
            assertWithMessage(p.name).that(q.xp).isEqualTo(p.xp)
            assertWithMessage(p.name).that(q.days).isEqualTo(p.days)
            assertWithMessage(p.name).that(q.weeks).isEqualTo(p.weeks)
            assertWithMessage(p.name).that(q.words).isEqualTo(p.words)
            assertWithMessage(p.name).that(q.dev[oldId]).isEqualTo(p.mine)
            // même total recalculé par la fusion du compte : ni perte ni double
            assertWithMessage(p.name).that(io.github.wael3rd.arabemaison.domain.sync.SyncMerge.recompute(q, newId).xp).isEqualTo(p.xp)
        }
        assertThat(a.repo.state.value.dirtyIds).isEqualTo(before.map { it.id }.toSet()) // toujours à envoyer
        a.sync()
        assertThat(cloud.xp(fam.uid, s.id)).isEqualTo(40)
        assertThat(cloud.xp(fam.uid, y.id)).isEqualTo(12)
        a.earn(s.id, 5); a.sync()
        assertThat(cloud.xp(fam.uid, s.id)).isEqualTo(45)
        assertThat(a.byId(s.id)!!.xp).isEqualTo(45)
        // une copie d'avant le changement d'identifiant se restaure sans doubler
        a.repo.restoreBackup(bk)
        assertThat(a.byId(s.id)!!.xp).isEqualTo(45)
        assertThat(a.byId(y.id)!!.xp).isEqualTo(12)
    }

    @Test fun marqueurIllisible_onGardeLIdentifiant(): Unit = runBlocking {
        val a = Phone("a"); a.add("Sara")
        val id = a.repo.deviceId()
        a.close()
        a.markerFile.delete(); a.markerFile.mkdirs() // un dossier à la place du fichier : illisible
        a.open(); a.repo.load()
        assertThat(a.repo.deviceId()).isEqualTo(id)
        assertThat(a.log.lines.any { it.first == "erreur" && it.second.contains("marqueur") }).isTrue()
    }

    /** 1 (a) : rien de l'appli ne part dans la sauvegarde Google ni dans le transfert de téléphone à téléphone. */
    @Test fun manifesteExclutLaBaseDeLaSauvegardeEtDuTransfert() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertThat(manifest).contains("android:allowBackup=\"false\"")
        assertThat(manifest).contains("android:dataExtractionRules=\"@xml/data_extraction_rules\"")
        assertThat(manifest).contains("android:fullBackupContent=\"@xml/backup_rules\"")
        val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
        fun excluded(file: String, section: String?): Map<String, String> {
            val d = doc.parse(File("src/main/res/xml/$file"))
            val root = if (section == null) d.documentElement else d.getElementsByTagName(section).item(0) as org.w3c.dom.Element
            assertWithMessage("$file $section").that(root.getElementsByTagName("include").length).isEqualTo(0)
            val ex = root.getElementsByTagName("exclude")
            return (0 until ex.length).associate { i ->
                val e = ex.item(i) as org.w3c.dom.Element
                e.getAttribute("domain") to e.getAttribute("path")
            }
        }
        for (section in listOf("cloud-backup", "device-transfer")) {
            val ex = excluded("data_extraction_rules.xml", section)
            for (domain in listOf("root", "database", "file", "sharedpref", "device_root", "device_database")) {
                assertWithMessage("$section $domain").that(ex[domain]).isEqualTo(".")
            }
        }
        val full = excluded("backup_rules.xml", null)
        for (domain in listOf("root", "database", "file", "sharedpref")) assertWithMessage("full $domain").that(full[domain]).isEqualTo(".")
    }

    // ================================================================== 2. comptes et copies protégées

    @Test fun copiesEtExportsDisentLeCompte_restaurerSousUnAutreCompteSeVoit(): Unit = runBlocking {
        val a = Phone("a")
        val s = a.add("Sara"); a.earn(s.id, 20)
        val before = a.repo.backupNow("manuelle") // pas encore de compte
        a.sync(fam)
        val withA = a.repo.backupNow("manuelle")
        fun account(json: String) = ProfileCodec.decodeImport(json).accountUid
        assertThat(account(a.db.dao().backupJson(before)!!)).isNull()
        assertThat(account(a.db.dao().backupJson(withA)!!)).isEqualTo(fam.uid)
        val all = a.repo.exportAllJson()
        assertThat(account(all)).isEqualTo(fam.uid)
        // le fichier d'un profil reste un profil seul : aucun champ ajouté
        val one = ProfileCodec.json.parseToJsonElement(a.repo.exportProfileJson(s.id)).jsonObject
        assertThat(one.keys - ProfileCodec.KNOWN_KEYS).isEmpty()

        // même compte : rien à confirmer ; copie sans compte : rien à confirmer
        assertThat(a.repo.backupFromOtherAccount(withA)).isFalse()
        assertThat(a.repo.backupFromOtherAccount(before)).isFalse()
        assertThat(a.repo.fileFromOtherAccount(all)).isFalse()

        // déconnexion, puis connexion avec un autre compte (après mise de côté des profils de A)
        a.repo.clearProfilesAfterBackup("déconnexion")
        a.sync(other)
        assertThat(a.repo.syncSnapshot().accountUid).isEqualTo(other.uid)
        assertThat(a.repo.backupFromOtherAccount(withA)).isTrue() // l'interface demandera confirmation
        assertThat(a.repo.fileFromOtherAccount(all)).isTrue()
        assertThat(a.repo.backupFromOtherAccount(before)).isFalse()
    }

    @Test fun restaurerSansCompte_lesProfilsRestentACeluiDeLaCopie(): Unit = runBlocking {
        val a = Phone("a")
        val s = a.add("Sara"); a.earn(s.id, 20); a.sync(fam)
        a.repo.clearProfilesAfterBackup("déconnexion")
        assertThat(a.repo.syncSnapshot().accountUid).isNull()
        val bk = a.backups().first { it.reason == "déconnexion" }
        a.repo.restoreBackup(bk.id)
        assertThat(a.byId(s.id)!!.xp).isEqualTo(20)
        assertThat(a.repo.syncSnapshot().accountUid).isEqualTo(fam.uid)
        // se connecter avec un autre compte ne mélange rien : la synchro s'arrête sur « profils d'un autre compte »
        assertThat(a.sync(other)).isInstanceOf(SyncOutcome.AccountMismatch::class.java)
        assertThat(cloud.profiles[other.uid].orEmpty()).isEmpty()
        // avec le bon compte, tout repart
        assertThat(a.sync(fam)).isInstanceOf(SyncOutcome.Done::class.java)
        assertThat(cloud.xp(fam.uid, s.id)).isEqualTo(20)
    }

    @Test fun copieAvecProgresNonEnvoyes_jamaisRetireeParLaRotation_jusquASaRestauration(): Unit = runBlocking {
        val a = Phone("a")
        val s = a.add("Sara"); a.earn(s.id, 30); a.sync(fam)
        a.earn(s.id, 7) // pas encore envoyé
        a.repo.clearProfilesAfterBackup("déconnexion") // déconnexion forcée
        val kept = a.backups().first { it.reason == "déconnexion" }
        assertThat(a.kept()).containsExactly(kept.id)

        repeat(45) { clock.advance(); a.repo.backupNow("n$it") }
        val list = a.backups()
        assertThat(list.map { it.id }).contains(kept.id)
        assertThat(list).hasSize(RoomProgressRepository.KEEP_BACKUPS + 1) // 40 ordinaires + la copie protégée
        a.close(); a.open() // et après redémarrage
        assertThat(a.kept()).containsExactly(kept.id)

        // restaurée : les progrès reviennent (à envoyer), la copie redevient ordinaire
        a.repo.restoreBackup(kept.id)
        assertThat(a.byId(s.id)!!.xp).isEqualTo(37)
        assertThat(a.repo.state.value.dirtyIds).contains(s.id)
        assertThat(a.kept()).isEmpty()
        repeat(45) { clock.advance(); a.repo.backupNow("m$it") }
        assertThat(a.backups().map { it.id }).doesNotContain(kept.id)
    }

    @Test fun copieProtegee_seulLeParentLaSupprime(): Unit = runBlocking {
        val a = Phone("a")
        val s = a.add("Sara"); a.earn(s.id, 5) // jamais envoyé
        a.repo.clearProfilesAfterBackup("profils d’un autre compte mis de côté")
        val kept = a.kept().single()
        a.repo.deleteBackup(kept)
        assertThat(a.backups().map { it.id }).doesNotContain(kept)
        assertThat(a.kept()).isEmpty()
    }

    @Test fun deconnexionToutEnvoye_copieOrdinaire(): Unit = runBlocking {
        val a = Phone("a")
        val s = a.add("Sara"); a.earn(s.id, 5); a.sync(fam)
        assertThat(a.repo.state.value.dirtyIds).isEmpty()
        a.repo.clearProfilesAfterBackup("déconnexion")
        assertThat(a.backups().map { it.reason }).contains("déconnexion")
        assertThat(a.kept()).isEmpty()
    }

    // ================================================================== 3. fichier d'un profil

    @Test fun fichierDUnProfilReimporteSurLeMemeAppareil_memesXp(): Unit = runBlocking {
        val a = Phone("a")
        val s = a.add("Sara"); a.earn(s.id, 100)
        val file = a.repo.exportProfileJson(s.id)
        repeat(3) { a.repo.importJson(file) }
        assertThat(a.byId(s.id)!!.xp).isEqualTo(100)
        assertThat(a.byId(s.id)!!.days.values.sum()).isEqualTo(100)
        assertThat(a.byId(s.id)!!.dev.keys.filter { it.startsWith("pwa-") }).isEmpty() // pas de compteur inventé
        a.earn(s.id, 10)
        a.repo.importJson(file)
        assertThat(a.byId(s.id)!!.xp).isEqualTo(110)
        a.sync(fam)
        assertThat(cloud.xp(fam.uid, s.id)).isEqualTo(110)
        // et le fichier complet, pareil
        a.repo.importJson(a.repo.exportAllJson())
        assertThat(a.byId(s.id)!!.xp).isEqualTo(110)
    }

    @Test fun fichierDUnProfilImporteSurUnAutreAppareilDuCompte_pasDeDouble(): Unit = runBlocking {
        val a = Phone("a"); val b = Phone("b")
        val s = a.add("Sara"); a.earn(s.id, 100)
        a.sync(fam); b.sync(fam)
        b.repo.importJson(a.repo.exportProfileJson(s.id))
        assertThat(b.byId(s.id)!!.xp).isEqualTo(100)
        repeat(2) { b.sync(fam); a.sync(fam) }
        assertThat(a.byId(s.id)!!.xp).isEqualTo(100)
        assertThat(b.byId(s.id)!!.xp).isEqualTo(100)
        assertThat(cloud.xp(fam.uid, s.id)).isEqualTo(100)
        a.earn(s.id, 10); b.earn(s.id, 5)
        repeat(2) { b.sync(fam); a.sync(fam) }
        assertThat(cloud.xp(fam.uid, s.id)).isEqualTo(115)
        assertThat(a.byId(s.id)!!.xp).isEqualTo(115)
        // un fichier fait avant la synchro (sur l'appareil qui n'est pas encore connecté) ne double pas non plus
        val c = Phone("c")
        c.repo.importJson(b.repo.exportProfileJson(s.id))
        c.sync(fam); a.sync(fam); b.sync(fam); c.sync(fam)
        assertThat(cloud.xp(fam.uid, s.id)).isEqualTo(115)
        assertThat(c.byId(s.id)!!.xp).isEqualTo(115)
    }

    @Test fun fichierDUnProfilImporteDansLaPwa_pasDeDouble(): Unit = runBlocking {
        val a = Phone("a")
        val s = a.add("Sara"); a.earn(s.id, 100); a.sync(fam)
        val text = a.repo.exportProfileJson(s.id)
        // Ce que fait la PWA (parent.js) : normalizeProfile(JSON.parse(texte)), refus sans id ni words, puis remplace.
        val root = ProfileCodec.json.parseToJsonElement(text).jsonObject
        assertThat(root["id"]!!.jsonPrimitive.content).isEqualTo(s.id)
        assertThat(root["words"]).isInstanceOf(JsonObject::class.java)
        assertThat(root["mine"]).isInstanceOf(JsonObject::class.java) // présent : normalizeProfile le garde (vide)
        val pwa = PwaDevice("dpwa0001", cloud, clock)
        pwa.profiles = pwa.profiles.filter { it.id != s.id } + ProfileCodec.decodeLocal(root)!!
        assertThat(pwa.byId(s.id)!!.xp).isEqualTo(100) // ce que la PWA affiche
        pwa.sync(fam); a.sync(fam)
        assertThat(pwa.byId(s.id)!!.xp).isEqualTo(100)
        assertThat(cloud.xp(fam.uid, s.id)).isEqualTo(100)
        pwa.earn(s.id, 7)
        pwa.sync(fam); a.sync(fam); pwa.sync(fam)
        assertThat(cloud.xp(fam.uid, s.id)).isEqualTo(107)
        assertThat(a.byId(s.id)!!.xp).isEqualTo(107)
        assertThat(pwa.byId(s.id)!!.xp).isEqualTo(107)
    }

    @Test fun pwaSansCompteImporteLeFichier_puisSeConnecte_pasDeDouble(): Unit = runBlocking {
        // La PWA reçoit le fichier, l'enfant y joue, et elle ne se connecte qu'ensuite au compte de l'appli native.
        val a = Phone("a")
        val s = a.add("Sara"); a.earn(s.id, 60)
        val pwa = PwaDevice("dpwa0002", cloud, clock)
        pwa.profiles = listOf(ProfileCodec.decodeLocal(a.repo.exportProfileJson(s.id))!!)
        pwa.earn(s.id, 4)
        assertThat(pwa.byId(s.id)!!.xp).isEqualTo(64)
        a.sync(fam); pwa.sync(fam); a.sync(fam)
        assertThat(cloud.xp(fam.uid, s.id)).isEqualTo(64)
        assertThat(a.byId(s.id)!!.xp).isEqualTo(64)
    }

    // ================================================================== migration de la base

    /** Une vraie base de la version 1 (schéma exporté 1.json), avec les profils des fixtures, migrée en version 2. */
    @Test fun migration1vers2_toutSeRelit(): Unit = runBlocking {
        val schema = ProfileCodec.json.parseToJsonElement(File("schemas/io.github.wael3rd.arabemaison.data.db.AppDatabase/1.json").readText())
            .jsonObject["database"]!!.jsonObject
        val file = File(tmp.root, "v1.db")
        val fixtures = listOf("v1-premiere-version.json", "v2-synchro-github.json", "v3-compte-firebase.json")
        val sources = fixtures.flatMap { ProfileCodec.decodeImport(fixture(it)).profiles }
        val oldBackup = ProfileCodec.json.encodeToString(JsonObject.serializer(), JsonObject(mapOf(
            "format" to JsonPrimitive("arabe-maison-export"), "version" to JsonPrimitive(1), "deviceId" to JsonPrimitive("dvieux001"),
            "at" to JsonPrimitive(1L), "profiles" to JsonArray(sources.map(ProfileCodec::encodeLocal)),
        )))
        SQLiteDatabase.openOrCreateDatabase(file, null).use { sql ->
            for (e in schema["entities"] as JsonArray) {
                val o = e.jsonObject
                sql.execSQL(o["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", o["tableName"]!!.jsonPrimitive.content))
            }
            for (q in schema["setupQueries"] as JsonArray) sql.execSQL(q.jsonPrimitive.content)
            sources.forEachIndexed { i, p ->
                sql.execSQL("INSERT INTO profiles (id, json, position, dirty) VALUES (?, ?, ?, 0)", arrayOf(p.id, ProfileCodec.encodeLocalString(p), i))
            }
            sql.execSQL("INSERT INTO kv (`key`, value) VALUES ('deviceId', 'dvieux001')")
            sql.execSQL("INSERT INTO backups (`at`, reason, json, profileCount, summary) VALUES (1, 'copie du jour', ?, ?, 'ancienne')", arrayOf(oldBackup, sources.size))
            sql.execSQL("INSERT INTO quarantine (`at`, source, raw, error) VALUES (1, 'import', '{', 'illisible')")
            sql.version = 1
        }
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        // Sans la migration, Room refuse d'ouvrir (la version a bien changé) ; rien n'est effacé pour autant.
        val noMigration = Room.databaseBuilder(ctx, AppDatabase::class.java, file.absolutePath).build()
        assertThat(runCatching { noMigration.dao().allProfiles() }.isFailure).isTrue()
        noMigration.close()

        val db = Room.databaseBuilder(ctx, AppDatabase::class.java, file.absolutePath).addMigrations(*AppDatabase.MIGRATIONS).build()
        try {
            val repo = RoomProgressRepository(db, clock, ListLog())
            repo.load()
            val st = repo.state.value
            assertThat(st.loaded).isTrue()
            assertThat(repo.deviceId()).isEqualTo("dvieux001")
            for (p in sources) {
                val q = st.profiles.first { it.id == p.id }
                assertWithMessage(p.name).that(q.xp).isEqualTo(p.xp)
                assertWithMessage(p.name).that(q.days).isEqualTo(p.days)
                assertWithMessage(p.name).that(q.words).isEqualTo(p.words)
                assertWithMessage(p.name).that(q.done).isEqualTo(p.done)
            }
            val old = repo.backups().first().first { it.at == 1L } // la copie du jour faite au chargement s'y ajoute
            assertThat(old.summary).isEqualTo("ancienne")
            assertThat(old.reason).isEqualTo("copie du jour")
            assertThat(repo.keptBackups().first()).isEmpty()
            assertThat(db.dao().allQuarantine()).hasSize(1)
            // l'ancienne copie (format d'avant) se restaure sans doubler
            repo.restoreBackup(old.id)
            for (p in sources) assertWithMessage(p.name).that(repo.state.value.profiles.first { it.id == p.id }.xp).isEqualTo(p.xp)
        } finally { db.close() }
    }

    private fun fixture(name: String): String = javaClass.classLoader!!.getResource("fixtures/pwa/$name")!!.readText()
}
