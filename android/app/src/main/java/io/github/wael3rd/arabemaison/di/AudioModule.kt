package io.github.wael3rd.arabemaison.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.wael3rd.arabemaison.audio.AndroidSpeechInput
import io.github.wael3rd.arabemaison.audio.ClipSpeaker
import io.github.wael3rd.arabemaison.audio.Feedback
import io.github.wael3rd.arabemaison.audio.FeedbackImpl
import io.github.wael3rd.arabemaison.audio.Speaker
import io.github.wael3rd.arabemaison.audio.SpeechInput
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AudioModule {
    @Binds @Singleton abstract fun speaker(impl: ClipSpeaker): Speaker
    @Binds @Singleton abstract fun feedback(impl: FeedbackImpl): Feedback
    @Binds @Singleton abstract fun speechInput(impl: AndroidSpeechInput): SpeechInput
}
