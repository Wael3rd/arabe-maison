package io.github.wael3rd.arabemaison.audio

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airbnb.lottie.LottieCompositionFactory
import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.R
import io.github.wael3rd.arabemaison.domain.AppClock
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class AudioAndAnimationsTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun lesTroisAnimationsLottieSeLisent() {
        for ((name, res) in listOf("confetti" to R.raw.confetti, "star" to R.raw.star, "flame" to R.raw.flame)) {
            val r = LottieCompositionFactory.fromRawResSync(ctx, res)
            assertThat(r.exception).isNull()
            val c = r.value
            assertThat(c).isNotNull()
            assertThat(c!!.layers).isNotEmpty()
            assertThat(c.duration).isGreaterThan(0f)
            println("lottie $name : ${c.layers.size} calques, ${c.duration} ms")
        }
    }

    @Test fun lesSonsSontNonVidesEtBornes() {
        for (tones in listOf(SfxSynth.OK, SfxSynth.BAD, SfxSynth.TAP, SfxSynth.WIN)) {
            val pcm = SfxSynth.render(tones)
            assertThat(pcm.size).isGreaterThan(SfxSynth.SAMPLE_RATE / 20)
            assertThat(pcm.any { it.toInt() != 0 }).isTrue()
            assertThat(pcm.maxOf { kotlin.math.abs(it.toInt()) }).isLessThan(Short.MAX_VALUE.toInt())
        }
    }

    @Test fun laPauseDureQuinzeMinutes() {
        val clock = object : AppClock { var t = 1000L; override fun now() = t; override fun zone(): ZoneId = ZoneId.of("UTC") }
        val p = AudioPause(clock)
        assertThat(p.isPaused(AudioKind.MIC)).isFalse()
        p.pause(AudioKind.MIC)
        assertThat(p.isPaused(AudioKind.MIC)).isTrue()
        assertThat(p.isPaused(AudioKind.LISTEN)).isFalse()
        clock.t += 15 * 60_000L - 1
        assertThat(p.isPaused(AudioKind.MIC)).isTrue()
        clock.t += 2
        assertThat(p.isPaused(AudioKind.MIC)).isFalse()
    }

    @Test fun lesMessagesDeMicroDeLaPwa() {
        assertThat(SpeechMessages.forCode("no-speech")).contains("rien entendu")
        assertThat(SpeechMessages.forCode("zzz")).isEqualTo("Micro indisponible (zzz).")
    }
}
