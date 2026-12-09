package io.github.wael3rd.arabemaison.di.stub

import android.app.Activity
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.wael3rd.arabemaison.sync.AccountService
import io.github.wael3rd.arabemaison.sync.SignInResult
import io.github.wael3rd.arabemaison.sync.SignOutResult
import io.github.wael3rd.arabemaison.sync.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Singleton

/** PROVISOIRE : pas de compte (worker synchro supprime ce fichier). */
@Module
@InstallIn(SingletonComponent::class)
object StubSyncModule {
    @Provides @Singleton
    fun account(): AccountService = object : AccountService {
        override val status: StateFlow<SyncStatus> = MutableStateFlow(SyncStatus())
        override val configured = false
        override fun start() {}
        override suspend fun signIn(activity: Activity) = SignInResult.Failed("Compte pas encore branché")
        override suspend fun syncNow() = status.value
        override suspend fun signOut(force: Boolean) = SignOutResult.Done
        override suspend fun setAsideLocalProfilesForNewAccount() {}
        override suspend fun reauthenticate(activity: Activity) = false
    }
}
