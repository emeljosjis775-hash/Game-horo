package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.GameSettings
import com.example.data.GraphicsQuality
import com.example.ui.theme.FogBorder
import com.example.ui.theme.LanternAmber
import com.example.ui.theme.LanternAmberBright
import com.example.ui.theme.MistText
import com.example.ui.theme.MistTextMuted
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh

@Composable
fun SettingsDialog(
    initial: GameSettings,
    onSave: (GameSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var quality by remember { mutableStateOf(initial.quality) }
    var sens by remember { mutableFloatStateOf(initial.lookSensitivity) }
    var master by remember { mutableFloatStateOf(initial.masterVolume) }
    var music by remember { mutableFloatStateOf(initial.musicVolume) }
    var sfx by remember { mutableFloatStateOf(initial.sfxVolume) }
    var name by remember { mutableStateOf(initial.displayName) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = ObsidianSurface,
            border = BorderStroke(1.dp, FogBorder),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "PENGATURAN",
                    style = MaterialTheme.typography.headlineLarge,
                    color = LanternAmberBright
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    label = { Text("Nama Pemain") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_name_input")
                )

                Text("Kualitas Grafis 3D", style = MaterialTheme.typography.titleMedium, color = MistText)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GraphicsQuality.entries.forEach { preset ->
                        FilterChip(
                            selected = quality == preset,
                            onClick = { quality = preset },
                            label = { Text(preset.label, style = MaterialTheme.typography.labelLarge) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LanternAmber.copy(alpha = 0.24f),
                                selectedLabelColor = LanternAmberBright,
                                containerColor = ObsidianSurfaceHigh,
                                labelColor = MistTextMuted
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = quality == preset,
                                borderColor = FogBorder,
                                selectedBorderColor = LanternAmber
                            ),
                            modifier = Modifier.testTag("gfx_${preset.name.lowercase()}")
                        )
                    }
                }

                LabeledSlider("Sensitivitas Kamera", sens, 0.4f..2.2f, "${(sens * 100).toInt()}%") { sens = it }
                LabeledSlider("Volume Utama", master, 0f..1f, "${(master * 100).toInt()}%") { master = it }
                LabeledSlider("Musik Atmosfer", music, 0f..1f, "${(music * 100).toInt()}%") { music = it }
                LabeledSlider("Efek Suara 3D", sfx, 0f..1f, "${(sfx * 100).toInt()}%") { sfx = it }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("settings_cancel_button")
                    ) {
                        Text("Batal")
                    }
                    Spacer(modifier = Modifier.padding(horizontal = 6.dp))
                    Button(
                        onClick = {
                            onSave(
                                GameSettings(
                                    quality = quality,
                                    lookSensitivity = sens,
                                    masterVolume = master,
                                    musicVolume = music,
                                    sfxVolume = sfx,
                                    displayName = name.trim().ifBlank { "Penjelajah" }
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LanternAmber,
                            contentColor = ObsidianBg
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("settings_save_button")
                    ) {
                        Text("Simpan", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    readout: String,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MistText)
            Text(readout, style = MaterialTheme.typography.labelMedium, color = LanternAmberBright)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = LanternAmber,
                activeTrackColor = LanternAmber,
                inactiveTrackColor = FogBorder
            )
        )
    }
}
