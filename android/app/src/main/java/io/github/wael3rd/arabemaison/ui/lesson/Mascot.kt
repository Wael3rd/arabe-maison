package io.github.wael3rd.arabemaison.ui.lesson

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

enum class MascotMood { HAPPY, WOW, SAD }

private val Ear = Color(0xFFE9A15B)
private val EarIn = Color(0xFFFFD9B8)
private val Face = Color(0xFFF4B96E)
private val Muzzle = Color(0xFFFFF3E3)
private val Dark = Color(0xFF2F2A26)
private val Mouth = Color(0xFF5B3A1E)

private fun path(d: String): Path = PathParser().parsePathString(d).toPath()

/**
 * Fennec, la mascotte de l'appli (dessin original, d'après le SVG de la PWA, repère 200 x 200).
 * Public : les autres écrans l'utilisent aussi.
 */
@Composable
fun Mascot(mood: MascotMood, modifier: Modifier = Modifier) {
    val parts = remember {
        listOf(
            path("M52 92 L22 12 Q20 4 28 8 L92 62 Z"), path("M58 82 L36 26 L84 66 Z"),
            path("M148 92 L178 12 Q180 4 172 8 L108 62 Z"), path("M142 82 L164 26 L116 66 Z"),
            path("M40 104 Q40 58 100 56 Q160 58 160 104 Q160 150 100 164 Q40 150 40 104 Z"),
            path("M62 120 Q100 108 138 120 Q132 158 100 164 Q68 158 62 120 Z"),
        )
    }
    val happyEyes = remember {
        listOf(path("M70 106 Q78 96 86 106"), path("M114 106 Q122 96 130 106"))
    }
    val happyMouth = remember { path("M88 132 Q100 146 112 132") }
    val sadMouth = remember { path("M88 142 Q100 130 112 142") }
    Canvas(modifier.then(if (modifier == Modifier) Modifier.size(72.dp) else Modifier)) {
        val k = minOf(size.width, size.height) / 200f
        scale(k, k, pivot = Offset.Zero) {
            drawOval(Ear, Offset(54f, 158f), Size(92f, 36f)) // queue / corps derrière
            drawPath(parts[0], Ear); drawPath(parts[1], EarIn)
            drawPath(parts[2], Ear); drawPath(parts[3], EarIn)
            drawPath(parts[4], Face); drawPath(parts[5], Muzzle)
            if (mood == MascotMood.HAPPY) {
                happyEyes.forEach { drawPath(it, Dark, style = Stroke(6f, cap = StrokeCap.Round)) }
            } else {
                drawCircle(Dark, 10f, Offset(78f, 104f)); drawCircle(Dark, 10f, Offset(122f, 104f))
                drawCircle(Color.White, 3.5f, Offset(81f, 100f)); drawCircle(Color.White, 3.5f, Offset(125f, 100f))
            }
            drawOval(Dark, Offset(89f, 116f), Size(22f, 16f)) // truffe
            when (mood) {
                MascotMood.HAPPY -> drawPath(happyMouth, Mouth, style = Stroke(5f, cap = StrokeCap.Round))
                MascotMood.SAD -> drawPath(sadMouth, Mouth, style = Stroke(5f, cap = StrokeCap.Round))
                MascotMood.WOW -> { drawOval(Mouth, Offset(91f, 126f), Size(18f, 22f)); drawOval(Color(0xFFFF7A8A), Offset(95f, 136f), Size(10f, 10f)) }
            }
            drawCircle(Color(0xFFFF9E8A).copy(alpha = 0.55f), 8f, Offset(62f, 128f))
            drawCircle(Color(0xFFFF9E8A).copy(alpha = 0.55f), 8f, Offset(138f, 128f))
        }
    }
}
