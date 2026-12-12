package io.github.wael3rd.arabemaison.ui.lesson

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import io.github.wael3rd.arabemaison.R
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion
import io.github.wael3rd.arabemaison.ui.theme.Palette

/** Une animation Lottie de l'appli (fichiers res/raw, écrits à la main). */
@Composable
fun LottieOnce(res: Int, modifier: Modifier = Modifier, loop: Boolean = false) {
    val comp by rememberLottieComposition(LottieCompositionSpec.RawRes(res))
    LottieAnimation(comp, modifier, iterations = if (loop) LottieConstants.IterateForever else 1)
}

@Composable
fun DoneScreen(r: LessonResult, onContinue: () -> Unit) {
    val reduce = LocalReduceMotion.current
    var shownXp by remember { mutableIntStateOf(if (reduce) r.xp else 0) }
    LaunchedEffect(r.xp) {
        if (!reduce && r.xp > 0) {
            Animatable(0f).animateTo(r.xp.toFloat(), tween(900)) { shownXp = value.toInt() }
            shownXp = r.xp
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (!reduce) LottieOnce(R.raw.confetti, Modifier.fillMaxSize())
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Mascot(if (r.perfect) MascotMood.FETE else MascotMood.HAPPY, Modifier.size(150.dp))
            Text(
                if (r.perfect) "Leçon parfaite !" else "Leçon terminée !",
                color = Palette.green, fontSize = 30.sp, fontWeight = FontWeight.Black, fontFamily = AppFonts.latin,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp, bottom = 20.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("XP gagnés", "⚡ $shownXp", Palette.goldDark, Modifier.weight(1f))
                StatCard("Précision", "🎯 ${r.accuracy}%", Palette.green, Modifier.weight(1f))
                StatCard("Temps", "⏱️ ${r.seconds / 60}:${(r.seconds % 60).toString().padStart(2, '0')}", Palette.blue, Modifier.weight(1f))
            }
            if (r.heartGained) Text("❤️ +1 cœur regagné !", color = Palette.ink, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 18.dp))
            if (r.goalHit) Text("🎉 Objectif du jour atteint !", color = Palette.ink, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 10.dp))
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                val flame = !reduce && r.streak > 0
                if (flame) LottieOnce(R.raw.flame, Modifier.size(36.dp), loop = true)
                Text(
                    (if (flame) "" else "🔥 ") + "Série : ${r.streak} jour${if (r.streak > 1) "s" else ""}",
                    color = Palette.ink2, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                )
            }
            ChunkyButton("Continuer", onContinue, Modifier.fillMaxWidth().padding(top = 28.dp), kind = ButtonKind.GREEN)
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.border(2.dp, color, RoundedCornerShape(14.dp)).background(Color.White, RoundedCornerShape(14.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label.uppercase(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().background(color, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)).padding(vertical = 4.dp))
        Text(value, color = color, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(vertical = 14.dp))
    }
}

@Composable
fun FailScreen(waitMin: Int, onContinue: () -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Mascot(MascotMood.SAD, Modifier.size(150.dp))
        Text("Plus de cœurs…", color = Palette.red, fontSize = 28.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
        Text(
            "Ce n'est pas grave, on apprend en se trompant ! Entraîne-toi pour regagner un cœur." +
                if (waitMin > 0) " Sinon, un cœur revient dans $waitMin min." else "",
            color = Palette.ink2, textAlign = TextAlign.Center, fontSize = 16.sp, modifier = Modifier.padding(bottom = 24.dp),
        )
        ChunkyButton("Continuer", onContinue, Modifier.fillMaxWidth(), kind = ButtonKind.BLUE)
    }
}
