package io.github.wael3rd.arabemaison.ui.parent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.ui.AppController
import io.github.wael3rd.arabemaison.ui.PinMode
import io.github.wael3rd.arabemaison.ui.PinRequest
import io.github.wael3rd.arabemaison.ui.common.AppDialog
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.common.DialogButtons
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.common.Title
import io.github.wael3rd.arabemaison.ui.common.findActivity
import io.github.wael3rd.arabemaison.ui.common.pressable
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette

/** Demande ou création du code parent (une seule fenêtre pour toute l'appli). */
@Composable
fun PinDialog(app: AppController) {
    val req = app.pinRequest ?: return
    key(req) { PinDialogContent(app, req) }
}

@Composable
private fun PinDialogContent(app: AppController, req: PinRequest) {
    val creating = req.mode == PinMode.CREATE
    var code by remember { mutableStateOf("") }
    var code2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var forgot by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val cancel = { app.pinRequest = null; req.onCancel?.invoke(); Unit }
    val submit: () -> Unit = {
        if (creating) app.launch {
            val e = app.createPin(code, code2)
            if (e != null) error = e else { app.pinRequest = null; req.onOk() }
        } else if (app.checkPin(code)) { app.pinRequest = null; req.onOk() }
        else { code = ""; error = "Code incorrect" }
    }

    if (forgot) { ForgotDialog(app, req, onBack = { forgot = false }); return }
    AppDialog(cancel) {
        Title("🔒 ${if (creating) "Choisis un code parent" else "Code parent"}", size = 22)
        Muted(if (creating) "Il protège l'espace parent et la validation des défis. 4 chiffres ou plus." else "Réservé à papa !")
        val kb = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = if (creating) ImeAction.Next else ImeAction.Done)
        OutlinedTextField(
            code, { code = it.filter(Char::isDigit); error = null }, singleLine = true, isError = error != null,
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = kb,
            keyboardActions = KeyboardActions(onDone = { submit() }),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 28.sp, textAlign = TextAlign.Center, letterSpacing = 6.sp, fontFamily = AppFonts.latin),
            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("pin-field"), shape = RoundedCornerShape(14.dp),
            placeholder = { Text("Code", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        )
        if (creating) OutlinedTextField(
            code2, { code2 = it.filter(Char::isDigit); error = null }, singleLine = true, isError = error != null,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 22.sp, textAlign = TextAlign.Center, fontFamily = AppFonts.latin),
            placeholder = { Text("Confirme le code", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            modifier = Modifier.fillMaxWidth().testTag("pin-confirm"), shape = RoundedCornerShape(14.dp),
        )
        error?.let { Text(it, color = Palette.redDark, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, modifier = Modifier.testTag("pin-error")) }
        DialogButtons {
            ChunkyButton("Annuler", cancel, kind = ButtonKind.GHOST, small = true)
            ChunkyButton("Valider", submit, small = true, modifier = Modifier.testTag("pin-ok"))
        }
        if (!creating) Text(
            "Code oublié ?", Modifier.fillMaxWidth().pressable({ forgot = true }).padding(top = 4.dp),
            color = Palette.blueDark, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, textAlign = TextAlign.Center,
        )
    }
}

/** Code oublié : avec le compte Google connecté, on revérifie l'identité puis on choisit un nouveau code. */
@Composable
private fun ForgotDialog(app: AppController, req: PinRequest, onBack: () -> Unit) {
    val status by app.account.status.collectAsState()
    val ctx = LocalContext.current
    val connected = status.user != null
    AppDialog(onBack) {
        Title("🔑 Code oublié", size = 22)
        if (connected) {
            Muted("Pour prouver que tu es le parent, Google va revérifier le compte ${status.user?.email}. Ensuite tu pourras choisir un nouveau code. Rien n'est effacé.")
            DialogButtons {
                ChunkyButton("Retour", onBack, kind = ButtonKind.GHOST, small = true)
                ChunkyButton("Vérifier avec Google", {
                    val act = ctx.findActivity()
                    if (act == null) app.toast("Vérification impossible ici")
                    else app.launch {
                        if (app.account.reauthenticate(act)) {
                            val old = app.state.value.pinHash
                            app.repo.setPinHash(null)
                            app.pinRequest = PinRequest(PinMode.CREATE, onOk = { app.toast("Nouveau code enregistré"); req.onOk() }, onCancel = { app.launch { app.repo.setPinHash(old) } })
                        } else app.toast("Vérification Google annulée")
                    }
                }, small = true, modifier = Modifier.testTag("forgot-google"))
            }
        } else {
            Muted("Le code ne peut être réinitialisé qu'avec le compte Google de la famille, connecté sur cet appareil. Il n'est pas connecté ici.")
            Muted("Si un autre appareil de la famille est connecté, change le code là-bas : il arrivera ici à la prochaine synchro. Tu peux aussi te connecter une fois que le code est retrouvé.")
            DialogButtons { ChunkyButton("Retour", onBack, small = true) }
        }
    }
}
