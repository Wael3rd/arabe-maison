package io.github.wael3rd.arabemaison.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.sync.SignInResult
import io.github.wael3rd.arabemaison.sync.SyncState
import io.github.wael3rd.arabemaison.ui.AppController
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun formatTime(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofPattern("HH:mm", Locale.FRENCH).format(Instant.ofEpochMilli(ms).atZone(zone))

fun formatDateTime(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofPattern("EEEE d MMMM, HH:mm", Locale.FRENCH).format(Instant.ofEpochMilli(ms).atZone(zone))

/** Connexion Google, protégée par le code parent (comme la PWA). */
@Composable
fun rememberSignIn(app: AppController = LocalApp.current): () -> Unit {
    val ctx = LocalContext.current
    return {
        app.requirePin {
            val act = ctx.findActivity()
            if (act == null) app.toast("Connexion impossible ici")
            else app.launch {
                when (val r = app.account.signIn(act)) {
                    SignInResult.Ok -> app.toast("Connecté : la progression se synchronise ☁️")
                    SignInResult.Cancelled -> app.toast("Connexion annulée")
                    is SignInResult.Failed -> app.toast("Connexion impossible : ${r.message}")
                }
            }
        }
    }
}

/** Ligne d'état de la synchro : touche pour relancer. */
@Composable
fun SyncLine(modifier: Modifier = Modifier, app: AppController = LocalApp.current) {
    val s by app.account.status.collectAsState()
    val user = s.user ?: return
    val txt = when {
        s.state == SyncState.SYNCING -> "☁️ Synchronisation…"
        s.state == SyncState.ERROR -> "⚠️ Synchro impossible pour l'instant"
        s.lastSync > 0 -> "☁️ ${user.email} · synchronisé à ${formatTime(s.lastSync, app.clock.zone())}"
        else -> "☁️ ${user.email}"
    }
    Text(
        txt, modifier.fillMaxWidth().pressable({ app.launch { app.account.syncNow() } }).padding(vertical = 12.dp),
        color = Palette.blueDark, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, textAlign = TextAlign.Center,
    )
}
