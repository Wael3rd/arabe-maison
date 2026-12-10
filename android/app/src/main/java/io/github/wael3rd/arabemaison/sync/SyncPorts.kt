package io.github.wael3rd.arabemaison.sync

import android.app.Activity
import io.github.wael3rd.arabemaison.domain.sync.CloudUser
import kotlinx.coroutines.flow.StateFlow

/** Connexion Firebase vue par le moteur de synchro (Firebase Auth en vrai, une fausse dans les tests). */
interface AuthPort {
    /** Utilisateur connecté, null sinon. Change à chaque connexion ou déconnexion. */
    val user: StateFlow<CloudUser?>
    suspend fun signInWithGoogleIdToken(idToken: String): CloudUser
    /** Revérifie l'identité de l'utilisateur connecté (lève une exception si ça échoue). */
    suspend fun reauthenticateWithGoogleIdToken(idToken: String)
    suspend fun signOut()
}

/** Le jeton d'identité Google choisi par le parent (Credential Manager), null s'il annule. */
interface GoogleIdTokenSource {
    suspend fun idToken(activity: Activity): String?
    /** Oublie le compte choisi (déconnexion). */
    suspend fun clear()
}

/** Signaux du système qui déclenchent une synchro : premier plan, arrière-plan, réseau. */
interface SyncSignals {
    fun isOnline(): Boolean
    fun isForeground(): Boolean
    fun start(onForeground: () -> Unit, onBackground: () -> Unit, onOnline: () -> Unit)
}

/** Réglages du compte pour cette version de l'appli (BuildConfig). */
data class SyncConfig(
    /** La connexion Google est utilisable (identifiant client web présent, ou émulateur). */
    val configured: Boolean,
    /** Hôte de l'émulateur Firebase, vide en production. */
    val emulatorHost: String = "",
) {
    val usesEmulator get() = emulatorHost.isNotEmpty()
}
