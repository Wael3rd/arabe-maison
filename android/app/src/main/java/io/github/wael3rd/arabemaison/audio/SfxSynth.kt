package io.github.wael3rd.arabemaison.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.exp
import kotlin.math.sin

/** Petits sons synthétisés, portage de `sfx` dans js/util.js (aucun fichier son). */
object SfxSynth {
    const val SAMPLE_RATE = 22050

    enum class Wave { SINE, TRIANGLE, SQUARE }
    data class Tone(val freq: Double, val start: Double, val dur: Double, val wave: Wave = Wave.SINE, val vol: Double = 0.18)

    val OK = listOf(Tone(660.0, 0.0, 0.12, Wave.TRIANGLE), Tone(990.0, 0.09, 0.22, Wave.TRIANGLE))
    val BAD = listOf(Tone(220.0, 0.0, 0.18, Wave.SQUARE, 0.07), Tone(170.0, 0.12, 0.25, Wave.SQUARE, 0.07))
    val TAP = listOf(Tone(520.0, 0.0, 0.05, Wave.SINE, 0.06))
    val WIN = listOf(523.0, 659.0, 784.0, 1046.0).mapIndexed { i, f -> Tone(f, i * 0.12, 0.3, Wave.TRIANGLE, 0.16) }

    /** Mélange les notes en PCM 16 bits mono. Enveloppe comme la PWA : montée en 20 ms puis descente exponentielle. */
    fun render(tones: List<Tone>): ShortArray {
        val end = tones.maxOf { it.start + it.dur + 0.05 }
        val out = FloatArray((end * SAMPLE_RATE).toInt() + 1)
        for (t in tones) {
            val from = (t.start * SAMPLE_RATE).toInt()
            val n = (t.dur * SAMPLE_RATE).toInt()
            for (i in 0 until n) {
                val x = i.toDouble() / SAMPLE_RATE
                val env = if (x < 0.02) 0.0001 * exp(ln(t.vol / 0.0001) * x / 0.02) // montée
                else t.vol * exp(ln(0.0001 / t.vol) * (x - 0.02) / (t.dur - 0.02).coerceAtLeast(0.001)) // descente
                val ph = (t.freq * (i.toDouble() / SAMPLE_RATE)) % 1.0
                val w = when (t.wave) {
                    Wave.SINE -> sin(2 * PI * ph)
                    Wave.TRIANGLE -> 4 * abs(ph - floor(ph + 0.5)) - 1
                    Wave.SQUARE -> if (ph < 0.5) 1.0 else -1.0
                }
                if (from + i < out.size) out[from + i] += (w * env).toFloat()
            }
        }
        return ShortArray(out.size) { (out[it].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort() }
    }
}
