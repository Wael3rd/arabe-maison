package io.github.wael3rd.arabemaison.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.wael3rd.arabemaison.content.Content
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Voix tunisiennes enregistrées (Lahajati : Farah pour Sarah, Badr pour Youssef), rangées dans
 * assets/audio/tn/<id>.mp3 avec un index : texte tunisien → fichier, et identifiant de réplique → texte.
 */
class TnClips(private val byText: Map<String, String>, val lines: Map<String, String>) {
    fun fileFor(text: String): String? = byText[text] ?: byText[text.trim()]
    val size: Int get() = byText.size

    companion object {
        val EMPTY = TnClips(emptyMap(), emptyMap())
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): TnClips = runCatching {
            val o = json.parseToJsonElement(text).jsonObject
            fun map(k: String) = (o[k] as? JsonObject)?.mapValues { it.value.jsonPrimitive.content }.orEmpty()
            TnClips(map("byText"), map("lines"))
        }.getOrDefault(EMPTY)

        fun load(ctx: Context): TnClips =
            runCatching { parse(ctx.assets.open("audio/tn/index.json").bufferedReader().use { it.readText() }) }.getOrDefault(EMPTY)
    }
}

/** Donne aux répliques sans tunisien en lettres arabes le texte des enregistrements (identifiant <unité>d<n>). */
fun Content.withTnLines(lines: Map<String, String>): Content {
    if (lines.isEmpty()) return this
    return copy(units = units.map { u ->
        u.copy(dialogue = u.dialogue.mapIndexed { i, l ->
            if (l.tn.isNotBlank()) l else lines["${u.id}d$i"]?.let { l.copy(tn = it) } ?: l
        })
    })
}

/**
 * Joue l'enregistrement tunisien quand il existe pour le texte demandé, sinon la synthèse vocale de l'appareil.
 * Appelé depuis le thread principal, comme [TtsSpeaker].
 */
@Singleton
class ClipSpeaker @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val tts: TtsSpeaker,
) : Speaker {
    private val clips: TnClips by lazy { TnClips.load(ctx) }
    private var player: MediaPlayer? = null
    private var done: (() -> Unit)? = null

    override val ready: StateFlow<Boolean> get() = tts.ready
    override fun voices(): List<VoiceInfo> = tts.voices()

    override fun speak(text: String, slow: Boolean, onRange: ((IntRange) -> Unit)?, onDone: (() -> Unit)?) {
        val file = clips.fileFor(text)
        stopClip()
        if (file == null) { tts.speak(text, slow, onRange, onDone); return }
        tts.stop()
        val mp = MediaPlayer()
        try {
            ctx.assets.openFd("audio/tn/$file.mp3").use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
            mp.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
            )
            mp.setOnPreparedListener { p ->
                if (p !== player) return@setOnPreparedListener
                if (slow) runCatching { p.playbackParams = p.playbackParams.setSpeed(0.75f) }
                onRange?.invoke(text.indices)
                p.start()
            }
            mp.setOnCompletionListener { p -> if (p === player) finish() }
            mp.setOnErrorListener { p, _, _ -> if (p === player) finish(); true }
            player = mp; done = onDone
            mp.prepareAsync()
        } catch (e: Exception) {
            mp.release(); player = null; done = null
            tts.speak(text, slow, onRange, onDone)
        }
    }

    override fun stop() { stopClip(); tts.stop() }

    private fun finish() {
        val d = done
        done = null
        player?.release(); player = null
        d?.invoke()
    }

    private fun stopClip() {
        done = null
        player?.let { p -> runCatching { if (p.isPlaying) p.stop() }; p.release() }
        player = null
    }
}
