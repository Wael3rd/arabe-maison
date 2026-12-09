package io.github.wael3rd.arabemaison.sync

import android.app.Activity
import io.github.wael3rd.arabemaison.domain.sync.CloudUser
import kotlinx.coroutines.flow.StateFlow

/** Compte famille (Google + Firestore) vu par l'interface. CONTRAT : interface figée. */
interface AccountService {
    val status: StateFlow<SyncStatus>
    /** La connexion Google est configurée dans cette version (identifiant client présent). */
    val configured: Boolean
    fun start()
    suspend fun signIn(activity: Activity): SignInResult
    suspend fun syncNow(): SyncStatus
    /** Déconnexion sûre : si [force] est faux et que des progrès ne sont pas partis, rien n'est effacé. */
    suspend fun signOut(force: Boolean): SignOutResult
    /** Les profils de l'appareil appartiennent à un autre compte : on les met de côté (copie) puis on continue. */
    suspend fun setAsideLocalProfilesForNewAccount()
    /** Code parent oublié : revérifier l'identité avec Google. */
    suspend fun reauthenticate(activity: Activity): Boolean
}

enum class SyncState { OFF, IDLE, SYNCING, OK, ERROR }

data class SyncStatus(
    val state: SyncState = SyncState.OFF,
    val user: CloudUser? = null,
    val error: String? = null,
    val lastSync: Long = 0,
    /** Compte des profils de l'appareil, différent du compte connecté (faille 11). */
    val mismatchAccount: String? = null,
    /** Profils pas encore confirmés dans le compte. */
    val pendingCount: Int = 0,
)

sealed interface SignInResult {
    data object Ok : SignInResult
    data object Cancelled : SignInResult
    data class Failed(val message: String) : SignInResult
}

sealed interface SignOutResult {
    data object Done : SignOutResult
    /** Des progrès ne sont pas partis : [names] des profils concernés. */
    data class NeedsConfirmation(val names: List<String>) : SignOutResult
}
