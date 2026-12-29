package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.GameRoom
import com.example.data.UiState
import com.example.engine.DifficultyMode
import com.example.ui.theme.FogBorder
import com.example.ui.theme.LanternAmber
import com.example.ui.theme.LanternAmberBright
import com.example.ui.theme.MistText
import com.example.ui.theme.MistTextMuted
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.RitualCrimsonBright
import com.example.ui.theme.SpectralTealBright

@Composable
fun LobbyScreen(
    displayName: String,
    publicRoomsState: UiState<List<GameRoom>>,
    myRoomsState: UiState<List<GameRoom>>,
    busy: Boolean,
    errorMessage: String?,
    onCreateRoom: (name: String, privateRoom: Boolean, maxPlayers: Int, difficulty: DifficultyMode) -> Unit,
    onJoinCode: (String) -> Unit,
    onResumeRoom: (String) -> Unit,
    onDeleteRoom: (GameRoom) -> Unit,
    onClearError: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    var roomName by remember { mutableStateOf("Desa $displayName") }
    var isPrivate by remember { mutableStateOf(false) }
    var maxPlayers by remember { mutableIntStateOf(4) }
    var difficulty by remember { mutableStateOf(DifficultyMode.NORMAL) }
    var joinCode by remember { mutableStateOf("") }

    val hasActiveRoom = (myRoomsState as? UiState.Success)?.data?.isNotEmpty() == true

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_lobby_ritual_1798532856630)
    } else null

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        AsyncImage(
            model = R.drawable.img_lobby_ritual_1798532856630,
            contentDescription = stringResource(R.string.cd_lobby_bg),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(ObsidianBg.copy(alpha = 0.85f), ObsidianBg.copy(alpha = 0.92f))
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("lobby_back_button")) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MistText
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.lobby_title).uppercase(),
                        style = MaterialTheme.typography.headlineLarge,
                        color = LanternAmberBright
                    )
                }
                if (errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.clickable { onClearError() }
                    ) {
                        Text(
                            errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // LEFT: Create Room (locked while user already owns/sits in an active room) + Join by Code
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, FogBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Buat Room Baru", style = MaterialTheme.typography.titleLarge, color = MistText)
                        OutlinedTextField(
                            value = roomName,
                            onValueChange = { roomName = it.take(32) },
                            label = { Text("Nama Room") },
                            singleLine = true,
                            enabled = !hasActiveRoom,
                            modifier = Modifier.fillMaxWidth().testTag("create_room_name_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(2, 3, 4).forEach { count ->
                                    FilterChip(
                                        selected = maxPlayers == count,
                                        onClick = { maxPlayers = count },
                                        enabled = !hasActiveRoom,
                                        label = { Text("${count}P") },
                                        modifier = Modifier.testTag("max_players_$count")
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Privat", style = MaterialTheme.typography.bodyMedium, color = MistTextMuted)
                                Spacer(modifier = Modifier.width(6.dp))
                                Switch(
                                    checked = isPrivate,
                                    onCheckedChange = { isPrivate = it },
                                    enabled = !hasActiveRoom,
                                    modifier = Modifier.testTag("private_room_switch")
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DifficultyMode.entries.forEach { d ->
                                FilterChip(
                                    selected = difficulty == d,
                                    onClick = { difficulty = d },
                                    enabled = !hasActiveRoom,
                                    label = { Text(d.displayName, style = MaterialTheme.typography.labelMedium) }
                                )
                            }
                        }

                        Button(
                            onClick = { onCreateRoom(roomName, isPrivate, maxPlayers, difficulty) },
                            enabled = !busy && !hasActiveRoom,
                            colors = ButtonDefaults.buttonColors(containerColor = LanternAmber, contentColor = ObsidianBg),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_room_button")
                        ) {
                            if (busy) {
                                CircularProgressIndicator(Modifier.size(18.dp), color = ObsidianBg, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (hasActiveRoom) "MASIH ADA ROOM AKTIF" else stringResource(R.string.lobby_create_room).uppercase()
                                )
                            }
                        }

                        if (hasActiveRoom) {
                            Text(
                                "Maksimal 1 room aktif per pemain. Lanjutkan atau hapus room Anda di sebelah kanan.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LanternAmberBright
                            )
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = joinCode,
                                onValueChange = { joinCode = it.uppercase().take(6) },
                                label = { Text("Kode Room (Publik/Privat)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("join_code_input")
                            )
                            Button(
                                onClick = { onJoinCode(joinCode) },
                                enabled = !busy && joinCode.length >= 4 && !hasActiveRoom,
                                colors = ButtonDefaults.buttonColors(containerColor = SpectralTealBright, contentColor = ObsidianBg),
                                modifier = Modifier.height(52.dp).testTag("join_code_button")
                            ) {
                                Text("GABUNG")
                            }
                        }
                    }
                }

                // RIGHT: My Active Rooms (with Delete button) & Public Waiting Rooms
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, FogBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxHeight()
                ) {
                    LazyColumn(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Text(
                                stringResource(R.string.lobby_my_rooms),
                                style = MaterialTheme.typography.titleMedium,
                                color = LanternAmberBright
                            )
                        }
                        when (myRoomsState) {
                            is UiState.Loading -> item { Text("Memuat room...", color = MistTextMuted) }
                            is UiState.Error -> item { Text(myRoomsState.message, color = MaterialTheme.colorScheme.error) }
                            is UiState.Success -> {
                                if (myRoomsState.data.isEmpty()) {
                                    item { Text("Belum ada room aktif.", style = MaterialTheme.typography.bodyMedium, color = MistTextMuted) }
                                } else {
                                    items(myRoomsState.data, key = { "my_${it.id}" }) { room ->
                                        RoomListCard(
                                            room = room,
                                            actionLabel = "LANJUT",
                                            onDelete = { onDeleteRoom(room) },
                                            onClick = { onResumeRoom(room.id) }
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.lobby_public_rooms),
                                style = MaterialTheme.typography.titleMedium,
                                color = SpectralTealBright
                            )
                        }
                        when (publicRoomsState) {
                            is UiState.Loading -> item {
                                CircularProgressIndicator(Modifier.size(20.dp), color = SpectralTealBright)
                            }
                            is UiState.Error -> item { Text(publicRoomsState.message, color = MaterialTheme.colorScheme.error) }
                            is UiState.Success -> {
                                if (publicRoomsState.data.isEmpty()) {
                                    item {
                                        Text(
                                            "Belum ada room publik menunggu. Buat room baru untuk mulai!",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MistTextMuted
                                        )
                                    }
                                } else {
                                    items(publicRoomsState.data, key = { "pub_${it.id}" }) { room ->
                                        RoomListCard(
                                            room = room,
                                            actionLabel = "GABUNG",
                                            onDelete = null,
                                            onClick = { onJoinCode(room.code) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoomListCard(
    room: GameRoom,
    actionLabel: String,
    onDelete: (() -> Unit)?,
    onClick: () -> Unit
) {
    Surface(
        color = ObsidianSurfaceHigh,
        border = BorderStroke(1.dp, FogBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    if (room.privateRoom) Icons.Filled.Lock else Icons.Filled.Public,
                    contentDescription = null,
                    tint = if (room.privateRoom) LanternAmber else SpectralTealBright,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(room.name, style = MaterialTheme.typography.titleMedium, color = MistText, maxLines = 1)
                    Text(
                        "${room.code} • ${room.playerCount}/${room.maxPlayers} • ${room.difficulty} • ${room.status}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MistTextMuted
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onDelete != null) {
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_room_${room.code}")) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Hapus Room",
                            tint = RitualCrimsonBright,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Button(
                    onClick = onClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LanternAmber.copy(alpha = 0.2f),
                        contentColor = LanternAmberBright
                    ),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Filled.MeetingRoom, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(actionLabel, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
