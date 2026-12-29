package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GameRoom
import com.example.data.QuickChatType
import com.example.data.RoomMessage
import com.example.data.RoomPlayer
import com.example.engine.DifficultyMode
import com.example.ui.theme.FogBorder
import com.example.ui.theme.LanternAmber
import com.example.ui.theme.LanternAmberBright
import com.example.ui.theme.MistText
import com.example.ui.theme.MistTextMuted
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SpectralTealBright

@Composable
fun RoomWaitingScreen(
    room: GameRoom,
    members: List<RoomPlayer>,
    messages: List<RoomMessage>,
    currentUserId: String,
    onToggleReady: (Boolean) -> Unit,
    onChangeDifficulty: (DifficultyMode) -> Unit,
    onStartMatch: () -> Unit,
    onSendQuickChat: (QuickChatType, String) -> Unit,
    onLeave: () -> Unit
) {
    BackHandler { onLeave() }

    val context = LocalContext.current
    val isHost = room.hostId == currentUserId
    val myMember = members.firstOrNull { it.userId == currentUserId }
    val myReady = myMember?.ready ?: false
    val allReady = members.isNotEmpty() && members.all { it.ready || it.userId == room.hostId }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top bar with Room Code + Share Invite Friends button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onLeave, modifier = Modifier.testTag("room_leave_button")) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MistText
                        )
                    }
                    Column {
                        Text(room.name, style = MaterialTheme.typography.headlineLarge, color = LanternAmberBright)
                        Text(
                            if (room.privateRoom) "Room Privat • Maks ${room.maxPlayers} Pemain" else "Room Publik • Maks ${room.maxPlayers} Pemain",
                            style = MaterialTheme.typography.labelSmall,
                            color = MistTextMuted
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = ObsidianSurfaceHigh,
                        border = BorderStroke(1.dp, LanternAmber),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            "KODE: ${room.code}",
                            style = MaterialTheme.typography.labelMedium,
                            color = LanternAmberBright,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Gabung ke room Desa Kelam (${room.name})! Gunakan kode: ${room.code}"
                                )
                            }
                            context.startActivity(Intent.createChooser(share, "Undang Teman"))
                        },
                        modifier = Modifier.height(48.dp).testTag("invite_friends_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.lobby_invite))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Player slots
                Surface(
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, FogBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(0.55f).fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Pemain (${members.size}/${room.maxPlayers})", style = MaterialTheme.typography.titleLarge, color = MistText)
                            val maxSlots = room.maxPlayers.toInt().coerceIn(2, 4)
                            for (i in 0 until maxSlots) {
                                val player = members.getOrNull(i)
                                Surface(
                                    color = ObsidianSurfaceHigh,
                                    border = BorderStroke(
                                        1.dp,
                                        if (player?.ready == true) SafeEmerald else FogBorder
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                if (player?.userId == room.hostId) Icons.Filled.Star else Icons.Filled.Person,
                                                contentDescription = null,
                                                tint = if (player == null) MistTextMuted else LanternAmber,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                player?.displayName ?: "Menunggu pemain...",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (player == null) MistTextMuted else MistText
                                            )
                                        }
                                        if (player != null) {
                                            val isPlayerHost = player.userId == room.hostId
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (player.ready || isPlayerHost) {
                                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SafeEmerald, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                }
                                                Text(
                                                    when {
                                                        isPlayerHost -> "HOST"
                                                        player.ready -> "SIAP"
                                                        else -> "MENUNGGU"
                                                    },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (player.ready || isPlayerHost) SafeEmerald else MistTextMuted
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Difficulty & Ready / Start controls
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isHost) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    DifficultyMode.entries.forEach { d ->
                                        FilterChip(
                                            selected = room.difficulty == d.name,
                                            onClick = { onChangeDifficulty(d) },
                                            label = { Text(d.displayName) }
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onToggleReady(myReady) },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("ready_toggle_button")
                                ) {
                                    Text(if (myReady) stringResource(R.string.lobby_not_ready) else stringResource(R.string.lobby_ready))
                                }
                                if (isHost) {
                                    Button(
                                        onClick = onStartMatch,
                                        enabled = allReady,
                                        colors = ButtonDefaults.buttonColors(containerColor = LanternAmber, contentColor = ObsidianBg),
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("start_match_button")
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(stringResource(R.string.lobby_start_game).uppercase())
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick Chat Panel
                Surface(
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, FogBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(0.45f).fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Quick Chat Tim", style = MaterialTheme.typography.titleMedium, color = SpectralTealBright)
                        LazyColumn(
                            modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                Surface(
                                    color = ObsidianSurfaceHigh,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(msg.senderName, style = MaterialTheme.typography.labelSmall, color = LanternAmber)
                                        Text(msg.text, style = MaterialTheme.typography.bodyMedium, color = MistText)
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(QuickChatType.HELP, QuickChatType.KEY, QuickChatType.RITUAL).forEach { qt ->
                                OutlinedButton(
                                    onClick = { onSendQuickChat(qt, qt.presetText) },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text(qt.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
