package com.example.companion2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Modalità 3D settings. Betty asked to enable it, so the persisted default is ON.
 * Turning it off keeps the approved 2D Lab mask; Orbit original remains selectable
 * in the existing face-choice section. Settings.kt remains persistence owner.
 */
@Composable
fun RobottinoLab3dSettingsSection(
    settings: Lab3dSettings,
    onSettingsChange: (Lab3dSettings) -> Unit,
    onPreviewFace: () -> Unit = {}
) {
    val current = settings.normalized()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Modalità 3D", fontSize = 17.sp)
        Text(
            "Personaggio intero grande in primo piano. Volto, emozioni ed effetti restano dentro la maschera/schermo.",
            fontSize = 13.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (current.enabled) {
                Button(onClick = { onSettingsChange(current.copy(enabled = true)) }) {
                    Text("3D attiva")
                }
                OutlinedButton(onClick = { onSettingsChange(current.copy(enabled = false)) }) {
                    Text("Maschera 2D")
                }
            } else {
                OutlinedButton(onClick = { onSettingsChange(current.copy(enabled = true)) }) {
                    Text("3D attiva")
                }
                Button(onClick = { onSettingsChange(current.copy(enabled = false)) }) {
                    Text("Maschera 2D")
                }
            }
            OutlinedButton(onClick = onPreviewFace) {
                Text("Anteprima")
            }
        }
    }
}
