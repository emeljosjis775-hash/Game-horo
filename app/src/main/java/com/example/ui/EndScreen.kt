package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.engine.GameHudSnapshot
import com.example.engine.MatchPhase
import com.example.ui.theme.FogBorder
import com.example.ui.theme.LanternAmber
import com.example.ui.theme.LanternAmberBright
import com.example.ui.theme.MistText
import com.example.ui.theme.MistTextMuted
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RitualCrimsonBright
import com.example.ui.theme.SafeEmerald

@Composable
fun EndScreen(
    snapshot: GameHudSnapshot,
    onPlayAgain: () -> Unit,
    onReturnMenu: () -> Unit
) {
    BackHandler { onReturnMenu() }
    val victory = snapshot.phase == MatchPhase.VICTORY
    val accent = if (victory) SafeEmerald else RitualCrimsonBright
    val mins = snapshot.elapsedSec / 60
    val secs = snapshot.elapsedSec % 60

    Box(
        modifier = Modifier.fillMaxSize().background(ObsidianBg.copy(alpha = 0.96f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ObsidianSurface,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.widthIn(min = 380.dp, max = 560.dp)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    if (victory) "SELAMAT DARI KUTUKAN" else "TERTELAN KABUT KELAM",
                    style = MaterialTheme.typography.displayMedium,
                    color = accent
                )
                Text(
                    if (victory) {
                        "Ritual penutup selesai. Desa Kelam akhirnya terbebas dari kegelapan."
                    } else {
                        "Entitas pemburu berhasil menangkapmu sebelum ritual selesai."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MistTextMuted
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    StatBadge("Waktu", "%02d:%02d".format(mins, secs))
                    StatBadge("Jimat", "${snapshot.relicsCollected}/3")
                    StatBadge("Zona", "${snapshot.zonesVisitedCount}/6")
                    StatBadge("Catatan", "${snapshot.loreFound}/2")
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onPlayAgain,
                        colors = ButtonDefaults.buttonColors(containerColor = LanternAmber, contentColor = ObsidianBg),
                        modifier = Modifier.height(48.dp).testTag("end_play_again_button")
                    ) {
                        Text("MAIN LAGI", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onReturnMenu,
                        border = BorderStroke(1.dp, FogBorder),
                        modifier = Modifier.height(48.dp).testTag("end_menu_button")
                    ) {
                        Text("MENU UTAMA", style = MaterialTheme.typography.labelLarge, color = MistText)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(label: String, value: String) {
    Surface(
        color = ObsidianBg,
        border = BorderStroke(1.dp, FogBorder),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = LanternAmberBright)
            Spacer(modifier = Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MistTextMuted)
        }
    }
}
