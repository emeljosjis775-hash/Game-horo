package com.example.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.engine.DifficultyMode
import com.example.ui.theme.FogBorder
import com.example.ui.theme.LanternAmber
import com.example.ui.theme.LanternAmberBright
import com.example.ui.theme.MistText
import com.example.ui.theme.MistTextMuted
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RitualCrimson
import com.example.ui.theme.SpectralTealBright

@Composable
fun TitleScreen(
    soloDifficulty: DifficultyMode,
    onSelectDifficulty: (DifficultyMode) -> Unit,
    signedInEmail: String?,
    displayName: String,
    isAuthLoading: Boolean,
    authError: String?,
    onPlaySolo: () -> Unit,
    onOpenMultiplayer: () -> Unit,
    onSignInGoogle: () -> Unit,
    onSignOut: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_hero_village_1798532856892)
    } else null

    val infinite = rememberInfiniteTransition(label = "fog_drift")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse),
        label = "drift"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Full-bleed atmospheric village hero artwork
        AsyncImage(
            model = R.drawable.img_hero_village_1798532856892,
            contentDescription = stringResource(R.string.cd_hero_bg),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Subtle animated fog wisps + dark left vignette for readable typography
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x285B7388), Color.Transparent),
                    center = Offset(w * (0.25f + drift * 0.25f), h * 0.72f),
                    radius = w * 0.42f
                ),
                radius = w * 0.42f,
                center = Offset(w * (0.25f + drift * 0.25f), h * 0.72f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x22CF3A3A), Color.Transparent),
                    center = Offset(w * 0.88f, h * 0.55f),
                    radius = w * 0.28f
                ),
                radius = w * 0.28f,
                center = Offset(w * 0.88f, h * 0.55f)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to ObsidianBg.copy(alpha = 0.94f),
                        0.48f to ObsidianBg.copy(alpha = 0.76f),
                        1f to ObsidianBg.copy(alpha = 0.18f)
                    )
                )
        )

        // Safe-area foreground content (landscape two-column layout)
        Row(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 28.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left column: Title + Primary Actions
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 460.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    color = RitualCrimson.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, RitualCrimson.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.app_subtitle).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = LanternAmberBright,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "DESA KELAM",
                    style = MaterialTheme.typography.displayLarge,
                    color = MistText
                )

                Text(
                    text = "Enam zona terbengkalai. Tiga entitas pemburu. Bertahan hidup bersama 1–4 pemain.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MistTextMuted
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Difficulty selector pills for Solo mode
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DifficultyMode.entries.forEach { mode ->
                        FilterChip(
                            selected = soloDifficulty == mode,
                            onClick = { onSelectDifficulty(mode) },
                            label = {
                                Text(
                                    mode.displayName,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LanternAmber.copy(alpha = 0.22f),
                                selectedLabelColor = LanternAmberBright,
                                containerColor = ObsidianSurface.copy(alpha = 0.72f),
                                labelColor = MistTextMuted
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = soloDifficulty == mode,
                                borderColor = FogBorder,
                                selectedBorderColor = LanternAmber
                            ),
                            modifier = Modifier.testTag("diff_chip_${mode.name.lowercase()}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Main action buttons
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onPlaySolo,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LanternAmber,
                            contentColor = ObsidianBg
                        ),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("play_solo_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.menu_play_solo).uppercase(),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenMultiplayer,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, SpectralTealBright),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = ObsidianSurface.copy(alpha = 0.78f),
                            contentColor = SpectralTealBright
                        ),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("play_multiplayer_button")
                    ) {
                        Icon(Icons.Filled.Groups, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.menu_play_multiplayer).uppercase(),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Right column: Account card & Settings button anchored cleanly
            Column(
                modifier = Modifier.fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, FogBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.widthIn(min = 210.dp, max = 270.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (signedInEmail != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Filled.AccountCircle,
                                        contentDescription = null,
                                        tint = LanternAmber,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MistText,
                                            maxLines = 1
                                        )
                                        Text(
                                            signedInEmail,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MistTextMuted,
                                            maxLines = 1
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onSignOut,
                                    modifier = Modifier.testTag("sign_out_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Logout,
                                        contentDescription = stringResource(R.string.auth_sign_out),
                                        tint = MistTextMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        } else {
                            Text(
                                "Mode Online",
                                style = MaterialTheme.typography.titleMedium,
                                color = MistText
                            )
                            Text(
                                "Masuk dengan Google untuk bermain multiplayer 2–4 pemain.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistTextMuted
                            )
                            Button(
                                onClick = onSignInGoogle,
                                enabled = !isAuthLoading,
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MistText,
                                    contentColor = ObsidianBg
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("google_sign_in_button")
                            ) {
                                if (isAuthLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = ObsidianBg
                                    )
                                } else {
                                    Text(
                                        stringResource(R.string.auth_sign_in_google),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                            if (authError != null) {
                                Text(
                                    authError,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, FogBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = ObsidianSurface.copy(alpha = 0.78f),
                        contentColor = MistText
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("open_settings_button")
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.menu_settings),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
