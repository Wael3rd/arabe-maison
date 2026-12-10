package io.github.wael3rd.arabemaison.di

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.wael3rd.arabemaison.BuildConfig
import io.github.wael3rd.arabemaison.data.DiagnosticsLog
import io.github.wael3rd.arabemaison.data.ProgressRepository
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.sync.CloudGateway
import io.github.wael3rd.arabemaison.sync.AccountService
import io.github.wael3rd.arabemaison.sync.AndroidSyncSignals
import io.github.wael3rd.arabemaison.sync.AuthPort
import io.github.wael3rd.arabemaison.sync.CredentialManagerTokenSource
import io.github.wael3rd.arabemaison.sync.EmulatorTokenSource
import io.github.wael3rd.arabemaison.sync.FirebaseAuthPort
import io.github.wael3rd.arabemaison.sync.FirebaseSetup
import io.github.wael3rd.arabemaison.sync.FirestoreCloudGateway
import io.github.wael3rd.arabemaison.sync.GoogleIdTokenSource
import io.github.wael3rd.arabemaison.sync.SyncEngine
import io.github.wael3rd.arabemaison.sync.SyncSignals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

/** Compte famille : Firebase (initialisé à la main, voir FirebaseSetup) et moteur de synchro. */
@Module
@InstallIn(SingletonComponent::class)
object SyncModule {
    @Provides @Singleton
    fun firebaseApp(@ApplicationContext context: Context): FirebaseApp = FirebaseSetup.app(context)

    @Provides @Singleton
    fun gateway(app: FirebaseApp): CloudGateway = FirestoreCloudGateway(FirebaseFirestore.getInstance(app))

    @Provides @Singleton
    fun auth(app: FirebaseApp): AuthPort = FirebaseAuthPort(FirebaseAuth.getInstance(app))

    @Provides @Singleton
    fun tokens(@ApplicationContext context: Context): GoogleIdTokenSource =
        if (FirebaseSetup.config.usesEmulator) EmulatorTokenSource()
        else CredentialManagerTokenSource(context, BuildConfig.GOOGLE_WEB_CLIENT_ID)

    @Provides @Singleton
    fun signals(@ApplicationContext context: Context): SyncSignals = AndroidSyncSignals(context)

    @Provides @Singleton
    fun engine(
        repo: ProgressRepository,
        gateway: CloudGateway,
        auth: AuthPort,
        tokens: GoogleIdTokenSource,
        signals: SyncSignals,
        clock: AppClock,
        log: DiagnosticsLog,
    ): SyncEngine = SyncEngine(
        repo, gateway, auth, tokens, signals, FirebaseSetup.config, clock,
        CoroutineScope(SupervisorJob() + Dispatchers.Default),
        log = { log.add("warn", "compte : $it") },
    )

    @Provides @Singleton
    fun account(engine: SyncEngine): AccountService = engine
}
