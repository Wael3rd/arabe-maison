package io.github.wael3rd.arabemaison.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.common.Confetti
import io.github.wael3rd.arabemaison.ui.common.MascotPlaceholder
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.common.Title
import io.github.wael3rd.arabemaison.ui.common.ToastHost
import io.github.wael3rd.arabemaison.ui.home.HomeScreen
import io.github.wael3rd.arabemaison.ui.lesson.AlphabetFlashScreen
import io.github.wael3rd.arabemaison.ui.lesson.AlphabetLessonScreen
import io.github.wael3rd.arabemaison.ui.lesson.LessonScreen
import io.github.wael3rd.arabemaison.ui.lesson.LessonViewModel
import io.github.wael3rd.arabemaison.ui.parent.ParentScreen
import io.github.wael3rd.arabemaison.ui.parent.PinDialog
import io.github.wael3rd.arabemaison.ui.profiles.ProfilesScreen
import io.github.wael3rd.arabemaison.ui.theme.AppTheme
import io.github.wael3rd.arabemaison.ui.theme.LocalReduceMotion
import io.github.wael3rd.arabemaison.ui.theme.LocalTextScale
import io.github.wael3rd.arabemaison.ui.theme.Palette

/** Racine : thème, réglages d'accessibilité, chargement / erreur, navigation, fenêtres communes (code parent, message, fête). */
@Composable
fun RootScreen(app: AppController) {
    val st by app.state.collectAsState()
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalApp provides app,
        LocalTextScale provides st.settings.textScale,
        LocalReduceMotion provides st.settings.reduceMotion,
        LocalDensity provides Density(density.density, density.fontScale * st.settings.textScale),
    ) {
        AppTheme {
            Box(Modifier.fillMaxSize().background(Palette.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
                when (app.boot) {
                    BootState.LOADING -> LoadingScreen()
                    BootState.ERROR -> ErrorScreen(app.bootError ?: "", onRetry = app::start)
                    BootState.READY -> AppNav(app)
                }
                PinDialog(app)
                CelebrationOverlay(app)
                ToastHost(app.message)
            }
        }
    }
}

@Composable
fun LoadingScreen() {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        MascotPlaceholder(size = 120.dp)
        Title("Arabe à la maison", Modifier.padding(top = 8.dp), color = Palette.greenDark, size = 28)
        CircularProgressIndicator(Modifier.padding(top = 24.dp), color = Palette.green, strokeWidth = 5.dp)
    }
}

@Composable
fun ErrorScreen(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        MascotPlaceholder(size = 120.dp)
        Title("Impossible de charger les leçons", Modifier.padding(top = 8.dp).widthIn(max = 420.dp), size = 24, align = TextAlign.Center)
        Muted("Ta progression est en sécurité. Réessaie dans un instant ; si ça continue, ferme et rouvre l'appli.", Modifier.padding(top = 8.dp).widthIn(max = 420.dp), align = TextAlign.Center)
        if (message.isNotBlank()) Muted(message, Modifier.padding(top = 6.dp).widthIn(max = 420.dp), size = 13, align = TextAlign.Center, color = Palette.ink3)
        ChunkyButton("Réessayer", onRetry, Modifier.padding(top = 18.dp), kind = ButtonKind.GREEN)
    }
}

@Composable
private fun AppNav(app: AppController) {
    val nav = rememberNavController()
    val reduce = LocalReduceMotion.current
    val start = remember { if (app.state.value.me != null) "home" else "profiles" }
    val enter: () -> EnterTransition = { if (reduce) fadeIn(tween(120)) else slideInHorizontally(tween(260)) { it / 6 } + fadeIn(tween(260)) }
    val exit: () -> ExitTransition = { if (reduce) fadeOut(tween(120)) else fadeOut(tween(160)) }
    val back: () -> ExitTransition = { if (reduce) fadeOut(tween(120)) else slideOutHorizontally(tween(220)) { it / 6 } + fadeOut(tween(220)) }
    NavHost(
        nav, startDestination = start,
        enterTransition = { enter() }, exitTransition = { exit() },
        popEnterTransition = { if (reduce) fadeIn(tween(120)) else fadeIn(tween(220)) }, popExitTransition = { back() },
    ) {
        composable("profiles") {
            ProfilesScreen(
                onPicked = { nav.navigate("home") { popUpTo("profiles") { inclusive = true } } },
                onParent = { app.requirePin { nav.navigate("parent") } },
            )
        }
        composable("home") {
            HomeScreen(
                onLesson = { id -> nav.navigate("lesson/$id") },
                onPractice = { nav.navigate("practice") },
                onSwitch = {
                    app.launch { app.repo.select(null) }
                    nav.navigate("profiles") { popUpTo("home") { inclusive = true } }
                },
                onParent = { app.requirePin { nav.navigate("parent") } },
                onAbc = { k -> nav.navigate("abc/$k") },
                onFlash = { nav.navigate("abc-flash") },
            )
        }
        composable("abc/{${LessonViewModel.ARG_ABC}}", arguments = listOf(navArgument(LessonViewModel.ARG_ABC) { type = NavType.IntType })) { e ->
            AlphabetLessonScreen(step = e.arguments?.getInt(LessonViewModel.ARG_ABC) ?: 0, onExit = { nav.popBackStack() })
        }
        composable("abc-flash") { AlphabetFlashScreen(onExit = { nav.popBackStack() }) }
        composable("lesson/{nodeId}", arguments = listOf(navArgument("nodeId") { type = NavType.StringType })) { e ->
            LessonScreen(nodeId = e.arguments?.getString("nodeId"), practice = false, onExit = { nav.popBackStack() })
        }
        composable("practice") { LessonScreen(nodeId = null, practice = true, onExit = { nav.popBackStack() }) }
        composable("parent") { ParentScreen(onClose = { nav.popBackStack() }) }
    }
}

/** Fête (défi validé) : confettis et carte qui apparaît. */
@Composable
private fun CelebrationOverlay(app: AppController) {
    val c = app.celebration ?: return
    LaunchedEffect(c) { kotlinx.coroutines.delay(2800); if (app.celebration == c) app.celebration = null }
    Box(Modifier.fillMaxSize()) {
        Confetti()
        Box(Modifier.align(Alignment.Center)) {
            io.github.wael3rd.arabemaison.ui.common.AppCard(Modifier.widthIn(max = 320.dp).padding(24.dp), border = Palette.gold) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    MascotPlaceholder(size = 80.dp)
                    Title(c.title, size = 22, align = TextAlign.Center)
                    Muted("⚡ +${c.xp} XP", align = TextAlign.Center, size = 18)
                }
            }
        }
    }
}
