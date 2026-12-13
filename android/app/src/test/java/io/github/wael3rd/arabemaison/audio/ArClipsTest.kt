package io.github.wael3rd.arabemaison.audio

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import io.github.wael3rd.arabemaison.TestSupport
import io.github.wael3rd.arabemaison.domain.alphabet.Alphabet
import io.github.wael3rd.arabemaison.domain.text.ArabicText
import org.junit.Test
import java.io.File

/**
 * Arabe littéraire enregistré (voix arabe de Google) : tout ce que l'appli lit en arabe standard a son extrait,
 * pour ne jamais dépendre de la voix de l'appareil (une Galaxy Tab S7 FE n'en a pas).
 */
class ArClipsTest {
    private val ar = TnClips.parse(File("src/main/assets/audio/ar/index.json").readText())
    private val tn = TnClips.parse(File("src/main/assets/audio/tn/index.json").readText())
    private fun has(t: String) = ar.fileFor(t) != null || tn.fileFor(t) != null
    private fun suffix(t: String) = t.trim().startsWith("ـ") || t.trim().endsWith("ـ")

    @Test fun everyStandardWordHasARecording() {
        val words = TestSupport.content.allWords.filterNot { suffix(it.ar) }
        assertThat(words.size).isGreaterThan(100)
        words.forEach { assertWithMessage("${it.id} ${it.ar}").that(has(it.ar)).isTrue() }
    }

    @Test fun everyLineAndEveryTileWordHasARecording() {
        val lines = TestSupport.content.units.flatMap { it.dialogue }
        assertThat(lines).hasSize(59)
        lines.forEach { l ->
            assertWithMessage(l.ar).that(has(l.ar)).isTrue()
            ArabicText.tokensAr(l.ar).filterNot(::suffix).forEach { assertWithMessage(it).that(has(it)).isTrue() }
        }
    }

    @Test fun letterNamesAndExampleWordsAreRecorded() {
        Alphabet.LETTERS.forEach {
            assertWithMessage(it.nameLat).that(has(it.name)).isTrue()
            assertWithMessage(it.word).that(has(it.word)).isTrue()
        }
    }

    @Test fun everyIndexedFileExists() {
        val raw = File("src/main/assets/audio/ar/index.json").readText()
        val files = Regex("\"(m[a-z]\\d{3})\"").findAll(raw).map { it.groupValues[1] }.toSet()
        assertThat(files.size).isAtLeast(300)
        files.forEach { assertWithMessage(it).that(File("src/main/assets/audio/ar/$it.mp3").isFile).isTrue() }
    }
}
