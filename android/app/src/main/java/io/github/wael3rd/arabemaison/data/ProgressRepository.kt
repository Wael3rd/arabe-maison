package io.github.wael3rd.arabemaison.data

import io.github.wael3rd.arabemaison.domain.model.AppState
import io.github.wael3rd.arabemaison.domain.model.BackupInfo
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.Settings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Source de vérité locale de la progression (Room). Toute écriture passe par ici, sous un verrou,
 * et part sur le disque avant de rendre la main : « écrire, envoyer, puis seulement oublier ».
 *
 * Invariants (playbook, section Zéro perte de progression) :
 * - copie de sauvegarde automatique avant une remise à zéro, une suppression, une restauration,
 *   un import, une déconnexion, et une fois par jour ;
 * - une écriture ratée est visible ([AppState.storageError]) au lieu d'être tue ;
 * - une donnée illisible est mise de côté (table des données illisibles), jamais écrasée ;
 * - un profil modifié ici reste marqué « à envoyer » ([AppState.dirtyIds]) tant que le compte ne l'a pas confirmé.
 */
interface ProgressRepository {
    val state: StateFlow<AppState>

    /** Émis après chaque changement local qui doit partir vers le compte (envoi groupé par la synchro). */
    val localChanges: SharedFlow<Unit>

    /** Identifiant de cet appareil pour la synchro (stable, propre à l'installation). */
    suspend fun deviceId(): String

    /** Charge l'état depuis la base. Idempotent. */
    suspend fun load()

    suspend fun select(profileId: String?)
    suspend fun addProfile(name: String, avatar: String, color: String): Profile

    /**
     * Modifie un profil (XP, mots, cœurs, étapes...). Un identifiant changé par la synchro (jumelage par prénom,
     * profil gardé après une suppression venue du compte) mène au profil actuel. Si le profil n'existe plus du
     * tout, rien n'est écrit mais ce n'est pas tu : une ligne au journal et [AppState.storageError].
     */
    suspend fun updateProfile(profileId: String, mutate: (Profile) -> Profile)

    /** Identifiant actuel d'un profil dont la synchro a pu changer l'identifiant (voir [SyncLocalState.aliases]). */
    fun resolveProfileId(profileId: String): String = profileId

    /** Change le prénom, l'avatar ou la couleur (met à jour imt). */
    suspend fun editIdentity(profileId: String, name: String? = null, avatar: String? = null, color: String? = null)

    suspend fun removeProfile(profileId: String)
    suspend fun resetProfile(profileId: String)
    suspend fun updateSettings(mutate: (Settings) -> Settings)

    /** Nouveau code parent (hash) ou null pour l'effacer. Met pinAt à maintenant (le plus récent gagne). */
    suspend fun setPinHash(hash: String?)

    // ---------- copies de sauvegarde ----------
    fun backups(): Flow<List<BackupInfo>>
    suspend fun backupNow(reason: String): Long
    /** Restaure une copie en la fusionnant avec l'état actuel (rien n'est remplacé à l'aveugle). */
    suspend fun restoreBackup(backupId: Long): ImportResult

    // ---------- import / export ----------
    /** Profil au format de la PWA (même contenu que « Sauvegarder la progression »). */
    suspend fun exportProfileJson(profileId: String): String
    /** Tous les profils, avec l'identifiant de l'appareil (relisible par importJson). */
    suspend fun exportAllJson(): String
    /** Importe un fichier de la PWA ou de l'appli native, en fusion. */
    suspend fun importJson(text: String): ImportResult

    // ---------- pour la synchro uniquement ----------
    suspend fun syncSnapshot(): SyncLocalState
    /** Applique un changement venu de la synchro (fonction pure, verrou court, pas de réseau dedans). */
    suspend fun applySync(change: (SyncLocalState) -> SyncLocalState)
    /** Le compte a confirmé ces versions : les profils encore identiques ne sont plus « à envoyer ». */
    suspend fun confirmSent(sent: Map<String, Profile>)
    /**
     * Déconnexion : copie de sauvegarde, puis les profils quittent l'appareil (ils restent dans le compte).
     * S'il reste des progrès non envoyés, la copie est protégée : la rotation ne la supprime pas.
     */
    suspend fun clearProfilesAfterBackup(reason: String)
    /**
     * Document du compte illisible : son texte est copié dans la table des données illisibles et signalé au
     * journal (une seule fois par texte). La synchro ne le réécrit ni ne le supprime.
     */
    suspend fun quarantineRemote(source: String, raw: String, error: String)

    // ---------- comptes, copies protégées, exports (ajouts ; valeurs par défaut pour les faux) ----------

    /**
     * La copie [backupId] a été faite sous un autre compte que celui des profils de l'appareil : la restaurer
     * ajouterait ses profils à ce compte-ci. L'interface demande confirmation avant [restoreBackup].
     */
    suspend fun backupFromOtherAccount(backupId: Long): Boolean = false

    /** Même question pour un fichier exporté par l'appli (« Tout exporter ») avant [importJson]. */
    suspend fun fileFromOtherAccount(text: String): Boolean = false

    /** Copies protégées (progrès non envoyés) : jamais retirées par la rotation. */
    fun keptBackups(): Flow<Set<Long>> = flowOf(emptySet())

    /** Suppression d'une copie, à la demande explicite du parent. */
    suspend fun deleteBackup(backupId: Long) {}

    /** Date du dernier fichier de progression enregistré (0 : jamais, ou inconnue). */
    val lastExportAt: StateFlow<Long> get() = NEVER_EXPORTED

    /** Un fichier de progression vient d'être enregistré par le parent. */
    suspend fun noteExported() {}
}

private val NEVER_EXPORTED: StateFlow<Long> = MutableStateFlow(0L)

/** Ce que la synchro lit et écrit localement. */
data class SyncLocalState(
    val profiles: List<Profile>,
    val gone: Map<String, Long>,
    val currentId: String?,
    val pinHash: String?,
    val pinAt: Long,
    val deviceId: String,
    /** Comptes déjà synchronisés une fois sur cet appareil (jumelage par prénom au premier passage seulement). */
    val syncedOnce: Set<String>,
    /** Compte auquel appartiennent les profils de cet appareil (faille 11), null si jamais connecté. */
    val accountUid: String?,
    val dirtyIds: Set<String>,
    /** Suppressions pas encore écrites dans le compte. */
    val goneDirty: Boolean,
    /**
     * Ancien identifiant -> identifiant actuel, pour les profils dont la synchro a changé l'identifiant. En mémoire
     * seulement : seul un écran ouvert (une leçon en cours) peut encore tenir l'ancien identifiant, et le profil
     * choisi est déjà suivi par currentId.
     */
    val aliases: Map<String, String> = emptyMap(),
) {
    /** Identifiant actuel de [id] : lui-même s'il existe, sinon celui où la synchro l'a mené. */
    fun resolveId(id: String): String = followAliases(id, aliases) { i -> profiles.any { it.id == i } }
}

/** [id] s'il existe, sinon l'identifiant où mènent les [aliases] (chaîne suivie jusqu'au bout, sans boucle). */
fun followAliases(id: String, aliases: Map<String, String>, exists: (String) -> Boolean): String {
    if (exists(id)) return id
    var cur = id
    repeat(aliases.size) { cur = aliases[cur] ?: return cur }
    return cur
}

/** Message montré au parent quand une écriture vise un profil qui n'existe plus sur l'appareil. */
const val LOST_WRITE_MESSAGE =
    "Une réponse n'a pas pu être enregistrée : son profil n'existe plus sur cet appareil (supprimé ou appareil " +
        "déconnecté pendant la leçon). Le détail est dans le journal."

data class ImportResult(val added: Int, val merged: Int, val renamed: Int, val rejected: Int) {
    val total get() = added + merged + renamed
}
