package io.github.wael3rd.arabemaison.audio

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Karaoké des voix tunisiennes enregistrées : les mots s'allument l'un après l'autre, au ralenti aussi. */
class KaraokeTimingTest {
    @Test fun `karaoke d'un enregistrement - les mots s'allument l'un apres l'autre sur toute la duree`() {
        val text = "عَسْلامَة يا صاحْبي"
        val plan = KaraokeTiming.schedule(text, 3000)
        assertThat(plan.map { text.substring(it.second) }).containsExactly("عَسْلامَة", "يا", "صاحْبي").inOrder()
        assertThat(plan.first().first).isEqualTo(0L)
        assertThat(plan.map { it.first }).isInStrictOrder()
        assertThat(plan.last().first).isLessThan(3000L)
        // Au ralenti, l'extrait dure plus longtemps : les mots s'allument plus tard.
        val slow = KaraokeTiming.schedule(text, 4000)
        assertThat(slow[1].first).isGreaterThan(plan[1].first)
        // Jamais tout le texte d'un coup.
        assertThat(plan.none { it.second == text.indices }).isTrue()
        assertThat(KaraokeTiming.schedule("", 1000)).isEmpty()
    }
}
