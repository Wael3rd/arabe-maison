package io.github.wael3rd.arabemaison.di.stub

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.wael3rd.arabemaison.audio.Feedback
import io.github.wael3rd.arabemaison.audio.Speaker
import io.github.wael3rd.arabemaison.audio.VoiceInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Singleton

/** PROVISOIRE : muet (worker leçon supprime ce fichier). */
@Module
@InstallIn(SingletonComponent::class)
object StubAudioModule {
    @Provides @Singleton
    fun speaker(): Speaker = object : Speaker {
        override val ready: StateFlow<Boolean> = MutableStateFlow(false)
        override fun voices() = emptyList<VoiceInfo>()
        override fun speak(text: String, slow: Boolean, onRange: ((IntRange) -> Unit)?, onDone: (() -> Unit)?) { onDone?.invoke() }
        override fun stop() {}
    }
    @Provides @Singleton
    fun feedback(): Feedback = object : Feedback { override fun tap() {}; override fun ok() {}; override fun bad() {}; override fun win() {} }
}
