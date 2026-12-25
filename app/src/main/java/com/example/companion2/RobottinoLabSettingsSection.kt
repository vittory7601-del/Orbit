package com.example.companion2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Face choice settings: Orbit original eyes or Robottino Lab mask, Lab mode
 * (Semplice/Con viso/Dolce) and Dolce skin palette (Medio default, presets and a
 * custom hex colour). State is passed in; Settings.kt remains persistence owner.
 */
@Composable
fun RobottinoLabSettingsSection(
    settings: LabFaceSettings,
    onSettingsChange: (LabFaceSettings) -> Unit,
    onPreviewFace: () -> Unit = {}
) {
    val current = settings.normalized()
    var customHex by remember(current.customPaletteHex) {
        mutableStateOf(current.customPaletteHex ?: "")
    }
    val customValid = LabSkinPalette.custom(customHex) != null

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Volto", fontSize = 17.sp)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OrbitFaceChoice.entries.forEach { choice ->
                if (choice == current.choice) {
                    Button(onClick = { onSettingsChange(current.copy(choice = choice)) }) {
                        Text(choice.italianLabel)
                    }
                } else {
                    OutlinedButton(onClick = { onSettingsChange(current.copy(choice = choice)) }) {
                        Text(choice.italianLabel)
                    }
                }
            }
        }

        if (current.choice == OrbitFaceChoice.ROBOTTINO_LAB) {
            Text("Maschera Robottino Lab", fontSize = 16.sp)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LabFaceMode.entries.forEach { mode ->
                    if (mode == current.mode) {
                        Button(onClick = { onSettingsChange(current.copy(mode = mode)) }) {
                            Text(mode.italianLabel)
                        }
                    } else {
                        OutlinedButton(onClick = { onSettingsChange(current.copy(mode = mode)) }) {
                            Text(mode.italianLabel)
                        }
                    }
                }
            }

            if (current.mode == LabFaceMode.DOLCE) {
                Text("Palette pelle Dolce (default: Medio)", fontSize = 16.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LabSkinPalette.PRESETS.forEach { preset ->
                        val selected = current.paletteId == preset.id
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.faceArgb))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) Color(0xFF2563EB) else Color.Gray,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        onSettingsChange(
                                            current.copy(
                                                paletteId = preset.id,
                                                customPaletteHex = null
                                            )
                                        )
                                    }
                            )
                            Text(preset.italianLabel, fontSize = 11.sp)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customHex,
                        onValueChange = { customHex = it },
                        label = { Text("Colore personalizzato #rrggbb") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onSettingsChange(
                                current.copy(
                                    paletteId = "personalizzato",
                                    customPaletteHex = customHex.trim().lowercase()
                                )
                            )
                        },
                        enabled = customValid
                    ) {
                        Text("Applica")
                    }
                }
                if (customHex.isNotBlank() && !customValid) {
                    Text("Colore non valido: usa ad esempio #c68642.", fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = {
                        customHex = ""
                        onSettingsChange(
                            current.copy(
                                paletteId = LabSkinPalette.DEFAULT.id,
                                customPaletteHex = null
                            )
                        )
                    }
                ) {
                    Text("Ripristina default Medio")
                }
            }

            OutlinedButton(
                onClick = onPreviewFace,
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Text("Anteprima volto")
            }
        }
    }
}
