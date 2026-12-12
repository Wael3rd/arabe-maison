package io.github.wael3rd.arabemaison.ui.lesson

import androidx.annotation.RawRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.airbnb.lottie.RenderMode
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import io.github.wael3rd.arabemaison.R
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion

/** Sarah la fennec (mascotte) et Youssef le hérisson. */
enum class Who { SARAH, YOUSSEF }

/** Les états animés d'un personnage (une animation Lottie par état). */
enum class CharState { REPOS, PARLE, CONTENT, FETE, ETONNE, TRISTE, REFLECHIT, SALUT, NIVEAU }

/** États en boucle ; les autres jouent une fois puis restent sur leur dernière image. */
val CharState.loops: Boolean get() = this == CharState.REPOS || this == CharState.PARLE || this == CharState.REFLECHIT

/** Nombre d'images de l'animation (identique pour les deux personnages). */
val CharState.frames: Int get() = when (this) {
    CharState.REPOS -> 108; CharState.PARLE -> 48; CharState.CONTENT -> 66; CharState.FETE -> 72
    CharState.ETONNE -> 54; CharState.TRISTE -> 90; CharState.REFLECHIT -> 96; CharState.SALUT -> 60
    CharState.NIVEAU -> 84
}

/** Image de la pose fixe (mode « moins d'animations »), numérotée à partir de 0. */
val CharState.poseFrame: Int get() = when (this) {
    CharState.REPOS -> 0; CharState.PARLE -> 28; CharState.CONTENT -> 20; CharState.FETE -> 28
    CharState.ETONNE -> 12; CharState.TRISTE -> 45; CharState.REFLECHIT -> 46; CharState.SALUT -> 17
    CharState.NIVEAU -> 45
}

/** Progression (0..1) de la pose fixe. */
fun poseProgress(state: CharState): Float = state.poseFrame.toFloat() / state.frames

/** Le hérisson n'a pas d'état NIVEAU : il retombe sur CONTENT. */
fun effectiveState(who: Who, state: CharState): CharState =
    if (who == Who.YOUSSEF && state == CharState.NIVEAU) CharState.CONTENT else state

@RawRes
fun characterRes(who: Who, state: CharState): Int = when (who) {
    Who.SARAH -> when (state) {
        CharState.REPOS -> R.raw.fennec_repos; CharState.PARLE -> R.raw.fennec_parle
        CharState.CONTENT -> R.raw.fennec_content; CharState.FETE -> R.raw.fennec_fete
        CharState.ETONNE -> R.raw.fennec_etonne; CharState.TRISTE -> R.raw.fennec_triste
        CharState.REFLECHIT -> R.raw.fennec_reflechit; CharState.SALUT -> R.raw.fennec_salut
        CharState.NIVEAU -> R.raw.fennec_niveau
    }
    Who.YOUSSEF -> when (effectiveState(who, state)) {
        CharState.REPOS -> R.raw.herisson_repos; CharState.PARLE -> R.raw.herisson_parle
        CharState.CONTENT -> R.raw.herisson_content; CharState.FETE -> R.raw.herisson_fete
        CharState.ETONNE -> R.raw.herisson_etonne; CharState.TRISTE -> R.raw.herisson_triste
        CharState.REFLECHIT -> R.raw.herisson_reflechit; CharState.SALUT -> R.raw.herisson_salut
        CharState.NIVEAU -> R.raw.herisson_content
    }
}

/**
 * Personnage animé (Lottie). Décoratif pour TalkBack sauf si [description] est fournie.
 * Animations réduites : pose fixe, sans animer.
 */
@Composable
fun Character(who: Who, state: CharState, modifier: Modifier = Modifier, description: String? = null) {
    val s = effectiveState(who, state)
    val reduce = LocalReduceMotion.current
    val comp by rememberLottieComposition(LottieCompositionSpec.RawRes(characterRes(who, s)))
    val sem = if (description != null) Modifier.semantics { contentDescription = description } else Modifier.clearAndSetSemantics { }
    if (reduce) {
        LottieAnimation(comp, progress = { poseProgress(s) }, modifier = modifier.then(sem), renderMode = RenderMode.SOFTWARE)
    } else {
        val progress by animateLottieCompositionAsState(
            comp, iterations = if (s.loops) LottieConstants.IterateForever else 1,
        )
        LottieAnimation(comp, progress = { progress }, modifier = modifier.then(sem), renderMode = RenderMode.SOFTWARE)
    }
}
