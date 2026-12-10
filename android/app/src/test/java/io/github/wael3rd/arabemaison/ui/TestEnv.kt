package io.github.wael3rd.arabemaison.ui

import android.app.Activity
import io.github.wael3rd.arabemaison.audio.Speaker
import io.github.wael3rd.arabemaison.audio.VoiceInfo
import io.github.wael3rd.arabemaison.content.Content
import io.github.wael3rd.arabemaison.content.ContentRepository
import io.github.wael3rd.arabemaison.data.DiagnosticsLog
import io.github.wael3rd.arabemaison.data.InMemoryProgressRepository
import io.github.wael3rd.arabemaison.data.LogEntry
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.sync.AccountService
import io.github.wael3rd.arabemaison.sync.SignInResult
import io.github.wael3rd.arabemaison.sync.SignOutResult
import io.github.wael3rd.arabemaison.sync.SyncStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Horloge fixe : jeudi 10 décembre 2026, 10 h UTC. */
class FixedClock(var at: Long = LocalDate.of(2026, 12, 10).atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()) : AppClock {
    override fun now() = at
    override fun zone(): ZoneId = ZoneOffset.UTC
}

class FakeContentRepo(var broken: Boolean = false) : ContentRepository {
    private val flow = MutableStateFlow<Content?>(null)
    override val content: StateFlow<Content?> = flow
    override suspend fun load() {
        if (broken) error("réseau et copie embarquée absents")
        // Contenu réel : la copie embarquée dans les assets (le test tourne depuis android/app).
        val text = File("src/main/assets/content.json").readText()
        flow.value = Json { ignoreUnknownKeys = true }.decodeFromString(Content.serializer(), text)
    }
    override suspend fun refresh() = false
}

class FakeAccount(override val configured: Boolean = false) : AccountService {
    override val status: MutableStateFlow<SyncStatus> = MutableStateFlow(SyncStatus())
    /** Réponse de signOut(force = false). */
    var signOutResult: SignOutResult = SignOutResult.Done
    var setAsideCalls = 0
    override fun start() {}
    override suspend fun signIn(activity: Activity) = SignInResult.Cancelled
    override suspend fun syncNow() = status.value
    override suspend fun signOut(force: Boolean) = if (force) SignOutResult.Done else signOutResult
    override suspend fun setAsideLocalProfilesForNewAccount() { setAsideCalls++ }
    override suspend fun reauthenticate(activity: Activity) = false
}

class FakeSpeaker : Speaker {
    val spoken = mutableListOf<String>()
    override val ready: StateFlow<Boolean> = MutableStateFlow(true)
    override fun voices() = emptyList<VoiceInfo>()
    override fun speak(text: String, slow: Boolean, onRange: ((IntRange) -> Unit)?, onDone: (() -> Unit)?) { spoken += text; onDone?.invoke() }
    override fun stop() {}
}

class FakeLog : DiagnosticsLog {
    private val list = MutableStateFlow<List<LogEntry>>(emptyList())
    override fun add(level: String, message: String) { list.value = listOf(LogEntry(0, level, message)) + list.value }
    override fun recent() = list
    override suspend fun exportText() = list.value.joinToString("\n") { "${it.level} ${it.message}" }
}

class TestEnv(
    val clock: FixedClock = FixedClock(),
    configured: Boolean = false,
    val repo: InMemoryProgressRepository = InMemoryProgressRepository(clock, "dtest"),
) {
    val contentRepo = FakeContentRepo()
    val account = FakeAccount(configured)
    val speaker = FakeSpeaker()
    val log = FakeLog()
    val app = AppController(repo, contentRepo, account, speaker, clock, log, CoroutineScope(SupervisorJob() + Dispatchers.Main))
    suspend fun load() { repo.load(); contentRepo.load() }
}
