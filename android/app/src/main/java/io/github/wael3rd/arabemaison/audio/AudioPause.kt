package io.github.wael3rd.arabemaison.audio

import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.engine.Exercise
import javax.inject.Inject
import javax.inject.Singleton

/** Ce qu'on met en pause : parler (micro) ou écouter (exercices d'écoute). */
enum class AudioKind { MIC, LISTEN }

/**
 * « Je ne peux pas parler / écouter maintenant » : le type est en pause 15 minutes (js/engine.js X._micOff).
 * Singleton : la pause survit d'une leçon à l'autre.
 */
@Singleton
class AudioPause @Inject constructor(private val clock: AppClock) {
    private val until = HashMap<AudioKind, Long>()

    @Synchronized
    fun pause(kind: AudioKind, ms: Long = PAUSE_MS) { until[kind] = clock.now() + ms }

    @Synchronized
    fun isPaused(kind: AudioKind): Boolean = (until[kind] ?: 0L) > clock.now()

    @Synchronized
    fun clear() = until.clear()

    /** Pendant la pause d'écoute, une écoute devient sa version lue. */
    fun adapt(ex: Exercise): Exercise {
        if (!isPaused(AudioKind.LISTEN)) return ex
        return when {
            ex is Exercise.Listen -> Exercise.PickAr(ex.w, ex.opts, pic = false)
            ex is Exercise.BuildAr && ex.listen -> ex.copy(listen = false)
            else -> ex
        }
    }

    fun adaptAll(list: List<Exercise>): List<Exercise> = list.map(::adapt)

    companion object { const val PAUSE_MS = 15 * 60_000L }
}

/** Les exercices d'écoute (ceux qu'on ne peut pas faire sans son). */
fun Exercise.needsListening(): Boolean = this is Exercise.Listen || (this is Exercise.BuildAr && listen)
