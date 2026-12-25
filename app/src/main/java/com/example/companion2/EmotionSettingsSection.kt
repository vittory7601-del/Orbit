package com.example.companion2

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Compact emotional-system settings for the existing Orbit settings page.
 *
 * State is passed in and every change is reported through [onSettingsChange], so Settings.kt
 * remains the single persistence owner. Preview callbacks are explicit user actions; the
 * caller closes settings and shows the chosen state on the eyes.
 */
@Composable
fun EmotionSettingsSection(
    settings: EmotionSettingsState,
    onSettingsChange: (EmotionSettingsState) -> Unit,
    onPreviewEmotion: (Emotion) -> Unit,
    onPreviewOperationalState: (OperationalState) -> Unit
) {
    val current = settings.normalized()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text("Sistema emozionale", fontSize = 17.sp)
                Text(
                    "Emozioni, transizioni e piccoli comportamenti spontanei.",
                    fontSize = 13.sp
                )
            }
            Switch(
                checked = current.enabled,
                onCheckedChange = { onSettingsChange(current.copy(enabled = it)) }
            )
        }

        Text(
            "Intensità animazioni: ${(current.animationIntensity * 100).roundToInt()}%",
            fontSize = 15.sp
        )
        Slider(
            value = current.animationIntensity,
            onValueChange = { onSettingsChange(current.copy(animationIntensity = it)) },
            valueRange = 0f..1.5f,
            enabled = current.enabled
        )

        Text(
            "Movimenti spontanei: ${(current.spontaneousFrequency * 100).roundToInt()}%",
            fontSize = 15.sp
        )
        Slider(
            value = current.spontaneousFrequency,
            onValueChange = { onSettingsChange(current.copy(spontaneousFrequency = it)) },
            valueRange = 0f..1f,
            enabled = current.enabled
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text("Suoni emozionali", fontSize = 16.sp)
                Text("Piccoli suoni sintetizzati, disattivabili.", fontSize = 13.sp)
            }
            Switch(
                checked = current.soundsEnabled,
                onCheckedChange = { onSettingsChange(current.copy(soundsEnabled = it)) },
                enabled = current.enabled
            )
        }

        Text("Anteprima emozioni", fontSize = 16.sp)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Emotion.entries.forEach { emotion ->
                OutlinedButton(
                    onClick = { onPreviewEmotion(emotion) },
                    enabled = current.enabled
                ) {
                    Text(emotion.italianLabel)
                }
            }
        }

        Text("Anteprima stati", fontSize = 16.sp)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OperationalState.entries
                .filter { it != OperationalState.IDLE }
                .forEach { state ->
                    Button(
                        onClick = { onPreviewOperationalState(state) },
                        enabled = current.enabled
                    ) {
                        Text(state.italianLabel)
                    }
                }
        }
    }
}
