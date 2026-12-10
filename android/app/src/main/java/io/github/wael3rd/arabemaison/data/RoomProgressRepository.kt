package io.github.wael3rd.arabemaison.data

import androidx.room.withTransaction
import io.github.wael3rd.arabemaison.data.db.AppDatabase
import io.github.wael3rd.arabemaison.data.db.BackupRow
import io.github.wael3rd.arabemaison.data.db.KvRow
import io.github.wael3rd.arabemaison.data.db.ProfileRow
import io.github.wael3rd.arabemaison.data.db.QuarantineRow
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.Dates
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.model.AppState
import io.github.wael3rd.arabemaison.domain.model.BackupInfo
import io.github.wael3rd.arabemaison.domain.model.Counter
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.ProfileCodec
import io.github.wael3rd.arabemaison.domain.model.Settings
import io.github.wael3rd.arabemaison.domain.sync.SyncMerge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.long
import kotlin.random.Random

/**
 * Dépôt Room de la progression. Même sémantique que [InMemoryProgressRepository], plus :
 *
 * - **écrire avant de rendre la main** : chaque changement part dans une transaction Room, sous un verrou.
 *   Si l'écriture échoue, l'état en mémoire garde le changement (l'enfant n'est pas interrompu),
 *   [AppState.storageError] le dit, une ligne va au journal, et l'écriture suivante réécrit tout
 *   (on compare toujours l'état voulu à ce qui est réellement sur le disque, pas au dernier essai) ;
 * - **lecture tolérante** : une donnée illisible est copiée en quarantaine et n'est jamais écrasée ni supprimée
 *   (une ligne de profil illisible n'est jamais touchée) ;
 * - **copies tournantes** (40) avant toute opération destructive et une fois par jour ; une copie qui contient des
 *   progrès non envoyés (déconnexion forcée, mise de côté) est protégée de la rotation jusqu'à sa restauration ;
 * - chaque copie et chaque export complet disent à quel compte appartenaient les profils ;
 * - si la base ne peut pas être lue du tout, rien n'est écrit (on ne recouvre pas ce qu'on n'a pas pu lire) :
 *   [AppState.loaded] reste faux, [AppState.storageError] explique, et [load] peut être relancé ;
 * - une base arrivée d'une autre installation (sans [marker] assorti) prend un nouvel identifiant d'appareil.
 */
class RoomProgressRepository(
    private val db: AppDatabase,
    private val clock: AppClock,
    private val log: DiagnosticsLog,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Marqueur hors sauvegarde et hors transfert ; null : pas de contrôle (tests qui ne s'en occupent pas). */
    private val marker: InstallMarker? = null,
) : ProgressRepository {

    private val dao = db.dao()
    private val mutex = Mutex()

    private val _state = MutableStateFlow(AppState(loaded = false))
    override val state: StateFlow<AppState> = _state.asStateFlow()
    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    override val localChanges: SharedFlow<Unit> = _changes

    // ---- état en mémoire (protégé par [mutex]) ----
    private var loaded = false
    private var sync = SyncLocalState(emptyList(), emptyMap(), null, null, 0, "", emptySet(), null, emptySet(), false)
    private var settings = Settings()
    private var lastDaily = ""
    private var lastExport = 0L
    private var storageError: String? = null
    /** Identifiant à écrire dans le marqueur d'installation dès qu'il est sur le disque. */
    private var markerPending: String? = null
    private val _lastExport = MutableStateFlow(0L)

    /** Ce qui est réellement sur le disque (dernier état connu écrit ou lu). */
    private val diskProfiles = HashMap<String, ProfileRow>()
    private val diskKv = HashMap<String, String>()
    private val pendingBackups = ArrayList<BackupRow>()
    private val pendingQuarantine = ArrayList<QuarantineRow>()
    private var lastBackupId = -1L

    // ======================================================================== lecture

    override suspend fun load() { withContext(io) { mutex.withLock { loadLocked() } } }

    override suspend fun deviceId(): String = withContext(io) {
        mutex.withLock {
            check(loadLocked()) { "Stockage local illisible : identifiant d'appareil indisponible" }
            sync.deviceId
        }
    }

    private suspend fun loadLocked(): Boolean {
        if (loaded) return true
        val rows: List<ProfileRow>
        val kv: Map<String, String>
        try {
            rows = dao.allProfiles()
            kv = dao.allKv().associate { it.key to it.value }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val msg = "Impossible de lire la progression enregistrée sur cet appareil. Rien n'a été modifié : ferme l'appli et rouvre-la."
            storageError = msg
            log.add("erreur", "lecture de la base : ${e.describe()}")
            _state.value = AppState(loaded = false, storageError = msg)
            return false
        }

        val profiles = ArrayList<Profile>()
        val dirty = HashSet<String>()
        diskProfiles.clear(); diskKv.clear()
        for (row in rows) {
            val p = ProfileCodec.decodeLocal(row.json)
            if (p == null) {
                quarantine("profils:${row.id}", row.json, "profil illisible")
                continue
            }
            diskProfiles[row.id] = row
            profiles += p
            if (row.dirty) dirty += p.id
        }
        diskKv.putAll(kv)

        fun <T> parsed(key: String, default: T, parse: (String) -> T): T {
            val raw = kv[key] ?: return default
            return try { parse(raw) } catch (e: Exception) {
                if (e is CancellationException) throw e
                pendingQuarantineAdd("kv:$key", raw, e.describe())
                default
            }
        }

        val gone = parsed("gone", emptyMap<String, Long>()) { raw ->
            (ProfileCodec.json.parseToJsonElement(raw) as JsonObject).mapValues { (it.value as JsonPrimitive).long }
        }
        val synced = parsed("syncedOnce", emptySet<String>()) { raw ->
            (ProfileCodec.json.parseToJsonElement(raw) as JsonArray).map { (it as JsonPrimitive).content }.toSet()
        }
        settings = parsed("settings", Settings()) { ProfileCodec.json.decodeFromString<Settings>(it) }
        lastDaily = kv["lastDailyBackup"] ?: ""
        lastExport = kv["lastExportAt"]?.toLongOrNull() ?: 0L
        val (deviceId, ownProfiles) = checkInstallation(kv["deviceId"]?.takeIf { it.isNotBlank() }, profiles)
        sync = SyncLocalState(
            profiles = ownProfiles,
            gone = gone,
            currentId = kv["currentId"]?.takeIf { it.isNotEmpty() },
            pinHash = kv["pinHash"]?.takeIf { it.isNotEmpty() },
            pinAt = kv["pinAt"]?.toLongOrNull() ?: 0L,
            deviceId = deviceId,
            syncedOnce = synced,
            accountUid = kv["accountUid"]?.takeIf { it.isNotEmpty() },
            dirtyIds = dirty,
            goneDirty = kv["goneDirty"] == "true",
        )
        loaded = true
        queueDailyBackupIfDue()
        flush()
        publish()
        return true
    }

    /**
     * Identifiant d'appareil de cette installation. Si la base a un identifiant mais que le marqueur d'installation
     * ne le confirme pas, la base vient d'ailleurs (transfert de téléphone, copie de fichiers) ou d'une version
     * d'avant le marqueur : on ne peut pas savoir si un autre appareil écrit encore sous cet identifiant. On en prend
     * donc un nouveau, et le compteur `mine` de chaque profil passe sous l'ancien identifiant (`dev[ancien]`).
     * Les totaux ne bougent pas ; dans le compte, ce compteur se fusionne par maximum avec celui de l'appareil
     * d'origine (même historique, compté une fois) et les nouveaux progrès d'ici s'ajoutent sous le nouvel identifiant.
     */
    private fun checkInstallation(stored: String?, profiles: List<Profile>): Pair<String, List<Profile>> {
        markerPending = null
        val id = stored ?: newDeviceId()
        val m = marker ?: return id to profiles
        val installed = try { m.read() } catch (e: Exception) {
            // Illisible n'est pas absent : on garde l'identifiant (sinon chaque démarrage en changerait).
            log.add("erreur", "marqueur d'installation illisible : ${e.describe()}")
            return id to profiles
        }
        if (installed == id) return id to profiles
        if (stored == null) { markerPending = id; return id to profiles }
        var fresh = newDeviceId()
        while (fresh == stored) fresh = newDeviceId()
        log.add("info", "base venue d'une autre installation : nouvel identifiant d'appareil $fresh, compteurs gardés sous $stored")
        markerPending = fresh
        return fresh to profiles.map { handOver(it, stored) }
    }

    private fun handOver(p: Profile, oldId: String): Profile =
        if (p.mine == Counter()) p
        else p.copy(mine = Counter(), dev = p.dev + (oldId to SyncMerge.maxCounter(p.dev[oldId], p.mine)))

    // ======================================================================== écriture

    /** Applique [f] sous verrou, écrit, publie. Rien n'est appliqué si la base n'a jamais pu être lue. */
    private suspend fun commit(backupReason: String? = null, notify: Boolean = true, f: (SyncLocalState) -> SyncLocalState) {
        val done = withContext(io) {
            mutex.withLock {
                if (!loadLocked()) return@withLock false
                if (backupReason != null) { queueBackup(backupReason); lastDaily = Dates.key(clock.today()) } else queueDailyBackupIfDue()
                sync = normalize(f(sync))
                flush()
                publish()
                true
            }
        }
        if (done && notify) _changes.tryEmit(Unit)
    }

    override suspend fun select(profileId: String?) = commit(notify = false) { it.copy(currentId = profileId) }

    override suspend fun addProfile(name: String, avatar: String, color: String): Profile {
        val p = ProfileOps.newProfile(name, avatar, color, clock.now(), clock.today())
        commit { it.copy(profiles = it.profiles + p, dirtyIds = it.dirtyIds + p.id) }
        return p
    }

    override suspend fun updateProfile(profileId: String, mutate: (Profile) -> Profile) {
        var lost = false
        commit { s ->
            val id = s.resolveId(profileId)
            if (s.profiles.none { it.id == id }) { lost = true; s }
            else s.copy(profiles = s.profiles.map { if (it.id == id) mutate(it) else it }, dirtyIds = s.dirtyIds + id)
        }
        if (lost) reportLostWrite(profileId)
    }

    /** Une écriture visait un profil introuvable : jamais en silence (journal + erreur visible du parent). */
    private suspend fun reportLostWrite(profileId: String) = withContext(io) {
        mutex.withLock {
            log.add("erreur", "écriture non enregistrée : le profil $profileId n'existe plus sur cet appareil")
            storageError = LOST_WRITE_MESSAGE
            publish()
        }
    }

    /** Anciens identifiants -> actuels (voir [SyncLocalState.aliases]), lisible hors verrou. */
    @Volatile private var aliasView: Map<String, String> = emptyMap()

    override fun resolveProfileId(profileId: String): String =
        followAliases(profileId, aliasView) { id -> _state.value.profiles.any { it.id == id } }

    override suspend fun editIdentity(profileId: String, name: String?, avatar: String?, color: String?) =
        updateProfile(profileId) { it.copy(name = name ?: it.name, avatar = avatar ?: it.avatar, color = color ?: it.color, imt = clock.now()) }

    override suspend fun removeProfile(profileId: String) = commit(backupReason = "avant suppression") { s ->
        s.copy(
            profiles = s.profiles.filter { it.id != profileId },
            currentId = s.currentId.takeIf { it != profileId },
            gone = s.gone + (profileId to clock.now()), goneDirty = true,
        )
    }

    override suspend fun resetProfile(profileId: String) = commit(backupReason = "avant remise à zéro") { s ->
        if (s.profiles.none { it.id == profileId }) s
        else s.copy(
            profiles = s.profiles.map {
                if (it.id != profileId) it else it.copy(
                    xp = 0, days = emptyMap(), weeks = emptyMap(), hearts = 5, done = emptyMap(), words = emptyMap(),
                    frozen = emptyMap(), checks = emptyMap(), mine = Counter(), dev = emptyMap(), rev = it.rev + 1,
                )
            },
            dirtyIds = s.dirtyIds + profileId,
        )
    }

    override suspend fun updateSettings(mutate: (Settings) -> Settings) = commit(notify = false) { s -> settings = mutate(settings); s }

    override suspend fun setPinHash(hash: String?) = commit { it.copy(pinHash = hash, pinAt = if (hash != null) clock.now() else 0) }

    // ======================================================================== copies

    override fun backups(): Flow<List<BackupInfo>> = dao.observeBackups()

    override fun keptBackups(): Flow<Set<Long>> = dao.observeKeptBackups().map { it.toSet() }

    override suspend fun deleteBackup(backupId: Long) = withContext(io) {
        mutex.withLock {
            try { dao.deleteBackup(backupId) } catch (e: Exception) {
                if (e is CancellationException) throw e
                log.add("erreur", "suppression de la copie $backupId : ${e.describe()}")
                throw e
            }
            log.add("info", "copie $backupId supprimée par le parent")
        }
    }

    override suspend fun backupFromOtherAccount(backupId: Long): Boolean = withContext(io) {
        mutex.withLock {
            if (!loadLocked()) return@withLock false
            val json = try { dao.backupJson(backupId) } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
            json != null && isOtherAccount(ProfileCodec.decodeImport(json).accountUid)
        }
    }

    override suspend fun fileFromOtherAccount(text: String): Boolean = withContext(io) {
        mutex.withLock { loadLocked() && isOtherAccount(ProfileCodec.decodeImport(text).accountUid) }
    }

    /** Une copie ou un fichier d'un compte, alors que les profils de l'appareil sont rattachés à un autre. */
    private fun isOtherAccount(fileAccount: String?) =
        fileAccount != null && sync.accountUid != null && fileAccount != sync.accountUid

    override suspend fun backupNow(reason: String): Long = withContext(io) {
        mutex.withLock {
            if (!loadLocked()) return@withLock -1L
            lastBackupId = -1L
            queueBackup(reason)
            flush()
            publish()
            lastBackupId
        }
    }

    override suspend fun restoreBackup(backupId: Long): ImportResult {
        val result = withContext(io) {
            mutex.withLock {
                if (!loadLocked()) return@withLock ImportResult(0, 0, 0, 1)
                val json = try { dao.backupJson(backupId) } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    log.add("erreur", "lecture de la copie $backupId : ${e.describe()}")
                    null
                }
                if (json == null) ImportResult(0, 0, 0, 1) else importLocked(json, "avant restauration").also { r ->
                    // Restaurée et écrite : la copie redevient ordinaire (ses progrès sont de nouveau « à envoyer »).
                    if (r.total > 0 && storageError == null) try { dao.releaseBackup(backupId) } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        log.add("erreur", "copie $backupId : ${e.describe()}")
                    }
                }
            }
        }
        if (result.total > 0) _changes.tryEmit(Unit)
        return result
    }

    // ======================================================================== import / export

    override suspend fun exportProfileJson(profileId: String): String = withContext(io) {
        mutex.withLock {
            check(loadLocked()) { "Stockage local illisible" }
            ProfileCodec.encodeProfileFile(sync.profiles.first { it.id == profileId }, sync.deviceId)
        }
    }

    override suspend fun exportAllJson(): String = withContext(io) {
        mutex.withLock {
            check(loadLocked()) { "Stockage local illisible" }
            ProfileCodec.encodeExport(sync.profiles, sync.deviceId, clock.now(), sync.accountUid)
        }
    }

    override val lastExportAt: StateFlow<Long> = _lastExport.asStateFlow()

    override suspend fun noteExported() = commit(notify = false) { s -> lastExport = clock.now(); s }

    override suspend fun importJson(text: String): ImportResult {
        val result = withContext(io) {
            mutex.withLock {
                if (!loadLocked()) ImportResult(0, 0, 0, 1) else importLocked(text, "avant import")
            }
        }
        if (result.total > 0) _changes.tryEmit(Unit)
        return result
    }

    /** Sous verrou. Fusionne via [SyncMerge.restore] : rien n'est remplacé à l'aveugle. */
    private suspend fun importLocked(text: String, reason: String): ImportResult {
        val file = ProfileCodec.decodeImport(text)
        if (file.profiles.isEmpty()) {
            if (text.isNotBlank()) quarantine("import", text, "aucun profil lisible dans le fichier")
            flush(); publish()
            return ImportResult(0, 0, 0, 1)
        }
        queueBackup(reason)
        lastDaily = Dates.key(clock.today())
        var added = 0; var merged = 0; var renamed = 0
        var list = sync.profiles
        var dirty = sync.dirtyIds
        for (p in file.profiles) {
            // Compteur `mine` du fichier : sous l'appareil d'origine si le fichier le dit, sinon sous une clé fixe par
            // profil (fichier de la PWA). Un `mine` vide (fichier de l'appli : ses compteurs sont déjà sous leur vraie
            // clé dans `dev`) n'apporte rien : pas de compteur inventé.
            val key = file.deviceId ?: if (p.mine == Counter()) sync.deviceId else "pwa-" + p.id
            val before = list.associateBy { it.id }
            val gone = sync.gone
            // Id de remplacement déterministe : restaurer deux fois retombe sur le même profil.
            val newId = {
                var i = 1
                while ("${p.id}r$i" in gone) i++
                "${p.id}r$i"
            }
            list = SyncMerge.restore(list, gone, p, sync.deviceId, key, newId)
            val newIds = list.map { it.id }.toSet() - before.keys
            when {
                newIds.isEmpty() -> merged++
                p.id in newIds -> added++
                else -> renamed++
            }
            dirty = dirty + list.filter { before[it.id] != it }.map { it.id }
        }
        // Profils sans compte + fichier d'un compte : ils deviennent ceux de ce compte. Une connexion à un autre
        // compte le verra (profils d'un autre compte, mise de côté) au lieu de les y mélanger en silence.
        val owner = sync.accountUid ?: file.accountUid
        sync = normalize(sync.copy(profiles = list, dirtyIds = dirty, accountUid = owner))
        flush()
        publish()
        return ImportResult(added, merged, renamed, 0)
    }

    // ======================================================================== pour la synchro

    override suspend fun syncSnapshot(): SyncLocalState = withContext(io) {
        mutex.withLock {
            check(loadLocked()) { "Stockage local illisible" }
            sync
        }
    }

    override suspend fun applySync(change: (SyncLocalState) -> SyncLocalState) =
        commit(notify = false) { s -> change(s).copy(deviceId = s.deviceId).also { aliasView = it.aliases } }

    override suspend fun quarantineRemote(source: String, raw: String, error: String) = withContext(io) {
        mutex.withLock {
            val readable = loadLocked()
            val known = pendingQuarantine.any { it.source == source && it.raw == raw } || try {
                dao.quarantineCount(source, raw) > 0
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                false
            }
            if (known) return@withLock
            pendingQuarantineAdd(source, raw, error)
            // Lisible par le parent dans le journal (espace parent, Copier) ; le texte entier est dans la table.
            log.add("erreur", "texte du document mis de côté ($source) : ${raw.take(1500)}")
            // Base illisible : rien n'est écrit (la copie attend la prochaine écriture réussie).
            if (readable) { flush(); publish() }
        }
    }

    override suspend fun confirmSent(sent: Map<String, Profile>) = commit(notify = false) { s ->
        val ok = sent.filter { (id, p) ->
            val cur = s.profiles.firstOrNull { it.id == id }
            cur != null && ProfileCodec.encodeRemote(cur, s.deviceId) == ProfileCodec.encodeRemote(p, s.deviceId)
        }.keys
        s.copy(dirtyIds = s.dirtyIds - ok)
    }

    override suspend fun clearProfilesAfterBackup(reason: String) {
        withContext(io) {
            mutex.withLock {
                if (!loadLocked()) return@withLock
                // Des progrès pas encore dans le compte : la copie en est la seule trace, la rotation ne la retire pas.
                queueBackup(reason, keep = sync.profiles.any { it.id in sync.dirtyIds })
                lastDaily = Dates.key(clock.today())
                sync = normalize(sync.copy(profiles = emptyList(), gone = emptyMap(), currentId = null, accountUid = null, dirtyIds = emptySet(), goneDirty = false))
                flush()
                publish()
            }
        }
    }

    // ======================================================================== internes (sous verrou)

    private fun normalize(s: SyncLocalState): SyncLocalState {
        val ids = s.profiles.mapTo(HashSet()) { it.id }
        return if (ids.containsAll(s.dirtyIds)) s else s.copy(dirtyIds = s.dirtyIds.filterTo(HashSet()) { it in ids })
    }

    private fun publish() {
        _state.value = AppState(
            loaded = true, profiles = sync.profiles, currentId = sync.currentId, settings = settings,
            pinHash = sync.pinHash, pinAt = sync.pinAt, gone = sync.gone, dirtyIds = sync.dirtyIds,
            storageError = storageError,
        )
        _lastExport.value = lastExport
    }

    private fun queueBackup(reason: String, keep: Boolean = false) {
        val now = clock.now()
        val profiles = sync.profiles
        pendingBackups += BackupRow(
            at = now, reason = reason,
            json = ProfileCodec.encodeExport(profiles, sync.deviceId, now, sync.accountUid),
            profileCount = profiles.size,
            summary = profiles.joinToString { "${it.name} ${it.xp} XP" },
            keep = keep,
        )
    }

    /** Une copie par jour, au chargement ou à la première écriture d'un nouveau jour (s'il y a quelque chose à copier). */
    private fun queueDailyBackupIfDue() {
        val today = Dates.key(clock.today())
        if (sync.profiles.isEmpty() || today == lastDaily) return
        queueBackup("copie du jour")
        lastDaily = today
    }

    private suspend fun quarantine(source: String, raw: String, error: String) {
        val known = try { dao.quarantineCount(source, raw) > 0 } catch (e: Exception) {
            if (e is CancellationException) throw e
            false
        }
        if (!known) pendingQuarantineAdd(source, raw, error)
    }

    private fun pendingQuarantineAdd(source: String, raw: String, error: String) {
        pendingQuarantine += QuarantineRow(at = clock.now(), source = source, raw = raw, error = error)
        log.add("erreur", "donnée illisible mise de côté ($source) : $error")
    }

    private fun desiredProfiles(): List<ProfileRow> = sync.profiles.mapIndexed { i, p ->
        ProfileRow(p.id, ProfileCodec.encodeLocalString(p), i, p.id in sync.dirtyIds)
    }

    private fun desiredKv(): Map<String, String> = buildMap {
        put("deviceId", sync.deviceId)
        sync.currentId?.let { put("currentId", it) }
        sync.pinHash?.let { put("pinHash", it) }
        put("pinAt", sync.pinAt.toString())
        put("gone", ProfileCodec.json.encodeToString(JsonObject(sync.gone.mapValues { JsonPrimitive(it.value) })))
        put("settings", ProfileCodec.json.encodeToString(settings))
        put("syncedOnce", ProfileCodec.json.encodeToString(JsonArray(sync.syncedOnce.sorted().map { JsonPrimitive(it) })))
        sync.accountUid?.let { put("accountUid", it) }
        put("goneDirty", sync.goneDirty.toString())
        if (lastDaily.isNotEmpty()) put("lastDailyBackup", lastDaily)
        if (lastExport > 0) put("lastExportAt", lastExport.toString())
    }

    /**
     * Écrit en une transaction tout ce qui diffère du disque. Ne lève jamais : un échec pose [storageError],
     * va au journal, et laisse le disque connu inchangé, donc le prochain appel réécrit tout.
     */
    private suspend fun flush(): Boolean = withContext(NonCancellable) {
        val rows = desiredProfiles()
        val kv = desiredKv()
        val upsertP = rows.filter { diskProfiles[it.id] != it }
        val deleteP = diskProfiles.keys.filter { id -> rows.none { it.id == id } }
        val upsertK = kv.filter { (k, v) -> diskKv[k] != v }.map { KvRow(it.key, it.value) }
        val deleteK = diskKv.keys.filter { it !in kv }
        val backups = pendingBackups.toList()
        val quarantined = pendingQuarantine.toList()
        if (upsertP.isEmpty() && deleteP.isEmpty() && upsertK.isEmpty() && deleteK.isEmpty() && backups.isEmpty() && quarantined.isEmpty()) {
            storageError = null
            writeMarkerIfDue()
            return@withContext true
        }
        try {
            var lastId = -1L
            db.withTransaction {
                // La quarantaine et les copies d'abord : si la suite échoue, tout est annulé ensemble.
                quarantined.forEach { dao.insertQuarantine(it) }
                backups.forEach { lastId = dao.insertBackup(it) }
                if (backups.isNotEmpty()) dao.trimBackups(KEEP_BACKUPS)
                if (upsertP.isNotEmpty()) dao.upsertProfiles(upsertP)
                if (deleteP.isNotEmpty()) dao.deleteProfiles(deleteP)
                if (upsertK.isNotEmpty()) dao.upsertKv(upsertK)
                if (deleteK.isNotEmpty()) dao.deleteKv(deleteK)
            }
            upsertP.forEach { diskProfiles[it.id] = it }
            deleteP.forEach { diskProfiles.remove(it) }
            upsertK.forEach { diskKv[it.key] = it.value }
            deleteK.forEach { diskKv.remove(it) }
            pendingBackups.removeAll(backups.toSet()); pendingQuarantine.removeAll(quarantined.toSet())
            if (backups.isNotEmpty()) lastBackupId = lastId
            storageError = null
            writeMarkerIfDue()
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            storageError = "Impossible d'enregistrer sur cet appareil. La progression reste visible mais n'est pas encore sauvegardée ; " +
                "elle sera réécrite au prochain enregistrement. Ne ferme pas l'appli et préviens un parent."
            log.add("erreur", "écriture de la base : ${e.describe()}")
            false
        }
    }

    /** Le marqueur n'est posé qu'une fois l'identifiant écrit dans la base (sinon un échec d'écriture le contredirait). */
    private fun writeMarkerIfDue() {
        val id = markerPending ?: return
        val m = marker ?: return
        if (diskKv["deviceId"] != id) return
        try {
            m.write(id)
            markerPending = null
        } catch (e: Exception) {
            log.add("erreur", "marqueur d'installation : ${e.describe()}")
        }
    }

    private fun Throwable.describe() = "${this::class.java.simpleName}: ${message ?: ""}".take(300)

    companion object {
        const val KEEP_BACKUPS = 40
        private const val ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyz"

        /** Comme la PWA : 'd' + 8 caractères base 36. */
        fun newDeviceId(): String = "d" + (1..8).map { ALPHABET[Random.nextInt(ALPHABET.length)] }.joinToString("")
    }
}
