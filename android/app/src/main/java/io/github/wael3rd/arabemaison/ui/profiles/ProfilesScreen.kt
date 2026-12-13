package io.github.wael3rd.arabemaison.ui.profiles

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.domain.engine.PathEngine
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.common.AppCard
import io.github.wael3rd.arabemaison.ui.common.AppDialog
import io.github.wael3rd.arabemaison.ui.common.Avatar
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.common.DialogButtons
import io.github.wael3rd.arabemaison.ui.common.MascotPlaceholder
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.common.SyncLine
import io.github.wael3rd.arabemaison.ui.common.Title
import io.github.wael3rd.arabemaison.ui.common.parseColor
import io.github.wael3rd.arabemaison.ui.common.pressable
import io.github.wael3rd.arabemaison.ui.common.rememberSignIn
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette

val AVATARS = listOf("🦊", "🐱", "🐼", "🦁", "🐸", "🐧", "🦄", "🐯", "🐨", "🐙", "🦉", "🐬")
val PROFILE_COLORS = listOf("#FFE3C2", "#D7F5E6", "#DDF0FB", "#F1ECFF", "#FFE3E4", "#FFF4C2")
const val MAX_PROFILES = 4

/** « Qui joue ? » : les profils de l'appareil, création, espace parent, synchro. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilesScreen(onPicked: () -> Unit, onParent: () -> Unit) {
    val app = LocalApp.current
    val st by app.state.collectAsState()
    val content by app.content.collectAsState()
    val sync by app.account.status.collectAsState()
    var creating by rememberSaveable { mutableStateOf(false) }
    val ps = st.profiles
    // Encart compte Google : dès l'accueil vide (retrouver la progression d'un compte existant, comme la version web),
    // puis après une première étape réussie (garder sa progression).
    val firstRun = ps.isEmpty()
    val showAccountBox = app.account.configured && sync.user == null && (firstRun || ps.any { it.done.isNotEmpty() })
    val signIn = rememberSignIn()

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MascotPlaceholder(size = 110.dp, mood = io.github.wael3rd.arabemaison.ui.lesson.MascotMood.SALUT)
            Title(if (ps.isEmpty()) "Bienvenue !" else "Qui joue ?", Modifier.padding(top = 4.dp), size = 30, align = TextAlign.Center)
            if (ps.isEmpty()) Muted(
                "Crée un profil pour chaque enfant : chacun aura sa progression, ses XP et sa série.",
                Modifier.padding(top = 6.dp).widthIn(max = 420.dp), align = TextAlign.Center,
            )
            FlowRow(
                Modifier.padding(top = 18.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ps.forEach { p ->
                    ProfileCard(p, where = content?.let { PathEngine.whereIs(it, p) }.orEmpty(), streak = streakOf(app, p)) {
                        app.launch { app.repo.select(p.id); onPicked() }
                    }
                }
                if (ps.size < MAX_PROFILES) NewCard { creating = true }
            }
            if (ps.isNotEmpty()) Text(
                "🔒 Espace parent",
                Modifier.padding(top = 18.dp).pressable(onParent).padding(horizontal = 16.dp, vertical = 10.dp).testTag("parent-link"),
                color = Palette.blueDark, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp,
            )
            SyncLine()
            if (showAccountBox) AppCard(Modifier.padding(top = 8.dp).widthIn(max = 460.dp)) {
                Text(
                    if (firstRun) "☁️ Déjà un compte famille ?" else "☁️ Garde ta progression avec un compte Google",
                    color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 17.sp,
                )
                Muted(
                    if (firstRun) "Connecte-toi avec le compte Google utilisé sur la version web ou sur un autre appareil : les profils et leur progression arrivent tout seuls. Ne crée pas de profil avant."
                    else "Avec le compte Google de la famille, la progression des enfants est sauvegardée et retrouvée sur la tablette, le téléphone…",
                    Modifier.padding(vertical = 6.dp),
                )
                ChunkyButton("Se connecter avec Google", signIn, Modifier.fillMaxWidth().testTag("welcome-sign-in"), kind = ButtonKind.BLUE)
            }
        }
    }
    if (creating) NewProfileDialog(count = ps.size, onDismiss = { creating = false }) { name, avatar, color ->
        creating = false
        app.launch {
            val p = app.repo.addProfile(name, avatar, color)
            app.repo.select(p.id)
            onPicked()
        }
    }
}

private fun streakOf(app: io.github.wael3rd.arabemaison.ui.AppController, p: Profile): Int =
    io.github.wael3rd.arabemaison.domain.ProfileOps.streak(p, app.today()).second

@Composable
private fun ProfileCard(p: Profile, where: String, streak: Int, onClick: () -> Unit) {
    AppCard(Modifier.width(156.dp).testTag("profile-${p.name}"), onClick = onClick, padding = 14.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(p.avatar, p.color, 64.dp)
            Text(p.name, Modifier.padding(top = 8.dp), color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 19.sp, maxLines = 1)
            Text("🔥 $streak · ⚡ ${p.xp} XP", color = Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(where, Modifier.padding(top = 2.dp), color = Palette.ink3, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun NewCard(onClick: () -> Unit) {
    AppCard(Modifier.width(156.dp).testTag("new-profile"), onClick = onClick, padding = 14.dp, background = Palette.bg, border = Palette.lineDark) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(64.dp).background(Color0, CircleShape), contentAlignment = Alignment.Center) { Text("➕", fontSize = 28.sp) }
            Text("Nouveau", Modifier.padding(top = 8.dp), color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.Black, fontSize = 19.sp)
            Text("profil", color = Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

private val Color0 = androidx.compose.ui.graphics.Color(0xFFF2EEE7)

/** Fenêtre de création : prénom, 12 avatars, 6 couleurs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewProfileDialog(count: Int, onDismiss: () -> Unit, onCreate: (String, String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var avatar by rememberSaveable { mutableStateOf(AVATARS[count % AVATARS.size]) }
    var color by rememberSaveable { mutableStateOf(PROFILE_COLORS[count % PROFILE_COLORS.size]) }
    var error by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val submit = { if (name.isBlank()) error = true else onCreate(name.trim(), avatar, color) }
    AppDialog(onDismiss) {
        Title("Nouveau profil", size = 24)
        OutlinedTextField(
            value = name, onValueChange = { if (it.length <= 20) { name = it; error = false } },
            label = { Text("Prénom") }, singleLine = true, isError = error,
            supportingText = if (error) ({ Text("Écris un prénom") }) else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { submit() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("name-field"),
            shape = RoundedCornerShape(14.dp),
        )
        Muted("Avatar")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AVATARS.forEach { a ->
                val on = a == avatar
                Box(
                    Modifier.size(52.dp).background(Palette.sand.copy(alpha = 0.4f), CircleShape)
                        .border(BorderStroke(if (on) 3.dp else 0.dp, if (on) Palette.green else androidx.compose.ui.graphics.Color.Transparent), CircleShape)
                        .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { avatar = a }.testTag("avatar-$a"),
                    contentAlignment = Alignment.Center,
                ) { Text(a, fontSize = 26.sp) }
            }
        }
        Muted("Couleur")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PROFILE_COLORS.forEach { c ->
                val on = c == color
                Box(
                    Modifier.size(48.dp).background(parseColor(c, Palette.sand), CircleShape)
                        .border(BorderStroke(if (on) 3.dp else 1.dp, if (on) Palette.green else Palette.line), CircleShape)
                        .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { color = c }.testTag("color-$c"),
                )
            }
        }
        DialogButtons {
            ChunkyButton("Annuler", onDismiss, kind = ButtonKind.GHOST, small = true)
            ChunkyButton("Créer", submit, small = true, modifier = Modifier.testTag("create-profile"))
        }
    }
}
