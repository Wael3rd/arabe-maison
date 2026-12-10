package io.github.wael3rd.arabemaison.audio

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.wael3rd.arabemaison.data.ProgressRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Voix de l'appli : TextToSpeech d'Android en arabe. Les rappels arrivent sur le thread principal. */
@Singleton
class TtsSpeaker @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val repo: ProgressRepository,
) : Speaker {
    private val main = Handler(Looper.getMainLooper())
    private val _ready = MutableStateFlow(false)
    override val ready: StateFlow<Boolean> = _ready

    private class Req(val text: String, val slow: Boolean, val onRange: ((IntRange) -> Unit)?, val onDone: (() -> Unit)?)

    private val callbacks = ConcurrentHashMap<String, Req>()
    private var tts: TextToSpeech? = null
    private var pending: Req? = null
    private var counter = 0
    private var failed = false

    private fun engine(): TextToSpeech? {
        tts?.let { return it }
        if (failed) return null
        val t = TextToSpeech(ctx) { status -> main.post { onInit(status) } }
        t.setOnUtteranceProgressListener(listener)
        tts = t
        return t
    }

    private fun onInit(status: Int) {
        val t = tts ?: return
        if (status != TextToSpeech.SUCCESS) { fail(); return }
        var r = t.setLanguage(Locale("ar"))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) r = t.setLanguage(Locale.forLanguageTag("ar-SA"))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) { fail(); return }
        _ready.value = true
        pending?.also { pending = null; play(t, it) }
    }

    private fun fail() {
        failed = true
        _ready.value = false
        runCatching { tts?.shutdown() }
        tts = null
        pending?.also { pending = null; it.onDone?.invoke() }
    }

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {}
        override fun onDone(utteranceId: String?) { finish(utteranceId) }
        @Deprecated("Deprecated in Java") override fun onError(utteranceId: String?) { finish(utteranceId) }
        override fun onError(utteranceId: String?, errorCode: Int) { finish(utteranceId) }
        override fun onStop(utteranceId: String?, interrupted: Boolean) { utteranceId?.let { callbacks.remove(it) } }
        override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
            val req = utteranceId?.let { callbacks[it] } ?: return
            val cb = req.onRange ?: return
            main.post { cb(start..maxOf(start, end - 1)) }
        }
    }

    private fun finish(id: String?) {
        val req = id?.let { callbacks.remove(it) } ?: return
        req.onDone?.let { main.post(it) }
    }

    override fun voices(): List<VoiceInfo> = runCatching {
        engine()?.voices.orEmpty()
            .filter { it.locale.language == "ar" }
            .map { VoiceInfo(it.name, it.locale.toLanguageTag(), it.isNetworkConnectionRequired) }
            .sortedBy { it.name }
    }.getOrDefault(emptyList())

    override fun speak(text: String, slow: Boolean, onRange: ((IntRange) -> Unit)?, onDone: (() -> Unit)?) {
        if (text.isBlank()) { onDone?.invoke(); return }
        val req = Req(text, slow, onRange, onDone)
        val t = engine()
        when {
            t == null -> onDone?.invoke()
            !_ready.value -> pending = req
            else -> play(t, req)
        }
    }

    private fun play(t: TextToSpeech, req: Req) {
        val s = repo.state.value.settings
        if (s.voiceName.isNotEmpty()) t.voices?.firstOrNull { it.name == s.voiceName }?.let { t.voice = it }
        t.setSpeechRate(if (req.slow) s.slowRate else s.rate)
        val id = "u" + (++counter)
        callbacks.clear()
        callbacks[id] = req
        if (t.speak(req.text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) {
            callbacks.remove(id)
            req.onDone?.invoke()
        }
    }

    override fun stop() {
        pending = null
        callbacks.clear()
        runCatching { tts?.stop() }
    }
}
