package io.github.wael3rd.arabemaison.sync

import android.app.Activity
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import io.github.wael3rd.arabemaison.data.ProgressRepository
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.model.AppState
import io.github.wael3rd.arabemaison.domain.sync.CloudGateway
import io.github.wael3rd.arabemaison.domain.sync.CloudUser
import io.github.wael3rd.arabemaison.domain.sync.SyncCore
import io.github.wael3rd.arabemaison.domain.sync.SyncOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/**
 * Le compte famille : connexion Google, synchro avec Firestore (SyncCore), déclencheurs comme la PWA
 * (js/cloud.js) :
 *  - changement local -> envoi groupé [pushDelayMs] plus tard ;
 *  - retour au premier plan -> synchro ; départ en arrière-plan -> synchro si un envoi attend ;
 *  - retour du réseau -> synchro ; toutes les 5 minutes au premier plan ;
 *  - écoute en direct du compte (autres appareils) -> synchro [liveDelayMs] plus tard.
 * Une seule passe à la fois ; une demande pendant une passe la fait rejouer une fois à la fin.
 *
 * Zéro perte : rien n'est effacé de l'appareil sans copie de sauvegarde, et pas sans confirmation tant que
 * des progrès ne sont pas confirmés dans le compte.
 */
class SyncEngine(
    private val repo: ProgressRepository,
    private val gateway: CloudGateway,
    private val auth: AuthPort,
    private val tokens: GoogleIdTokenSource,
    private val signals: SyncSignals,
    private val config: SyncConfig,
    private val clock: AppClock,
    private val scope: CoroutineScope,
    private val log: (String) -> Unit = {},
    private val pushDelayMs: Long = 3_000,
    private val liveDelayMs: Long = 800,
    private val pollMs: Long = 5 * 60_000,
    private val passTimeoutMs: Long = 60_000,
) : AccountService {

    private val core = SyncCore(repo, gateway, log)
    private val _status = MutableStateFlow(SyncStatus(error = if (config.configured) null else NOT_CONFIGURED))
    override val status: StateFlow<SyncStatus> = _status.asStateFlow()
    override val configured: Boolean get() = config.configured

    private val lock = Any()
    private val passMutex = Mutex()
    private var running: Deferred<SyncStatus>? = null
    private var again = false
    /** Déconnexion ou mise de côté en cours : aucune nouvelle passe. */
    private var blocked = false
    private var started = false
    private var pushJob: Job? = null
    private var liveJob: Job? = null
    private var live: AutoCloseable? = null
    private var liveUid: String? = null

    override fun start() {
        synchronized(lock) { if (started) return; started = true }
        scope.launch { repo.state.collect { s -> _status.update { it.copy(pendingCount = pendingOf(s)) } } }
        scope.launch { auth.user.collect { onUser(it) } }
        scope.launch { repo.localChanges.collect { schedulePush() } }
        signals.start(
            onForeground = { scope.launch { syncNow() } },
            onBackground = { onBackground() },
            onOnline = { scope.launch { syncNow() } },
        )
        scope.launch {
            while (isActive) {
                delay(pollMs)
                if (signals.isForeground()) syncNow()
            }
        }
    }

    // ---------------- synchro ----------------

    override suspend fun syncNow(): SyncStatus {
        if (auth.user.value == null) {
            _status.update { it.copy(state = SyncState.OFF, user = null) }
            return _status.value
        }
        if (!signals.isOnline()) {
            _status.update { it.copy(state = SyncState.ERROR, error = OFFLINE) }
            return _status.value
        }
        val job = synchronized(lock) {
            if (blocked) return _status.value
            running?.let { again = true; return@synchronized it }
            scope.async(start = CoroutineStart.LAZY) { loop() }.also { running = it; it.start() }
        }
        return job.await()
    }

    private suspend fun loop(): SyncStatus {
        while (true) {
            val r = pass()
            val replay = synchronized(lock) {
                val replay = again && !blocked
                again = false
                if (!replay) running = null
                replay
            }
            if (!replay) return r
        }
    }

    private suspend fun pass(): SyncStatus = passMutex.withLock {
        val user = auth.user.value
        if (user == null) {
            _status.update { it.copy(state = SyncState.OFF, user = null) }
            return@withLock _status.value
        }
        _status.update { it.copy(state = SyncState.SYNCING, user = user) }
        try {
            when (val o = withTimeout(passTimeoutMs) { core.syncOnce(user) }) {
                is SyncOutcome.Done -> _status.update {
                    it.copy(state = SyncState.OK, error = null, lastSync = clock.now(), mismatchAccount = null)
                }
                is SyncOutcome.AccountMismatch -> _status.update {
                    it.copy(state = SyncState.ERROR, error = MISMATCH, mismatchAccount = o.localAccount)
                }
            }
        } catch (e: TimeoutCancellationException) {
            log("synchro : délai dépassé")
            _status.update { it.copy(state = SyncState.ERROR, error = TIMEOUT) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("synchro : ${e.javaClass.simpleName} ${e.message}")
            _status.update { it.copy(state = SyncState.ERROR, error = explain(e, signals.isOnline())) }
        }
        _status.update { it.copy(pendingCount = pendingOf(repo.state.value)) }
        _status.value
    }

    private fun schedulePush() {
        if (auth.user.value == null) return
        synchronized(lock) {
            pushJob?.cancel()
            pushJob = scope.launch { delay(pushDelayMs); syncNow() }
        }
    }

    private fun onBackground() {
        val waiting = synchronized(lock) {
            val w = pushJob?.isActive == true
            pushJob?.cancel(); pushJob = null
            w
        }
        if (waiting || pendingOf(repo.state.value) > 0) scope.launch { syncNow() }
    }

    // ---------------- compte ----------------

    private fun onUser(u: CloudUser?) {
        if (u == null) {
            stopLive()
            _status.update { it.copy(state = SyncState.OFF, user = null, mismatchAccount = null) }
            return
        }
        _status.update { it.copy(user = u) }
        if (synchronized(lock) { liveUid } != u.uid) startLive(u)
        scope.launch { syncNow() }
    }

    private fun startLive(u: CloudUser) = synchronized(lock) {
        stopLive()
        liveUid = u.uid
        live = runCatching { gateway.listen(u.uid) { kickLive() } }
            .onFailure { log("écoute en direct impossible : ${it.message}") }
            .getOrNull()
    }

    private fun kickLive() {
        synchronized(lock) {
            if (blocked) return
            liveJob?.cancel()
            liveJob = scope.launch { delay(liveDelayMs); syncNow() }
        }
    }

    private fun stopLive() = synchronized(lock) {
        runCatching { live?.close() }
        live = null
        liveUid = null
        liveJob?.cancel(); liveJob = null
    }

    override suspend fun signIn(activity: Activity): SignInResult {
        if (!config.configured) return SignInResult.Failed(NOT_CONFIGURED)
        start()
        val token = try {
            tokens.idToken(activity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("connexion Google : ${e.javaClass.simpleName} ${e.message}")
            return SignInResult.Failed(
                if (e is IllegalStateException) e.message ?: "La connexion Google a échoué."
                else "La connexion Google a échoué (${e.message}).",
            )
        } ?: return SignInResult.Cancelled
        return try {
            auth.signInWithGoogleIdToken(token)
            SignInResult.Ok
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("connexion Firebase : ${e.message}")
            val online = signals.isOnline()
            SignInResult.Failed(if (e is FirebaseNetworkException || !online) OFFLINE else "La connexion au compte a échoué (${e.message}).")
        }
    }

    override suspend fun reauthenticate(activity: Activity): Boolean {
        if (!config.configured || auth.user.value == null) return false
        val token = try { tokens.idToken(activity) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            ?: return false
        return try {
            auth.reauthenticateWithGoogleIdToken(token)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("revérification Google : ${e.message}")
            false
        }
    }

    override suspend fun signOut(force: Boolean): SignOutResult {
        // 1. Envoyer d'abord ce qui peut l'être.
        if (auth.user.value != null) syncNow()
        var refused: SignOutResult? = null
        exclusive {
            // 2. Des progrès ne sont pas partis : rien n'est effacé sans l'accord du parent.
            val s = repo.syncSnapshot()
            val unsent = s.profiles.filter { it.id in s.dirtyIds }
            if (!force && (unsent.isNotEmpty() || s.goneDirty)) {
                refused = SignOutResult.NeedsConfirmation(unsent.map { it.name } + if (s.goneDirty) listOf(GONE_UNSENT) else emptyList())
                return@exclusive
            }
            // 3. Copie de sauvegarde, les profils quittent l'appareil (ils restent dans le compte), puis déconnexion.
            stopLive()
            if (auth.user.value != null || s.accountUid != null) repo.clearProfilesAfterBackup("déconnexion")
            runCatching { auth.signOut() }.onFailure { log("déconnexion Firebase : ${it.message}") }
            runCatching { tokens.clear() }.onFailure { log("oubli du compte Google : ${it.message}") }
        }
        refused?.let { return it }
        _status.value = SyncStatus(
            state = SyncState.OFF,
            error = if (config.configured) null else NOT_CONFIGURED,
            pendingCount = pendingOf(repo.state.value),
        )
        return SignOutResult.Done
    }

    override suspend fun setAsideLocalProfilesForNewAccount() {
        if (auth.user.value == null) return // seulement face à un autre compte connecté
        exclusive { repo.clearProfilesAfterBackup("profils d’un autre compte mis de côté") }
        _status.update { it.copy(mismatchAccount = null, error = null) }
        syncNow()
    }

    /** Aucune passe ne tourne ni ne démarre pendant [block]. */
    private suspend fun exclusive(block: suspend () -> Unit) {
        synchronized(lock) { blocked = true; pushJob?.cancel(); pushJob = null }
        try {
            passMutex.withLock { block() }
        } finally {
            synchronized(lock) { blocked = false; again = false }
        }
    }

    private fun pendingOf(s: AppState): Int = s.dirtyIds.count { id -> s.profiles.any { it.id == id } }

    companion object {
        const val NOT_CONFIGURED = "La connexion Google n’est pas encore activée dans cette version de l’appli."
        const val OFFLINE = "Pas de connexion pour l’instant."
        const val TIMEOUT = "Le compte ne répond pas (connexion trop lente ?). Les progrès restent sur cet appareil."
        /** Dans la liste de la déconnexion : une suppression de profil pas encore écrite dans le compte. */
        const val GONE_UNSENT = "la suppression d’un profil (pas encore écrite dans le compte)"
        const val MISMATCH ="Les profils de cet appareil appartiennent à un autre compte famille. Rien n’a été mélangé : " +
            "reconnecte l’autre compte, ou mets ces profils de côté (une copie de sauvegarde est gardée)."

        /** Erreur en français, comme explain() de js/cloud.js. */
        fun explain(e: Throwable, online: Boolean): String {
            val fe = e as? FirebaseFirestoreException ?: e.cause as? FirebaseFirestoreException
            if (fe != null) when (fe.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> return "Accès refusé par la base (règles Firestore à vérifier)."
                FirebaseFirestoreException.Code.UNAVAILABLE -> return OFFLINE
                FirebaseFirestoreException.Code.UNAUTHENTICATED -> return "La connexion au compte a expiré : reconnecte-toi."
                else -> {}
            }
            if (e is FirebaseNetworkException || !online) return OFFLINE
            return e.message ?: e.toString()
        }
    }
}
