package io.github.wael3rd.arabemaison.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.common.Avatar
import io.github.wael3rd.arabemaison.ui.common.ContentMaxWidth
import io.github.wael3rd.arabemaison.ui.common.pressable
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion
import io.github.wael3rd.arabemaison.ui.theme.Palette
import kotlinx.coroutines.delay

/** [arabic] : l'icône est du texte arabe (« أ ب » de l'onglet Alphabet), pas un emoji. */
private enum class HomeTab(val emoji: String, val label: String, val arabic: Boolean = false) {
    PATH("🗺️", "Parcours"), ABC("أ ب", "Alphabet", arabic = true), PRACTICE("🏋️", "Entraîne-toi"), LEAGUE("🏅", "Ligue"), ME("🙂", "Profil")
}

/**
 * Accueil à onglets : barre du haut (joueur, série, XP, cœurs) et cinq onglets.
 * [onAbc] : étape de l'alphabet à jouer (index), [onFlash] : défi éclair de l'alphabet.
 */
@Composable
fun HomeScreen(
    onLesson: (String) -> Unit, onPractice: () -> Unit, onSwitch: () -> Unit, onParent: () -> Unit,
    onAbc: (Int) -> Unit = {}, onFlash: () -> Unit = {},
) {
    val app = LocalApp.current
    val st by app.state.collectAsState()
    val content by app.content.collectAsState()
    val me = st.me
    if (me == null || content == null) {
        if (me == null) LaunchedEffect(Unit) { onSwitch() }
        return
    }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tab = HomeTab.entries[tabIndex]
    val reduce = LocalReduceMotion.current
    // Série (gel consommé) et cœurs (recharge) : on enregistre seulement si quelque chose a changé.
    LaunchedEffect(me) { app.normalize(me) }
    val now by produceState(app.clock.now()) { while (true) { delay(30_000); value = app.clock.now() } }
    val today = app.today()
    val streak = ProfileOps.streak(me, today).second
    val hearts = ProfileOps.hearts(me, now).second
    val playedToday = ProfileOps.todayXp(me, today) > 0

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        Column(Modifier.fillMaxSize()) {
            TopBar(me.avatar, me.color, me.name, streak, playedToday, me.xp, hearts.takeIf { st.settings.hearts }, onSwitch)
            Row(Modifier.weight(1f)) {
                if (wide) Rail(tab) { tabIndex = it.ordinal }
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    Crossfade(tab, animationSpec = tween(if (reduce) 0 else 180), label = "tab") { t ->
                        Box(Modifier.fillMaxSize().padding(horizontal = 0.dp), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.widthIn(max = ContentMaxWidth).fillMaxSize()) {
                                when (t) {
                                    HomeTab.PATH -> PathTab(onLesson, onPractice)
                                    HomeTab.ABC -> AlphabetTab(active = tab == HomeTab.ABC, onEtape = onAbc, onFlash = onFlash, onPractice = onPractice)
                                    HomeTab.PRACTICE -> PracticeTab(onPractice)
                                    HomeTab.LEAGUE -> LeagueTab()
                                    HomeTab.ME -> ProfileTab(onSwitch, onParent)
                                }
                            }
                        }
                    }
                }
            }
            if (!wide) BottomBar(tab) { tabIndex = it.ordinal }
        }
    }
}

@Composable
private fun TopBar(avatar: String, color: String, name: String, streak: Int, playedToday: Boolean, xp: Int, hearts: Int?, onSwitch: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Palette.card).border(1.dp, Palette.line).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).pressable(onSwitch).padding(horizontal = 6.dp).semantics { contentDescription = "Changer de joueur, $name" }.testTag("switch-player"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Avatar(avatar, color, 36.dp)
            Text(name, color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 17.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Stat("🔥 $streak", if (playedToday) Palette.orangeDark else Palette.ink3, Modifier.alpha(if (playedToday) 1f else 0.6f).semantics { contentDescription = "Série : $streak jours" }.testTag("stat-streak"))
        Stat("⚡ $xp", Palette.goldDark, Modifier.semantics { contentDescription = "$xp XP" }.testTag("stat-xp"))
        if (hearts != null) Stat("❤️ $hearts", Palette.redDark, Modifier.semantics { contentDescription = "$hearts cœurs" }.testTag("stat-hearts"))
    }
}

@Composable
private fun Stat(text: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(horizontal = 8.dp), color = color, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 17.sp)
}

@Composable
private fun BottomBar(selected: HomeTab, onSelect: (HomeTab) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Palette.card).border(1.dp, Palette.line).padding(vertical = 2.dp)) {
        HomeTab.entries.forEach { t -> TabButton(t, t == selected, Modifier.weight(1f)) { onSelect(t) } }
    }
}

@Composable
private fun Rail(selected: HomeTab, onSelect: (HomeTab) -> Unit) {
    Column(Modifier.width(104.dp).fillMaxHeight().background(Palette.card).border(1.dp, Palette.line).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HomeTab.entries.forEach { t -> TabButton(t, t == selected, Modifier.fillMaxWidth()) { onSelect(t) } }
    }
}

@Composable
private fun TabButton(t: HomeTab, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            .background(if (on) Palette.blueLight else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(14.dp))
            .pressable(onClick, role = Role.Tab).semantics { selected = on }.testTag("tab-${t.name}")
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (t.arabic) {
            // Une case de la taille exacte d'un emoji (invisible) : les libellés des onglets restent alignés.
            Box(contentAlignment = Alignment.Center) {
                Text("🙂", fontSize = 24.sp, modifier = Modifier.alpha(0f).clearAndSetSemantics {})
                Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                    Text(
                        t.emoji, Modifier.wrapContentSize(unbounded = true).alpha(if (on) 1f else 0.7f), color = if (on) Palette.blueDark else Palette.ink,
                        fontFamily = AppFonts.arabic, fontWeight = FontWeight.Bold, fontSize = 21.sp, maxLines = 1, softWrap = false,
                    )
                }
            }
        } else Text(t.emoji, fontSize = 24.sp, modifier = Modifier.alpha(if (on) 1f else 0.7f))
        Text(
            t.label, color = if (on) Palette.blueDark else Palette.ink2, fontFamily = AppFonts.latin,
            fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1,
        )
    }
}
