package io.github.wael3rd.arabemaison.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.wael3rd.arabemaison.ui.text.CahierItem
import io.github.wael3rd.arabemaison.ui.text.Md
import io.github.wael3rd.arabemaison.ui.text.MdBlock
import io.github.wael3rd.arabemaison.ui.text.MarkdownText
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MarkdownTest {
    @get:Rule val rule = createComposeRule()

    @Test fun `blocs - paragraphes, listes, tableau, titre`() {
        val b = Md.parse("# Titre\n\nUne ligne\nDeux lignes\n\n- un\n- deux\n\n1. a\n2. b\n\n| A | B |\n| --- | --- |\n| 1 | 2 |")
        assertThat(b[0]).isEqualTo(MdBlock.Heading("Titre"))
        assertThat(b[1]).isEqualTo(MdBlock.Para(listOf("Une ligne", "Deux lignes")))
        assertThat(b[2]).isEqualTo(MdBlock.Bullets(listOf("un", "deux")))
        assertThat(b[3]).isEqualTo(MdBlock.Numbered(listOf("a", "b")))
        assertThat(b[4]).isEqualTo(MdBlock.Table(listOf("A", "B"), listOf(listOf("1", "2"))))
    }

    @Test fun `gras, italique et lien`() {
        val s = Md.inline("un **gras** et *italique* et [lien](https://exemple.org)")
        assertThat(s.text).isEqualTo("un gras et italique et lien")
        val bold = s.spanStyles.first { it.item.fontWeight != null }
        assertThat(s.text.substring(bold.start, bold.end)).isEqualTo("gras")
        assertThat(s.spanStyles.any { it.item.fontStyle != null }).isTrue()
        assertThat(s.getLinkAnnotations(0, s.length)).hasSize(1)
    }

    @Test fun `passages arabes reconnus et mis en police arabe`() {
        val segs = Md.arSegments("Dis مَرْحَباً aux amis")
        assertThat(segs.filter { it.arabic }.map { it.text }).containsExactly("مَرْحَباً")
        val s = Md.inline("Dis مَرْحَباً aux amis")
        val ar = s.spanStyles.first { it.item.fontFamily == AppFonts.arabic }
        assertThat(s.text.substring(ar.start, ar.end)).isEqualTo("مَرْحَباً")
    }

    @Test fun `cahier - consigne et lignes modeles`() {
        val items = Md.cahierItems(listOf("Recopie la phrase => أَنا سَعِيد / أَنا جَائِع", "Écris ton prénom"))
        assertThat(items[0]).isEqualTo(CahierItem("Recopie la phrase", listOf("أَنا سَعِيد", "أَنا جَائِع")))
        assertThat(items[1]).isEqualTo(CahierItem("Écris ton prénom", emptyList()))
    }

    @Test fun `rendu markdown - texte, liste et tableau affiches`() {
        rule.setContent {
            AppTheme { MarkdownText("Du **gras**\n\n- premier\n- second\n\n| Col1 | Col2 |\n| --- | --- |\n| x | y |") }
        }
        rule.onNodeWithText("Du gras").assertExists()
        rule.onNodeWithText("premier").assertExists()
        rule.onNodeWithText("second").assertExists()
        rule.onNodeWithText("Col1").assertExists()
        rule.onNodeWithText("y").assertExists()
    }

    @Test fun `code parent - sha256 de ar deux-points code, comme la PWA`() {
        assertThat(pinHash("1234")).isEqualTo("fe303fc88d4e2b60dd2ad53ed58f70dc4cef2e0aa6da2a6dd90fe92bd3ebddb0")
    }
}
