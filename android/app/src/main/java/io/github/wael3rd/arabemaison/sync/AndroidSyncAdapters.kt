package io.github.wael3rd.arabemaison.sync

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import io.github.wael3rd.arabemaison.domain.sync.CloudUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/** Firebase Auth : connexion par le jeton Google, état de connexion en direct. */
class FirebaseAuthPort(private val auth: FirebaseAuth) : AuthPort {
    private val _user = MutableStateFlow(auth.currentUser?.toCloud())
    override val user: StateFlow<CloudUser?> = _user.asStateFlow()

    init {
        auth.addAuthStateListener { _user.value = it.currentUser?.toCloud() }
    }

    override suspend fun signInWithGoogleIdToken(idToken: String): CloudUser {
        val res = auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        val u = res.user?.toCloud() ?: error("Connexion Google sans utilisateur")
        _user.value = u
        return u
    }

    override suspend fun reauthenticateWithGoogleIdToken(idToken: String) {
        val u = auth.currentUser ?: error("Personne n’est connecté")
        u.reauthenticate(GoogleAuthProvider.getCredential(idToken, null)).await()
    }

    override suspend fun signOut() {
        auth.signOut()
        _user.value = null
    }

    private fun FirebaseUser.toCloud() = CloudUser(uid, email.orEmpty(), displayName.orEmpty())
}

/** Choix du compte Google par Credential Manager (GetGoogleIdOption avec l'identifiant client web). */
class CredentialManagerTokenSource(
    private val context: Context,
    private val webClientId: String,
) : GoogleIdTokenSource {
    override suspend fun idToken(activity: Activity): String? {
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = try {
            CredentialManager.create(activity).getCredential(activity, request)
        } catch (e: GetCredentialCancellationException) {
            return null
        } catch (e: NoCredentialException) {
            throw IllegalStateException("Aucun compte Google sur cet appareil : ajoute-en un dans les réglages d’Android.", e)
        }
        val c = result.credential
        if (c is CustomCredential && c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return GoogleIdTokenCredential.createFrom(c.data).idToken
        }
        throw IllegalStateException("Réponse inattendue de Google (${c.type})")
    }

    override suspend fun clear() {
        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    }
}

/**
 * Connexion de test sur l'émulateur Firebase Auth : un identifiant Google factice, que seul l'émulateur
 * accepte. Jamais utilisé sans -Parabe.emulatorHost (projet demo-arabe-maison).
 */
class EmulatorTokenSource(
    private val sub: String = "parent-emulateur",
    private val email: String = "parent.emulateur@example.com",
) : GoogleIdTokenSource {
    override suspend fun idToken(activity: Activity): String = fakeGoogleIdToken(sub, email)
    override suspend fun clear() {}

    companion object {
        fun fakeGoogleIdToken(sub: String, email: String) =
            "{\"sub\":\"$sub\",\"email\":\"$email\",\"email_verified\":true}"
    }
}

/** Premier plan / arrière-plan (ProcessLifecycleOwner) et retour du réseau (ConnectivityManager). */
class AndroidSyncSignals(context: Context) : SyncSignals {
    private val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)
    @Volatile private var foreground = false

    override fun isOnline(): Boolean = runCatching {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true) // dans le doute, on essaie : l'échec sera expliqué

    override fun isForeground(): Boolean = foreground

    override fun start(onForeground: () -> Unit, onBackground: () -> Unit, onOnline: () -> Unit) {
        Handler(Looper.getMainLooper()).post {
            ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) { foreground = true; onForeground() }
                override fun onStop(owner: LifecycleOwner) { foreground = false; onBackground() }
            })
        }
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = onOnline()
            })
        }
    }
}
