package io.github.wael3rd.arabemaison.ui.text

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette

/** Un bloc de markdown (portage de `md` de js/util.js). */
sealed interface MdBlock {
    data class Heading(val text: String) : MdBlock
    data class Para(val lines: List<String>) : MdBlock
    data class Bullets(val items: List<String>) : MdBlock
    data class Numbered(val items: List<String>) : MdBlock
    data class Table(val head: List<String>, val rows: List<List<String>>) : MdBlock
}

/** Un passage de texte, arabe ou non (portage de `arWrap`). */
data class ArSegment(val text: String, val arabic: Boolean)

/** Une consigne du cahier : le texte, puis les lignes modèles à recopier (« consigne => ligne 1 / ligne 2 »). */
data class CahierItem(val text: String, val model: List<String>)

object Md {
    // Même expression que js/util.js : un passage arabe = lettres, espaces, ponctuation, voyelles courtes ; ou une lettre isolée.
    private val AR = Regex(
        "([؀-ۿݐ-ݿ][؀-ۿݐ-ݿ\\s.,،؟!…:'\"«»()ـً-ْ]*[؀-ۿً-ْـ؟])|([؀-ۿ])",
    )
    private val TABLE_SEP = Regex("^\\|\\s*-{2,}")
    private val BULLET = Regex("^\\s*[-*] ")
    private val NUMBER = Regex("^\\s*\\d+\\. ")
    private val HEAD = Regex("^(#{1,4}) (.+)")

    fun parse(src: String): List<MdBlock> {
        val blocks = src.replace("\r", "").split(Regex("\n{2,}")).map { it.trim('\n') }.filter { it.isNotBlank() }
        return blocks.map { b ->
            val lines = b.split("\n")
            when {
                lines.all { it.trim().startsWith("|") } -> {
                    val rows = lines.filter { !TABLE_SEP.containsMatchIn(it.trim()) }
                        .map { l -> l.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() } }
                    MdBlock.Table(rows.first(), rows.drop(1))
                }
                lines.all { BULLET.containsMatchIn(it) } ->
                    MdBlock.Bullets(lines.map { it.replace(Regex("^\\s*[-*] (\\[ \\] )?"), "") })
                lines.all { NUMBER.containsMatchIn(it) } -> MdBlock.Numbered(lines.map { it.replace(NUMBER, "") })
                else -> {
                    val hm = HEAD.find(b)
                    if (hm != null) MdBlock.Heading(hm.groupValues[2].lines().first())
                    else MdBlock.Para(lines)
                }
            }
        }
    }

    /** Découpe en passages arabes / autres. */
    fun arSegments(text: String): List<ArSegment> {
        val out = mutableListOf<ArSegment>()
        var last = 0
        for (m in AR.findAll(text)) {
            if (m.range.first > last) out += ArSegment(text.substring(last, m.range.first), false)
            out += ArSegment(m.value, true)
            last = m.range.last + 1
        }
        if (last < text.length) out += ArSegment(text.substring(last), false)
        return out
    }

    /** Segments de style en ligne : (texte, gras, italique, lien). Les passages arabes sont traités à part. */
    private data class Run(val text: String, val bold: Boolean = false, val italic: Boolean = false, val url: String? = null)

    private val INLINE = Regex("\\*\\*(.+?)\\*\\*|\\*(.+?)\\*|\\[(.+?)]\\((https?:[^)]+)\\)")

    private fun runs(s: String): List<Run> {
        val out = mutableListOf<Run>()
        var last = 0
        for (m in INLINE.findAll(s)) {
            if (m.range.first > last) out += Run(s.substring(last, m.range.first))
            when {
                m.groups[1] != null -> out += Run(m.groupValues[1], bold = true)
                m.groups[2] != null -> out += Run(m.groupValues[2], italic = true)
                else -> out += Run(m.groupValues[3], url = m.groupValues[4])
            }
            last = m.range.last + 1
        }
        if (last < s.length) out += Run(s.substring(last))
        return out
    }

    /** Texte stylé : gras, italique, liens, arabe en police Naskh (un peu plus grand pour les voyelles). */
    fun inline(s: String, linkColor: Color = Palette.blueDark): AnnotatedString = buildAnnotatedString {
        for (r in runs(s)) {
            val base = SpanStyle(
                fontWeight = if (r.bold) FontWeight.ExtraBold else null,
                fontStyle = if (r.italic) FontStyle.Italic else null,
            )
            val put: () -> Unit = {
                for (seg in arSegments(r.text)) {
                    if (seg.arabic) withStyleSafe(base.copy(fontFamily = AppFonts.arabic, fontSize = 1.18f.em())) { append(seg.text) }
                    else withStyleSafe(base) { append(seg.text) }
                }
            }
            if (r.url != null) {
                withLink(LinkAnnotation.Url(r.url, TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)))) { put() }
            } else put()
        }
    }

    private inline fun AnnotatedString.Builder.withStyleSafe(style: SpanStyle, block: AnnotatedString.Builder.() -> Unit) {
        val i = pushStyle(style); block(); pop(i)
    }
    private fun Float.em() = androidx.compose.ui.unit.TextUnit(this, androidx.compose.ui.unit.TextUnitType.Em)

    /** « consigne => ligne 1 / ligne 2 » (portage de cahierHtml). */
    fun cahierItems(items: List<String>?): List<CahierItem> = items.orEmpty().map { t ->
        val parts = t.split(Regex("\\s*=>\\s*"))
        val model = parts.getOrNull(1)?.split(Regex("\\s+/\\s+"))?.filter { it.isNotBlank() }.orEmpty()
        CahierItem(parts[0], model)
    }
}

/** Rendu d'un texte markdown. */
@Composable
fun MarkdownText(
    src: String,
    modifier: Modifier = Modifier,
    color: Color = Palette.ink,
    size: Float = 16f,
) {
    val blocks = remember(src) { Md.parse(src) }
    val body = TextStyle(fontFamily = AppFonts.latin, fontSize = size.sp, lineHeight = (size * 1.55f).sp, color = color)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { b ->
            when (b) {
                is MdBlock.Heading -> Text(Md.inline(b.text), style = body.copy(fontWeight = FontWeight.Black, fontSize = (size + 3).sp))
                is MdBlock.Para -> Text(Md.inline(b.lines.joinToString("\n")), style = body)
                is MdBlock.Bullets -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    b.items.forEach { Row { Text("•  ", style = body.copy(fontWeight = FontWeight.Black)); Text(Md.inline(it), style = body, modifier = Modifier.weight(1f)) } }
                }
                is MdBlock.Numbered -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    b.items.forEachIndexed { i, t -> Row { Text("${i + 1}.  ", style = body.copy(fontWeight = FontWeight.Black)); Text(Md.inline(t), style = body, modifier = Modifier.weight(1f)) } }
                }
                is MdBlock.Table -> MdTable(b, body)
            }
        }
    }
}

@Composable
private fun MdTable(t: MdBlock.Table, body: TextStyle) {
    Column(Modifier.fillMaxWidth().background(Palette.card, RoundedCornerShape(12.dp))) {
        TableRow(t.head, body.copy(fontWeight = FontWeight.Black, fontSize = body.fontSize * 0.92f), Palette.sand)
        t.rows.forEach { TableRow(it, body.copy(fontSize = body.fontSize * 0.92f), Color.Transparent) }
    }
}

@Composable
private fun TableRow(cells: List<String>, style: TextStyle, bg: Color) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(bg)) {
        cells.forEach { c ->
            Box(Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 6.dp)) { Text(Md.inline(c), style = style) }
        }
    }
}

/** Lignes modèles du cahier, à recopier : arabe à droite, sur fond doux. */
@Composable
fun CahierList(items: List<String>?, modifier: Modifier = Modifier) {
    val list = remember(items) { Md.cahierItems(items) }
    val body = TextStyle(fontFamily = AppFonts.latin, fontSize = 16.sp, lineHeight = 24.sp, color = Palette.ink)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        list.forEachIndexed { i, it ->
            Row {
                Text("${i + 1}.  ", style = body.copy(fontWeight = FontWeight.Black))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(Md.inline(it.text), style = body)
                    if (it.model.isNotEmpty()) Column(
                        Modifier.fillMaxWidth().background(Palette.sand.copy(alpha = 0.55f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        it.model.forEach { l ->
                            Text(
                                l, modifier = Modifier.fillMaxWidth(),
                                style = TextStyle(fontFamily = AppFonts.arabic, fontSize = 24.sp, lineHeight = 40.sp, color = Palette.ink,
                                    textDirection = TextDirection.Rtl, textAlign = TextAlign.Start),
                            )
                        }
                    }
                }
            }
        }
    }
}
