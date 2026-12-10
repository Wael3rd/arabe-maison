package io.github.wael3rd.arabemaison.data

import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.model.AppState
import io.github.wael3rd.arabemaison.domain.model.BackupInfo
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.ProfileCodec
import io.github.wael3rd.arabemaison.domain.model.Settings
import io.github.wael3rd.arabemaison.domain.sync.SyncMerge
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Dépôt en mémoire : sert de faux dans les tests (synchro, deux appareils) et de modèle de comportement
 * pour le dépôt Room. Même sémantique que le dépôt réel, sans disque.
 */
open class InMemoryProgressRepository(
    private val clock: AppClock,
    private val device: String = "dtest",
) : ProgressRepository {
    protected val mutex = Mutex()
    private val _state = MutableStateFlow(AppState(loaded = true))
    override val state: StateFlow<AppState> = _state.asStateFlow()
    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    override val localChanges: SharedFlow<Unit> = _changes
    private var sync = SyncLocalState(emptyList(), emptyMap(), null, null, 0, device, emptySet(), null, emptySet(), false)
    private val backupList = MutableStateFlow<List<Pair<BackupInfo, String>>>(emptyList())
    private var settings = Settings()
    /** Comme la table des données illisibles du dépôt Room : (source, texte, erreur). */
    val quarantined = mutableListOf<Triple<String, String, String>>()
    /** Écritures visant un profil introuvable (le dépôt Room les met au journal). */
    val lostWrites = mutableListOf<String>()
    private var error: String? = null
    @Volatile private var aliases: Map<String, String> = emptyMap()

    override suspend fun deviceId() = device
    override suspend fun load() {}

    private fun publish() {
        _state.value = AppState(
            loaded = true, profiles = sync.profiles, currentId = sync.currentId, settings = settings,
            pinHash = sync.pinHash, pinAt = sync.pinAt, gone = sync.gone, dirtyIds = sync.dirtyIds,
            storageError = error,
        )
    }

    private suspend fun edit(changed: Boolean = true, f: (SyncLocalState) -> SyncLocalState) {
        mutex.withLock { error = null; sync = f(sync); aliases = sync.aliases; publish() }
        if (changed) _changes.tryEmit(Unit)
    }

    override suspend fun select(profileId: String?) = edit(false) { it.copy(currentId = profileId) }

    override suspend fun addProfile(name: String, avatar: String, color: String): Profile {
        val p = ProfileOps.newProfile(name, avatar, color, clock.now(), clock.today())
        edit { it.copy(profiles = it.profiles + p, dirtyIds = it.dirtyIds + p.id) }
        return p
    }

    override suspend fun updateProfile(profileId: String, mutate: (Profile) -> Profile) {
        var lost = false
        edit { s ->
            val id = s.resolveId(profileId)
            if (s.profiles.none { it.id == id }) { lost = true; s }
            else s.copy(profiles = s.profiles.map { if (it.id == id) mutate(it) else it }, dirtyIds = s.dirtyIds + id)
        }
        if (lost) mutex.withLock { lostWrites += profileId; error = LOST_WRITE_MESSAGE; publish() }
    }

    override fun resolveProfileId(profileId: String): String =
        followAliases(profileId, aliases) { id -> _state.value.profiles.any { it.id == id } }

    override suspend fun editIdentity(profileId: String, name: String?, avatar: String?, color: String?) =
        updateProfile(profileId) { it.copy(name = name ?: it.name, avatar = avatar ?: it.avatar, color = color ?: it.color, imt = clock.now()) }

    override suspend fun removeProfile(profileId: String) {
        backupNow("avant suppression")
        edit { s ->
            s.copy(
                profiles = s.profiles.filter { it.id != profileId },
                currentId = s.currentId.takeIf { it != profileId },
                gone = s.gone + (profileId to clock.now()), goneDirty = true,
            )
        }
    }

    override suspend fun resetProfile(profileId: String) {
        backupNow("avant remise à zéro")
        updateProfile(profileId) {
            it.copy(
                xp = 0, days = emptyMap(), weeks = emptyMap(), hearts = 5, done = emptyMap(), words = emptyMap(),
                frozen = emptyMap(), checks = emptyMap(), mine = io.github.wael3rd.arabemaison.domain.model.Counter(),
                dev = emptyMap(), rev = it.rev + 1,
            )
        }
    }

    override suspend fun updateSettings(mutate: (Settings) -> Settings) { mutex.withLock { settings = mutate(settings); publish() } }

    override suspend fun setPinHash(hash: String?) = edit { it.copy(pinHash = hash, pinAt = if (hash != null) clock.now() else 0) }

    override fun backups(): Flow<List<BackupInfo>> = backupList.map { l -> l.map { it.first }.sortedByDescending { it.at } }

    override suspend fun backupNow(reason: String): Long {
        val s = mutex.withLock { sync }
        val id = (backupList.value.maxOfOrNull { it.first.id } ?: 0) + 1
        val info = BackupInfo(id, clock.now(), reason, s.profiles.size, s.profiles.joinToString { "${it.name} ${it.xp} XP" })
        backupList.value = backupList.value + (info to ProfileCodec.encodeExport(s.profiles, s.deviceId, clock.now()))
        return id
    }

    override suspend fun restoreBackup(backupId: Long): ImportResult {
        val json = backupList.value.firstOrNull { it.first.id == backupId }?.second ?: return ImportResult(0, 0, 0, 1)
        return importJson(json)
    }

    override suspend fun exportProfileJson(profileId: String): String =
        mutex.withLock { ProfileCodec.encodeProfileFile(sync.profiles.first { it.id == profileId }, sync.deviceId) }

    override suspend fun exportAllJson(): String = mutex.withLock { ProfileCodec.encodeExport(sync.profiles, sync.deviceId, clock.now()) }

    override suspend fun importJson(text: String): ImportResult {
        val file = ProfileCodec.decodeImport(text)
        if (file.profiles.isEmpty()) return ImportResult(0, 0, 0, 1)
        backupNow("avant restauration")
        var added = 0; var merged = 0; var renamed = 0
        edit { s ->
            var list = s.profiles
            var dirty = s.dirtyIds
            for (p in file.profiles) {
                val key = file.deviceId ?: ("pwa-" + p.id)
                val before = list.map { it.id }.toSet()
                // Même identifiant de remplacement que le dépôt Room (et que la synchro pour un profil gardé).
                list = SyncMerge.restore(list, s.gone, p, s.deviceId, key) { SyncMerge.keptId(p.id, s.gone) }
                val newIds = list.map { it.id }.toSet() - before
                when {
                    newIds.isEmpty() -> { merged++; dirty = dirty + p.id }
                    p.id in newIds -> { added++; dirty = dirty + p.id }
                    else -> { renamed++; dirty = dirty + newIds }
                }
            }
            s.copy(profiles = list, dirtyIds = dirty)
        }
        return ImportResult(added, merged, renamed, 0)
    }

    override suspend fun syncSnapshot(): SyncLocalState = mutex.withLock { sync }

    override suspend fun applySync(change: (SyncLocalState) -> SyncLocalState) = edit(false, change)

    override suspend fun confirmSent(sent: Map<String, Profile>) = edit(false) { s ->
        val ok = sent.filter { (id, p) ->
            val cur = s.profiles.firstOrNull { it.id == id }
            cur != null && ProfileCodec.encodeRemote(cur, s.deviceId) == ProfileCodec.encodeRemote(p, s.deviceId)
        }.keys
        s.copy(dirtyIds = s.dirtyIds - ok)
    }

    override suspend fun clearProfilesAfterBackup(reason: String) {
        backupNow(reason)
        edit(false) { it.copy(profiles = emptyList(), gone = emptyMap(), currentId = null, accountUid = null, dirtyIds = emptySet(), goneDirty = false) }
    }

    override suspend fun quarantineRemote(source: String, raw: String, error: String) {
        mutex.withLock { if (quarantined.none { it.first == source && it.second == raw }) quarantined += Triple(source, raw, error) }
    }
}
