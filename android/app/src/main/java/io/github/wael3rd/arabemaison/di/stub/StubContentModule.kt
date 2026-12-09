package io.github.wael3rd.arabemaison.di.stub

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.wael3rd.arabemaison.content.Content
import io.github.wael3rd.arabemaison.content.ContentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Singleton

/** PROVISOIRE : contenu embarqué seulement (worker moteur supprime ce fichier et fournit le vrai dépôt). */
@Module
@InstallIn(SingletonComponent::class)
object StubContentModule {
    @Provides @Singleton
    fun content(@ApplicationContext ctx: Context): ContentRepository = object : ContentRepository {
        private val flow = MutableStateFlow<Content?>(null)
        override val content: StateFlow<Content?> = flow
        override suspend fun load() {
            if (flow.value != null) return
            flow.value = withContext(Dispatchers.IO) {
                val text = ctx.assets.open("content.json").bufferedReader().use { it.readText() }
                Json { ignoreUnknownKeys = true }.decodeFromString(Content.serializer(), text)
            }
        }
        override suspend fun refresh() = false
    }
}
