package io.github.wael3rd.arabemaison.audio

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import io.github.wael3rd.arabemaison.TestSupport
import org.junit.Test
import java.io.File

/** Voix tunisiennes enregistrées : l'index embarqué couvre tout le cours et chaque fichier existe. */
class TnClipsTest {
    private val dir = File("src/main/assets/audio/tn")
    private val clips = TnClips.parse(File(dir, "index.json").readText())

    @Test fun everyTunisianWordHasARecording() {
        val words = TestSupport.content.allWords.filter { it.tn.isNotBlank() }
        assertThat(words).isNotEmpty()
        words.forEach { assertWithMessage(it.id).that(clips.fileFor(it.tn)).isNotNull() }
    }

    @Test fun everyDialogueLineGetsItsTunisianTextAndRecording() {
        val filled = TestSupport.content.withTnLines(clips.lines)
        val lines = filled.units.flatMap { it.dialogue }
        assertThat(lines).hasSize(59)
        lines.forEach { assertWithMessage(it.tnLat).that(clips.fileFor(it.tn)).isNotNull() }
    }

    /** Deux répliques au même texte joueraient le même extrait, donc parfois la voix de l'autre personnage. */
    @Test fun everyDialogueLinePlaysItsOwnRecording() {
        TestSupport.content.units.forEach { u ->
            u.dialogue.indices.forEach { i ->
                val id = "${u.id}d$i"
                assertWithMessage(id).that(clips.fileFor(clips.lines.getValue(id))).isEqualTo(id)
            }
        }
    }

    @Test fun everyIndexedFileExists() {
        val raw = File(dir, "index.json").readText()
        val files = Regex("\"(u\\d+[wd]\\d+)\"").findAll(raw).map { it.groupValues[1] }.toSet()
        assertThat(files).isNotEmpty()
        files.forEach { assertWithMessage(it).that(File(dir, "$it.mp3").isFile).isTrue() }
    }

    @Test fun fillingKeepsExistingTunisianAndIds() {
        val c = TestSupport.content
        val filled = c.withTnLines(mapOf("${c.units[0].id}d0" to "عسلامة!"))
        assertThat(filled.units.map { it.id }).isEqualTo(c.units.map { it.id })
        assertThat(filled.allWords.map { it.id }).isEqualTo(c.allWords.map { it.id })
        assertThat(filled.units[0].dialogue[0].tn).isEqualTo("عسلامة!")
        assertThat(c.withTnLines(emptyMap())).isSameInstanceAs(c)
    }

    @Test fun unknownOrBrokenIndexFallsBackToDeviceVoice() {
        assertThat(TnClips.parse("pas du json").fileFor("عسلامة")).isNull()
        assertThat(TnClips.parse("{\"byText\":{\"عسلامة\":\"u1w1\"}}").fileFor(" عسلامة ")).isEqualTo("u1w1")
    }
}
