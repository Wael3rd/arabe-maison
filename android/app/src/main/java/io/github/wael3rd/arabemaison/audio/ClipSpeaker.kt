package io.github.wael3rd.arabemaison.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.wael3rd.arabemaison.content.Content
import io.github.wael3rd.arabemaison.domain.text.ArabicText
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

        /** [dir] : « tn » (tunisien, Lahajati) ou « ar » (arabe littéraire, voix arabe de Google). */
        fun load(ctx: Context, dir: String = "tn"): TnClips =
            runCatching { parse(ctx.assets.open("audio/$dir/index.json").bufferedReader().use { it.readText() }) }.getOrDefault(EMPTY)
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
 * Karaoké d'un enregistrement (js/tts.js kara.attach, cas « durée connue ») : les mots se partagent la durée de
 * l'extrait selon leur longueur, et s'allument l'un après l'autre (jamais tout le texte d'un coup).
 */
object KaraokeTiming {
    /** Les mots de [text] (suites sans espace), en indices de caractères. */
    fun wordRanges(text: String): List<IntRange> = Regex("\\S+").findAll(text).map { it.range }.toList()

    /** Poids d'un mot (js/tts.js dur1) : 85 ms par lettre, plus 140 ms. */
    fun weight(word: String): Int = maxOf(1, ArabicText.normAr(word).length) * 85 + 140

    /** Moment (ms depuis le début de la lecture) où chaque mot s'allume, pour un extrait de [durationMs]. */
    fun schedule(text: String, durationMs: Long): List<Pair<Long, IntRange>> {
        val words = wordRanges(text)
        if (words.isEmpty()) return emptyList()
        val weights = words.map { weight(text.substring(it)) }
        val total = weights.sum().toDouble()
        val dur = if (durationMs > 0) durationMs.toDouble() else total
        var t = 0.0
        return words.mapIndexed { i, r -> (Math.round(t)).also { t += dur * weights[i] / total } to r }
    }
}

/**
 * Joue l'enregistrement (tunisien, ou arabe littéraire) quand il existe pour le texte demandé, sinon la synthèse
 * vocale de l'appareil.
 * Appelé depuis le thread principal, comme [TtsSpeaker].
 */
@Singleton
class ClipSpeaker @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val tts: TtsSpeaker,
) : Speaker {
    private val clips: TnClips by lazy { TnClips.load(ctx) }
    /** Arabe littéraire enregistré (mots, répliques, mots des phrases, lettres) : plus besoin de la voix de l'appareil. */
    private val arClips: TnClips by lazy { TnClips.load(ctx, "ar") }

    /** Chemin de l'extrait enregistré d'un texte (tunisien d'abord, puis arabe littéraire), ou null. */
    private fun assetFor(text: String): String? =
        clips.fileFor(text)?.let { "audio/tn/$it.mp3" } ?: arClips.fileFor(text)?.let { "audio/ar/$it.mp3" }
    private var player: MediaPlayer? = null
    private var done: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())
    private var ticks: List<Runnable> = emptyList()

    override val ready: StateFlow<Boolean> get() = tts.ready
    override fun voices(): List<VoiceInfo> = tts.voices()

    override fun speak(text: String, slow: Boolean, onRange: ((IntRange) -> Unit)?, onDone: (() -> Unit)?) {
        val file = assetFor(text)
        stopClip()
        if (file == null) { tts.speak(text, slow, onRange, onDone); return }
        tts.stop()
        val mp = MediaPlayer()
        try {
            ctx.assets.openFd(file).use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
            mp.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
            )
            mp.setOnPreparedListener { p ->
                if (p !== player) return@setOnPreparedListener
                val speed = if (slow && runCatching { p.playbackParams = p.playbackParams.setSpeed(SLOW_SPEED) }.isSuccess) SLOW_SPEED else 1f
                p.start()
                // Karaoké : mot après mot pendant l'extrait (au ralenti aussi), et non tout le texte d'un coup.
                if (onRange != null) karaoke(text, if (p.duration > 0) (p.duration / speed).toLong() else 0L, onRange)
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

    private fun karaoke(text: String, durationMs: Long, onRange: (IntRange) -> Unit) {
        cancelKaraoke()
        ticks = KaraokeTiming.schedule(text, durationMs).map { (at, r) -> Runnable { onRange(r) }.also { main.postDelayed(it, at) } }
    }

    private fun cancelKaraoke() { ticks.forEach(main::removeCallbacks); ticks = emptyList() }

    private fun finish() {
        cancelKaraoke()
        val d = done
        done = null
        player?.release(); player = null
        d?.invoke()
    }

    private fun stopClip() {
        cancelKaraoke()
        done = null
        player?.let { p -> runCatching { if (p.isPlaying) p.stop() }; p.release() }
        player = null
    }

    private companion object { const val SLOW_SPEED = 0.75f }
}
