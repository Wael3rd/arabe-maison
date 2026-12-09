package io.github.wael3rd.arabemaison.ui.lesson

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * Écran de leçon. CONTRAT : signature figée (la navigation l'appelle).
 * [nodeId] : étape du parcours, ou null avec [practice] = true pour l'entraînement.
 * [onExit] : retour au parcours (leçon finie ou quittée).
 */
@Composable
fun LessonScreen(nodeId: String?, practice: Boolean, onExit: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { // PROVISOIRE
        Button(onClick = onExit) { Text("Leçon $nodeId (provisoire)") }
    }
}
