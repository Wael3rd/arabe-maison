package io.github.wael3rd.arabemaison.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.wael3rd.arabemaison.audio.Speaker
import io.github.wael3rd.arabemaison.content.ContentRepository
import io.github.wael3rd.arabemaison.data.DiagnosticsLog
import io.github.wael3rd.arabemaison.data.ProgressRepository
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.sync.AccountService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.security.MessageDigest

/** sha256 hexadécimal de « ar: » + code, comme js/parent.js. */
fun pinHash(code: String): String =
    MessageDigest.getInstance("SHA-256").digest(("ar:" + code).toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

enum class PinMode { VERIFY, CREATE }

/** Demande du code parent en cours. [onCancel] : appelé si on abandonne (le code oublié remet l'ancien code). */
class PinRequest(val mode: PinMode, val onOk: () -> Unit, val onCancel: (() -> Unit)? = null)

enum class BootState { LOADING, READY, ERROR }

/** Une célébration à l'écran (défi validé, étape finie). */
data class Celebration(val title: String, val xp: Int)

/**
 * Tout ce dont les écrans ont besoin, sans Hilt : l'appli le fabrique dans un ViewModel, les tests à la main.
 * Les écrans parlent aux interfaces (dépôt, contenu, compte, voix), jamais aux implémentations.
 */
class AppController(
    val repo: ProgressRepository,
    val contentRepo: ContentRepository,
    val account: AccountService,
    val speaker: Speaker,
    val clock: AppClock,
    val log: DiagnosticsLog,
    val scope: CoroutineScope,
) {
    val state get() = repo.state
    val content get() = contentRepo.content

    var boot by mutableStateOf(BootState.LOADING); private set
    var bootError by mutableStateOf<String?>(null); private set
    var pinRequest by mutableStateOf<PinRequest?>(null)
    var message by mutableStateOf<String?>(null); private set
    private var messageSeq = 0
    var celebration by mutableStateOf<Celebration?>(null)

    /** Démarrage : dépôt, contenu embarqué, compte ; la version en ligne du contenu arrive ensuite en arrière-plan. */
    fun start() {
        boot = BootState.LOADING
        scope.launch {
            try {
                repo.load()
                contentRepo.load()
                if (contentRepo.content.value == null) error("Le cours est introuvable.")
                account.start()
                boot = BootState.READY
                launch { runCatching { contentRepo.refresh() }.onFailure { log.add("warn", "Mise à jour du cours : ${it.message}") } }
            } catch (e: Exception) {
                log.add("error", "Démarrage : ${e.message}")
                bootError = e.message ?: "Erreur inconnue"
                boot = BootState.ERROR
            }
        }
    }

    fun launch(block: suspend () -> Unit) { scope.launch { block() } }

    fun toast(msg: String) { message = msg; val seq = ++messageSeq; scope.launch { kotlinx.coroutines.delay(2600); if (seq == messageSeq) message = null } }

    fun today() = clock.today()

    // ---------- code parent ----------
    fun requirePin(onOk: () -> Unit) {
        pinRequest = PinRequest(if (state.value.pinHash == null) PinMode.CREATE else PinMode.VERIFY, onOk)
    }

    /** Changer le code : on vérifie l'ancien, puis on en crée un nouveau (l'ancien reste valable tant que le nouveau n'est pas enregistré). */
    fun changePin(onDone: () -> Unit) {
        val after = { pinRequest = PinRequest(PinMode.CREATE, onDone) }
        if (state.value.pinHash == null) after() else pinRequest = PinRequest(PinMode.VERIFY, after)
    }

    fun checkPin(code: String): Boolean = pinHash(code.trim()) == state.value.pinHash

    /** Enregistre un nouveau code. Renvoie un message d'erreur, ou null si c'est bon. */
    suspend fun createPin(code: String, confirm: String): String? {
        val c = code.trim()
        if (c.length < 4 || !c.all { it.isDigit() }) return "Au moins 4 chiffres"
        if (c != confirm.trim()) return "Les deux codes sont différents"
        repo.setPinHash(pinHash(c))
        return null
    }

    // ---------- profils ----------
    fun update(id: String, f: (Profile) -> Profile) { scope.launch { repo.updateProfile(id, f) } }

    /** Série et cœurs : écrit seulement si quelque chose a changé (gel consommé, cœur revenu). */
    suspend fun normalize(p: Profile) {
        val now = clock.now()
        val (afterStreak, _) = ProfileOps.streak(p, clock.today())
        val (afterHearts, _) = ProfileOps.hearts(afterStreak, now)
        if (afterHearts != p) repo.updateProfile(p.id) { cur ->
            val (a, _) = ProfileOps.streak(cur, clock.today())
            ProfileOps.hearts(a, now).first
        }
    }
}

val LocalApp = staticCompositionLocalOf<AppController> { error("AppController absent") }
