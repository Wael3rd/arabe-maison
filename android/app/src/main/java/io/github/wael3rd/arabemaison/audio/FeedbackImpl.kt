package io.github.wael3rd.arabemaison.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.wael3rd.arabemaison.data.ProgressRepository
import javax.inject.Inject
import javax.inject.Singleton

/** Sons (AudioTrack) et vibrations courtes, selon Settings.sounds et Settings.haptics. */
@Singleton
class FeedbackImpl @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val repo: ProgressRepository,
) : Feedback {
    private val vibrator: Vibrator? by lazy {
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            else @Suppress("DEPRECATION") ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }.getOrNull()
    }
    private val pcm = HashMap<String, ShortArray>()

    override fun tap() { sound("tap", SfxSynth.TAP); buzz(longArrayOf(0, 12)) }
    override fun ok() { sound("ok", SfxSynth.OK); buzz(longArrayOf(0, 20, 40, 30)) }
    override fun bad() { sound("bad", SfxSynth.BAD); buzz(longArrayOf(0, 60, 50, 60)) }
    override fun win() { sound("win", SfxSynth.WIN); buzz(longArrayOf(0, 30, 60, 30, 60, 30, 60, 90)) }

    private fun sound(name: String, tones: List<SfxSynth.Tone>) {
        if (!repo.state.value.settings.sounds) return
        runCatching {
            val data = pcm.getOrPut(name) { SfxSynth.render(tones) }
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(SfxSynth.SAMPLE_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(data.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(data, 0, data.size)
            track.setNotificationMarkerPosition(data.size - 1)
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack) { runCatching { t.release() } }
                override fun onPeriodicNotification(t: AudioTrack) {}
            })
            track.play()
        }
    }

    private fun buzz(pattern: LongArray) {
        if (!repo.state.value.settings.haptics) return
        runCatching {
            val v = vibrator ?: return
            if (!v.hasVibrator()) return
            if (pattern.size == 2) v.vibrate(VibrationEffect.createOneShot(pattern[1], VibrationEffect.DEFAULT_AMPLITUDE))
            else v.vibrate(VibrationEffect.createWaveform(pattern, -1))
        }
    }
}
