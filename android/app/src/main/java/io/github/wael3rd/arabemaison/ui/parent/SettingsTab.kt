package io.github.wael3rd.arabemaison.ui.parent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.ui.platform.LocalContext
import io.github.wael3rd.arabemaison.reminders.Reminders
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wael3rd.arabemaison.domain.model.Settings
import io.github.wael3rd.arabemaison.ui.LocalApp
import io.github.wael3rd.arabemaison.ui.common.AppCard
import io.github.wael3rd.arabemaison.ui.common.ButtonKind
import io.github.wael3rd.arabemaison.ui.common.ChunkyButton
import io.github.wael3rd.arabemaison.ui.common.Muted
import io.github.wael3rd.arabemaison.ui.common.Title
import io.github.wael3rd.arabemaison.ui.common.pressable
import io.github.wael3rd.arabemaison.ui.theme.AppFonts
import io.github.wael3rd.arabemaison.ui.theme.Palette

const val TEST_AR = "السَّلامُ عَلَيْكُم، كَيْفَ حالُكَ ؟"
const val TEST_TN = "عسلامة، شنيّة أحوالك ؟"

/** Réglages de l'appareil : voix, vitesse, interrupteurs, taille du texte, objectif, code parent. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab() {
    val app = LocalApp.current
    val st by app.state.collectAsState()
    val s = st.settings
    val voices = remember { app.speaker.voices() }
    fun set(f: (Settings) -> Settings) { app.launch { app.repo.updateSettings(f) } }
    var voiceMenu by remember { mutableStateOf(false) }

    AppCard {
        Title("🔊 Voix arabe", size = 18)
        if (voices.isEmpty()) Muted(
            "Aucune voix arabe trouvée sur cet appareil. Sur Android : Paramètres › Système › Langues › Synthèse vocale (moteur Google), puis ⚙️ › Installer les données vocales › Arabe. Redémarre ensuite l'appli.",
            Modifier.padding(vertical = 8.dp), size = 14,
        ) else Box(Modifier.padding(top = 8.dp)) {
            Text(
                (voices.firstOrNull { it.name == s.voiceName }?.let { "${it.name} (${it.locale})" } ?: "Automatique") + "  ▾",
                Modifier.fillMaxWidth().pressable({ voiceMenu = true }).testTag("voice-select").padding(vertical = 12.dp),
                color = Palette.blueDark, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp,
            )
            DropdownMenu(voiceMenu, { voiceMenu = false }) {
                DropdownMenuItem({ Text("Automatique") }, { set { it.copy(voiceName = "") }; voiceMenu = false })
                voices.forEach { v -> DropdownMenuItem({ Text("${v.name} (${v.locale})${if (v.needsNetwork) " · en ligne" else ""}") }, { set { it.copy(voiceName = v.name) }; voiceMenu = false; app.speaker.speak("مَرْحَباً") }) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
            ChunkyButton("▶️ Tester la voix", { app.speaker.speak(TEST_AR) }, kind = ButtonKind.GHOST, small = true, modifier = Modifier.testTag("test-voice"))
            ChunkyButton("▶️ Tester le tunisien", { app.speaker.speak(TEST_TN) }, kind = ButtonKind.GHOST, small = true)
        }
        SpeedSlider("Vitesse de lecture", s.rate, 0.5f, 1.2f) { v -> set { it.copy(rate = v) } }
        SpeedSlider("Vitesse « doucement » 🐢", s.slowRate, 0.3f, 0.8f) { v -> set { it.copy(slowRate = v) } }
    }
    AppCard {
        Switch("Cœurs", "5 cœurs, un de moins par erreur, un revient toutes les 30 min.", s.hearts, "hearts") { v -> set { it.copy(hearts = v) } }
        Switch("Sons", "", s.sounds, "sounds") { v -> set { it.copy(sounds = v) } }
        Switch("Vibrations", "", s.haptics, "haptics") { v -> set { it.copy(haptics = v) } }
        Switch("Exercices de prononciation (micro)", "Ne fait jamais perdre de cœur.", s.mic, "mic") { v -> set { it.copy(mic = v) } }
        Switch("Lire aussi le tunisien à voix haute", "Voix tunisiennes enregistrées (Farah et Badr) ; voix standard approximative s'il en manque une.", s.speakTn, "speakTn") { v -> set { it.copy(speakTn = v) } }
        Switch("Afficher la lecture en lettres latines", "", s.showLat, "showLat") { v -> set { it.copy(showLat = v) } }
        Switch("Mode karaoké", "Les mots s'allument au fur et à mesure de la lecture.", s.karaoke, "karaoke") { v -> set { it.copy(karaoke = v) } }
        Switch("Débloquer tout le parcours", "Pour sauter des étapes ou suivre le rythme des séances papa.", s.unlockAll, "unlockAll") { v -> set { it.copy(unlockAll = v) } }
        Switch("Animations réduites", "Moins de mouvement à l'écran.", s.reduceMotion, "reduceMotion") { v -> set { it.copy(reduceMotion = v) } }
    }
    AppCard {
        Title("Taille du texte", size = 18)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 6.dp)) {
            listOf(1f to "Normale", 1.15f to "Grande", 1.3f to "Très grande").forEach { (v, l) -> Chip(l, kotlin.math.abs(s.textScale - v) < 0.01f, "scale-$l") { set { it.copy(textScale = v) } } }
        }
        Title("Objectif quotidien", size = 18, modifier = Modifier.padding(top = 12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 6.dp)) {
            listOf(10, 20, 30, 50).forEach { n -> Chip("$n XP par jour", s.dailyGoal == n, "goal-$n") { set { it.copy(dailyGoal = n) } } }
        }
    }
    RemindersSection(s, ::set)
    AppCard {
        ChunkyButton("Changer le code parent", { app.changePin { app.toast("Nouveau code enregistré") } }, kind = ButtonKind.GHOST, small = true, modifier = Modifier.testTag("change-pin"))
    }
}

@Composable
private fun SpeedSlider(label: String, value: Float, min: Float, max: Float, onDone: (Float) -> Unit) {
    var v by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.padding(top = 8.dp)) {
        Muted("$label : ${"%.2f".format(v)}", size = 14)
        Slider(v, { v = it }, valueRange = min..max, onValueChangeFinished = { onDone(v) }, colors = SliderDefaults.colors(thumbColor = Palette.blue, activeTrackColor = Palette.blue))
    }
}

@Composable
private fun Switch(label: String, help: String, on: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().pressable({ onChange(!on) }, role = Role.Switch).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(label, color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            if (help.isNotEmpty()) Muted(help, size = 13)
        }
        androidx.compose.material3.Switch(on, onChange, Modifier.testTag("sw-$tag"), colors = SwitchDefaults.colors(checkedTrackColor = Palette.green))
    }
}

@Composable
private fun Chip(label: String, on: Boolean, tag: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        label,
        Modifier.background(if (on) Palette.blue else Palette.card, shape).border(2.dp, if (on) Palette.blueDark else Palette.line, shape)
            .pressable(onClick, role = Role.RadioButton).padding(horizontal = 14.dp, vertical = 10.dp).testTag(tag),
        color = if (on) Color.White else Palette.ink2, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
    )
}

/** Rappels doux : réglés par le parent, désactivés par défaut. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun RemindersSection(s: Settings, set: ((Settings) -> Settings) -> Unit) {
    val app = LocalApp.current
    val context = LocalContext.current
    val reminders = remember { Reminders(context.applicationContext, app.repo, app.clock) }
    var denied by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        denied = !ok
        set { it.copy(reminders = ok) }
    }
    fun toggle(on: Boolean) {
        if (!on) { denied = false; set { it.copy(reminders = false) }; return }
        if (reminders.canNotify()) { denied = false; set { it.copy(reminders = true) } }
        else if (Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    AppCard {
        Title("🔔 Rappels", size = 18)
        Switch("Un petit rappel par jour", "Une notification douce à l'heure choisie, seulement si personne n'a encore appris aujourd'hui.", s.reminders, "reminders") { toggle(it) }
        if (denied || (s.reminders && !reminders.canNotify())) Muted(
            "Les notifications sont refusées pour l'appli. Tu peux les autoriser dans les paramètres Android de l'appareil.",
            Modifier.padding(vertical = 4.dp).testTag("reminders-denied"), size = 13,
        )
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Heure : %02d h %02d".format(s.reminderHour, s.reminderMinute), Modifier.weight(1f), color = Palette.ink, fontFamily = AppFonts.latin, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            ChunkyButton("Choisir l'heure", { picker = true }, kind = ButtonKind.GHOST, small = true, modifier = Modifier.testTag("reminder-time"))
        }
        Switch("Annoncer les séances", "Le mardi, le jeudi et le samedi, le rappel annonce la séance avec papa.", s.seanceReminders, "seanceReminders") { v -> set { it.copy(seanceReminders = v) } }
        ChunkyButton(
            "🔔 Tester la notification",
            { if (!reminders.sendTest(s)) app.toast("Autorise d'abord les notifications de l'appli") },
            kind = ButtonKind.GHOST, small = true, modifier = Modifier.padding(top = 4.dp).testTag("reminder-test"),
        )
    }
    if (picker) {
        val tp = rememberTimePickerState(s.reminderHour, s.reminderMinute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { picker = false },
            confirmButton = { TextButton({ set { it.copy(reminderHour = tp.hour, reminderMinute = tp.minute) }; picker = false }) { Text("OK") } },
            dismissButton = { TextButton({ picker = false }) { Text("Annuler") } },
            text = { TimePicker(tp) },
        )
    }
}
