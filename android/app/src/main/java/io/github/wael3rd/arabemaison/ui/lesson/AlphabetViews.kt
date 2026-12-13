@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.wael3rd.arabemaison.ui.lesson

import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import io.github.wael3rd.arabemaison.R
import io.github.wael3rd.arabemaison.domain.alphabet.AbcEx
import io.github.wael3rd.arabemaison.domain.alphabet.Alphabet
import io.github.wael3rd.arabemaison.domain.alphabet.Letter
import io.github.wael3rd.arabemaison.domain.engine.Answer
import io.github.wael3rd.arabemaison.ui.common.ArText
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- textes arabes

/** Lettre cherchée en rouge dans un mot (js/alphabet.js .hit, #D9101F). */
private val HIT_RED = Color(0xFFD9101F)

/** Texte arabe dont certains passages ([hits]) sont en rouge, et le mot lu surligné ([reading], karaoké). */
@Composable
fun ArHits(
    text: String, hits: List<IntRange>, modifier: Modifier = Modifier, size: TextUnit = 28.sp, color: Color = Palette.ink,
    align: TextAlign = TextAlign.Center, reading: IntRange? = null, lineHeight: Float = 1.7f,
) {
    val a = buildAnnotatedString {
        append(text)
        for (h in hits) {
            val from = h.first.coerceIn(0, text.length)
            val to = (h.last + 1).coerceIn(from, text.length)
            if (to > from) addStyle(SpanStyle(color = HIT_RED), from, to)
        }
        if (reading != null) {
            val from = reading.first.coerceIn(0, text.length)
            val to = (reading.last + 1).coerceIn(from, text.length)
            if (to > from) addStyle(SpanStyle(background = Palette.gold.copy(alpha = 0.55f)), from, to)
        }
    }
    Text(
        a, modifier = modifier,
        style = TextStyle(
            color = color, fontFamily = AppFonts.arabic, fontSize = size, lineHeight = size * lineHeight,
            textDirection = TextDirection.Rtl, textAlign = align,
        ),
    )
}

/** Un mot découpé en lettres (liaisons gardées), [target] en rouge : texte affiché, passages rouges, et correspondance des indices. */
private class SpelledWord(word: String, target: Letter?) {
    val text: String
    val hits: List<IntRange>
    private val map: IntArray

    init {
        val sb = StringBuilder()
        val h = ArrayList<IntRange>()
        val m = IntArray(word.length + 1)
        var raw = 0
        for (c in Alphabet.spelled(word, target)) {
            val pre = if (c.text.startsWith(Alphabet.ZWJ)) Alphabet.ZWJ.length else 0
            if (c.hit) h += sb.length until sb.length + c.text.length
            for (k in c.raw.indices) m[raw + k] = sb.length + pre + k
            raw += c.raw.length
            sb.append(c.text)
        }
        m[word.length] = sb.length
        text = sb.toString(); hits = h; map = m
    }

    /** Passage lu dans le mot d'origine -> passage dans le texte affiché. */
    fun shown(r: IntRange): IntRange {
        val a = map[r.first.coerceIn(0, map.size - 1)]
        val b = map[(r.last).coerceIn(0, map.size - 1)]
        return a..maxOf(a, b)
    }
}

/** Le mot exemple d'une lettre, la lettre en rouge, surligné pendant sa lecture. */
@Composable
private fun ExampleWord(L: Letter, talker: Talker, size: TextUnit) {
    val sw = remember(L) { SpelledWord(L.word, L) }
    val r = talker.rangeFor(L.word)
    ArHits(sw.text, sw.hits, size = size, reading = r?.let(sw::shown), lineHeight = 1.5f)
}

@Composable
private fun BigLetter(text: String, size: TextUnit, modifier: Modifier = Modifier, color: Color = Palette.greenDark, lineHeight: Float = 1.15f) {
    Text(
        text, modifier, color = color,
        style = TextStyle(fontFamily = AppFonts.arabic, fontSize = size, lineHeight = size * lineHeight, textDirection = TextDirection.Rtl, textAlign = TextAlign.Center),
    )
}

// ---------------------------------------------------------------- fiche d'une lettre

/** Fiche d'une lettre (js/alphabet.js letterCardHtml) : grande lettre, nom, son, formes, moyen mnémotechnique, mot exemple. */
@Composable
fun LetterCard(L: Letter, talker: Talker, modifier: Modifier = Modifier, framed: Boolean = true) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.fillMaxWidth()
            .then(if (framed) Modifier.background(Color.White, shape).border(2.dp, Palette.line, shape).padding(14.dp) else Modifier)
            .testTag("letter-card"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            BigLetter(L.l, 84.sp, Modifier.widthIn(min = 100.dp))
            Column(Modifier.weight(1f)) {
                FlowRow {
                    val mid = Modifier.align(Alignment.CenterVertically)
                    ArText(L.name, mid, size = 24.sp, align = TextAlign.Start)
                    Text(" · ", mid, color = Palette.ink, fontSize = 19.sp, fontFamily = AppFonts.latin)
                    Text(L.nameLat, mid, color = Palette.ink, fontSize = 19.sp, fontWeight = FontWeight.Black, fontFamily = AppFonts.latin)
                }
                Text(L.son, color = Palette.ink2, fontSize = 16.sp, fontFamily = AppFonts.latin, modifier = Modifier.padding(top = 2.dp))
            }
            RoundSpeak(false, { talker.say(L.name) }, Modifier.testTag("say-name"))
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 12.dp).background(Color(0xFFF7F3EC), RoundedCornerShape(14.dp)).padding(8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                for ((t, f) in Alphabet.forms(L)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BigLetter(f, 40.sp, color = Palette.ink, lineHeight = 1.35f)
                        Text(t, color = Palette.ink2, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, fontFamily = AppFonts.latin)
                    }
                }
            }
        }
        Text(
            "💡 ${L.tip}", color = Palette.ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, fontFamily = AppFonts.latin,
            modifier = Modifier.fillMaxWidth().background(Color(0xFFFFF8E1), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
        )
        FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            val mid = Modifier.align(Alignment.CenterVertically)
            Text(L.emoji, mid, fontSize = 40.sp)
            Box(mid) { ExampleWord(L, talker, 36.sp) }
            Text(L.fr, mid, color = Palette.ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, fontFamily = AppFonts.latin)
            RoundSpeak(false, { talker.say(L.word) }, mid.testTag("say-word"))
        }
    }
}

// ---------------------------------------------------------------- exercices

@Composable
internal fun AbcExerciseView(q: AbcEx, ctx: ExerciseCtx) {
    when (q) {
        is AbcEx.Card -> AbcCardEx(q, ctx)
        is AbcEx.Hear -> AbcHearEx(q, ctx)
        is AbcEx.Name -> AbcNameEx(q, ctx)
        is AbcEx.Dots -> AbcDotsEx(q, ctx)
        is AbcEx.Form -> AbcFormEx(q, ctx)
        is AbcEx.Find -> AbcFindEx(q, ctx)
        is AbcEx.Word -> AbcWordEx(q, ctx)
        is AbcEx.Trace -> AbcTraceEx(q, ctx)
    }
}

@Composable
private fun LetterChoice(text: String) {
    BigLetter(text, 44.sp, Modifier.fillMaxWidth(), color = Palette.ink, lineHeight = 1.35f)
}

@Composable
private fun AbcCardEx(q: AbcEx.Card, ctx: ExerciseCtx) {
    LaunchedEffectOnce { ctx.onAnswer(Answer.Seen) }
    AutoRead(q.letter.name, ctx)
    Column {
        ExTitle("Nouvelle lettre")
        LetterCard(q.letter, ctx.talker)
    }
}

@Composable
private fun AbcHearEx(q: AbcEx.Hear, ctx: ExerciseCtx) {
    AutoRead(q.letter.name, ctx, 300)
    Column {
        ExTitle("Quelle lettre entends-tu ?")
        Row(Modifier.fillMaxWidth().padding(bottom = 18.dp), horizontalArrangement = Arrangement.Center) {
            RoundSpeak(false, { ctx.talker.say(q.letter.name) }, Modifier.testTag("abc-hear"))
        }
        ChoiceEx(ctx, q.opts.size, grid = true) { i -> LetterChoice(q.opts[i].l) }
    }
}

@Composable
private fun AbcNameEx(q: AbcEx.Name, ctx: ExerciseCtx) {
    Column {
        ExTitle("Comment s'appelle cette lettre ?")
        BigLetter(q.letter.l, 110.sp, Modifier.fillMaxWidth().padding(bottom = 8.dp))
        ChoiceEx(ctx, q.opts.size, grid = false, onTap = { ctx.talker.say(q.opts[it].name) }) { i ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(q.opts[i].nameLat, color = Palette.ink, fontSize = 19.sp, fontWeight = FontWeight.Black, fontFamily = AppFonts.latin)
                Text(" · ${q.opts[i].lat}", color = Palette.ink2, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = AppFonts.latin)
            }
        }
    }
}

@Composable
private fun AbcDotsEx(q: AbcEx.Dots, ctx: ExerciseCtx) {
    Column {
        ExTitle("Trouve « ${q.letter.nameLat} »")
        Text(
            q.letter.son, color = Palette.ink2, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = AppFonts.latin, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
        )
        ChoiceEx(ctx, q.opts.size, grid = true, onTap = { ctx.talker.say(q.opts[it].name) }) { i -> LetterChoice(q.opts[i].l) }
    }
}

@Composable
private fun AbcFormEx(q: AbcEx.Form, ctx: ExerciseCtx) {
    Column {
        ExTitle("« ${q.letter.nameLat} » ${q.pos.label} d'un mot")
        Text(
            "Laquelle est la bonne forme ?", color = Palette.ink2, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = AppFonts.latin,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
        )
        ChoiceEx(ctx, q.opts.size, grid = true, onTap = { ctx.talker.say(q.opts[it].name) }) { i -> LetterChoice(Alphabet.form(q.opts[i], q.pos)) }
    }
}

/** Le mot exemple d'un exercice : emoji, sens, 🔊 (et le mot lui-même si [showWord]). */
@Composable
private fun ExampleRow(W: Letter, ctx: ExerciseCtx, showWord: Boolean) {
    FlowRow(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
        val mid = Modifier.align(Alignment.CenterVertically)
        Text(W.emoji, mid, fontSize = 40.sp)
        if (showWord) KText(W.word, ctx, mid, size = 36.sp)
        Text(W.fr, mid, color = Palette.ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, fontFamily = AppFonts.latin)
        RoundSpeak(false, { ctx.talker.say(W.word) }, mid.testTag("say-word"))
    }
}

@Composable
private fun AbcFindEx(q: AbcEx.Find, ctx: ExerciseCtx) {
    val L = q.letter
    val cs = remember(q) { Alphabet.spelled(q.w.word) }
    var picked by remember { mutableIntStateOf(-1) }
    Column {
        ExTitle("Touche « ${L.nameLat} » dans le mot")
        ExampleRow(q.w, ctx, showWord = false)
        // Lettres séparées, liaisons gardées : chacune se touche.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.Center) {
                cs.forEachIndexed { i, c ->
                    val hit = Alphabet.same(c.raw, L)
                    val bg = when {
                        ctx.verdict != null && hit -> Palette.greenLight
                        ctx.verdict != null && i == picked -> Palette.redLight
                        i == picked -> Palette.blueLight
                        else -> Color.Transparent
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(bg)
                            .clickable(enabled = !ctx.locked) { picked = i; ctx.feedback.tap(); ctx.onAnswer(Answer.Choice(i)) }
                            .semantics { contentDescription = "Lettre ${i + 1}" }.testTag("abc-t-$i"),
                    ) { BigLetter(c.text, 60.sp, color = Palette.ink, lineHeight = 1.5f) }
                }
            }
        }
    }
}

@Composable
private fun AbcWordEx(q: AbcEx.Word, ctx: ExerciseCtx) {
    AutoRead(q.letter.word, ctx, 300)
    Column {
        ExTitle("Par quelle lettre commence ce mot ?")
        ExampleRow(q.letter, ctx, showWord = true)
        ChoiceEx(ctx, q.opts.size, grid = true, onTap = { ctx.talker.say(q.opts[it].name) }) { i -> LetterChoice(q.opts[i].l) }
    }
}

// ---------------------------------------------------------------- tracé

private val INK = Color(0xFF1D72A6)
private val MODEL = Color(0x3822B573) // rgba(34,181,115,.22)

/** Dessine [text] centré (sur sa forme réelle) dans un carré de côté [side]. [strokeW] > 0 : lettre élargie d'un trait. */
private fun drawModel(c: android.graphics.Canvas, text: String, tf: Typeface, side: Float, color: Int, strokeW: Float = 0f) {
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        typeface = tf; textSize = side * 0.62f; this.color = color; textAlign = android.graphics.Paint.Align.LEFT
        if (strokeW > 0f) { style = android.graphics.Paint.Style.FILL_AND_STROKE; strokeWidth = strokeW; strokeJoin = android.graphics.Paint.Join.ROUND }
    }
    val b = Rect()
    p.getTextBounds(text, 0, text.length, b)
    c.drawText(text, side / 2 - b.exactCenterX(), side / 2 - b.exactCenterY(), p)
}

/**
 * Note du tracé (js/alphabet.js abcTrace) : la lettre, la lettre élargie et le tracé sont dessinés en 80 × 80,
 * puis comparés pixel à pixel (Alphabet.traceScore).
 */
internal fun scoreTrace(text: String, tf: Typeface, strokes: List<List<Offset>>, side: Float): Pair<Float, Float> {
    val n = 80
    fun mask(draw: (android.graphics.Canvas) -> Unit): IntArray {
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        draw(android.graphics.Canvas(bmp))
        val px = IntArray(n * n)
        bmp.getPixels(px, 0, n, 0, 0, n, n)
        bmp.recycle()
        return IntArray(n * n) { px[it] ushr 24 }
    }
    val black = android.graphics.Color.BLACK
    val glyph = mask { drawModel(it, text, tf, n.toFloat(), black) }
    val wide = mask { drawModel(it, text, tf, n.toFloat(), black, strokeW = n * 0.12f) }
    val ink = mask { c ->
        val k = n / side
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = black; style = android.graphics.Paint.Style.STROKE; strokeWidth = side * 0.07f * k
            strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND
        }
        for (s in strokes) {
            val path = android.graphics.Path()
            s.forEachIndexed { i, o -> if (i == 0) path.moveTo(o.x * k, o.y * k) else path.lineTo(o.x * k, o.y * k) }
            c.drawPath(path, p)
        }
    }
    return Alphabet.traceScore(glyph, wide, ink)
}

@Composable
private fun AbcTraceEx(q: AbcEx.Trace, ctx: ExerciseCtx) {
    val L = q.letter
    val context = LocalContext.current
    val tf = remember { runCatching { ResourcesCompat.getFont(context, R.font.naskh_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD }
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    val current = remember { mutableStateListOf<Offset>() }
    val side = remember { floatArrayOf(0f) }
    fun scoreNow() {
        val all = strokes.filter { it.size >= 2 }
        if (all.isEmpty() || side[0] <= 0f) { ctx.onAnswer(null); return }
        val (cover, prec) = runCatching { scoreTrace(L.l, tf, all, side[0]) }.getOrDefault(0f to 0f)
        ctx.onAnswer(Answer.Traced(cover, prec))
    }
    Column {
        ExTitle("Trace « ${L.nameLat} » avec ton doigt")
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val box = minOf(maxWidth, 340.dp)
            val dash = Palette.lineDark
            Box(
                Modifier.padding(vertical = 8.dp).size(box)
                    .drawBehind {
                        val r = CornerRadius(20.dp.toPx())
                        drawRoundRect(Color.White, cornerRadius = r)
                        val w = 3.dp.toPx()
                        drawRoundRect(
                            dash, topLeft = Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                            cornerRadius = CornerRadius(20.dp.toPx() - w / 2), style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
                        )
                    }
                    .clip(RoundedCornerShape(20.dp))
                    .testTag("abc-trace"),
            ) {
                Canvas(
                    Modifier.fillMaxSize().onSizeChanged { side[0] = it.width.toFloat() }.pointerInput(ctx.locked) {
                        if (ctx.locked) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            current.clear(); current += down.position
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                if (ch.position != current.last()) { current += ch.position; ch.consume() }
                            }
                            if (current.size >= 2) strokes += current.toList()
                            current.clear()
                            scoreNow()
                        }
                    },
                ) {
                    drawIntoCanvas { drawModel(it.nativeCanvas, L.l, tf, size.width, MODEL.toArgb()) }
                    val w = size.width * 0.07f
                    val st = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    (strokes + listOf(current.toList())).forEach { s ->
                        if (s.size >= 2) {
                            val path = Path().apply { s.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
                            drawPath(path, INK, style = st)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            ChunkyButton("Effacer", { if (!ctx.locked) { strokes.clear(); current.clear(); ctx.onAnswer(null) } }, kind = ButtonKind.GHOST, small = true, enabled = !ctx.locked)
            RoundSpeak(false, { ctx.talker.say(L.name) })
        }
        if (!ctx.locked) LinkButton("Je ne peux pas maintenant", ctx.onSkip)
    }
}

/** Lecture différée d'un texte (fiche ouverte depuis le tableau). */
@Composable
fun SayOnce(text: String, talker: Talker, delayMs: Long = 250) {
    LaunchedEffectOnce { delay(delayMs); talker.say(text) }
}
