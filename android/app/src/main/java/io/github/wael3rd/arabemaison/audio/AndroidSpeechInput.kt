package io.github.wael3rd.arabemaison.audio

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** SpeechRecognizer d'Android, en ar-SA, 5 résultats. Appelé depuis le thread principal. */
@Singleton
class AndroidSpeechInput @Inject constructor(
    @ApplicationContext private val ctx: Context,
) : SpeechInput {
    private var recognizer: SpeechRecognizer? = null

    override val available: Boolean get() = runCatching { SpeechRecognizer.isRecognitionAvailable(ctx) }.getOrDefault(false)

    override fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    override suspend fun listen(language: String): List<String> = withContext(Dispatchers.Main.immediate) {
        if (!hasPermission()) throw SpeechException("not-allowed")
        if (!available) throw SpeechException("audio-capture")
        stop()
        suspendCancellableCoroutine { cont ->
            val r = SpeechRecognizer.createSpeechRecognizer(ctx)
            recognizer = r
            r.setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    val alts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.filter { it.isNotBlank() }.orEmpty()
                    finish(cont, r) { cont.resume(alts) }
                }
                override fun onError(error: Int) = finish(cont, r) { cont.resumeWithException(SpeechException(codeOf(error))) }
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            cont.invokeOnCancellation { runCatching { r.destroy() }; if (recognizer === r) recognizer = null }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            r.startListening(intent)
        }
    }

    private fun <T> finish(cont: CancellableContinuation<T>, r: SpeechRecognizer, block: () -> Unit) {
        if (recognizer === r) recognizer = null
        runCatching { r.destroy() }
        if (cont.isActive) block()
    }

    override fun stop() { runCatching { recognizer?.stopListening() } }

    companion object {
        fun codeOf(error: Int): String = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "no-speech"
            SpeechRecognizer.ERROR_AUDIO -> "audio-capture"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "not-allowed"
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> "network"
            SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "aborted"
            else -> "erreur $error"
        }
    }
}
