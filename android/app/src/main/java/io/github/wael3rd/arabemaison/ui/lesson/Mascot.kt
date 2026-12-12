package io.github.wael3rd.arabemaison.ui.lesson

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Humeur de la mascotte ; chaque valeur correspond à un état animé du personnage. */
enum class MascotMood(val state: CharState) {
    HAPPY(CharState.CONTENT), WOW(CharState.ETONNE), SAD(CharState.TRISTE),
    FETE(CharState.FETE), NIVEAU(CharState.NIVEAU), SALUT(CharState.SALUT),
    REFLECHIT(CharState.REFLECHIT), PARLE(CharState.PARLE), REPOS(CharState.REPOS),
}

/** Mascotte de l'appli : Sarah la fennec (ou Youssef si demandé), animée. Public : les autres écrans l'utilisent aussi. */
@Composable
fun Mascot(mood: MascotMood, modifier: Modifier = Modifier, who: Who = Who.SARAH) {
    Character(who, mood.state, modifier.then(if (modifier == Modifier) Modifier.size(72.dp) else Modifier))
}
