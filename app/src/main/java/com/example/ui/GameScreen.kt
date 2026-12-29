package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backpack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.GameSettings
import com.example.data.QuickChatType
import com.example.data.RoomMessage
import com.example.engine.GameHudSnapshot
import com.example.engine.GameSimulation
import com.example.engine.HidingSpotType
import com.example.engine.HorrorGLRenderer
import com.example.engine.ItemType
import com.example.engine.MatchPhase
import com.example.engine.MonsterAIState
import com.example.engine.VoiceActivityMonitor
import com.example.ui.theme.FogBorder
import com.example.ui.theme.LanternAmber
import com.example.ui.theme.LanternAmberBright
import com.example.ui.theme.MistText
import com.example.ui.theme.MistTextMuted
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.RitualCrimson
import com.example.ui.theme.RitualCrimsonBright
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SpectralTealBright
import kotlin.math.sqrt

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun GameScreen(
    sim: GameSimulation,
    settings: GameSettings,
    hudSnapshot: GameHudSnapshot,
    messages: List<RoomMessage>,
    onUpdateSnapshot: (GameHudSnapshot) -> Unit,
    onVoiceActiveChanged: (Boolean) -> Unit,
    onSendQuickChat: (QuickChatType, String) -> Unit,
    onOpenSettings: () -> Unit,
    onMatchFinished: (GameHudSnapshot) -> Unit,
    onExitToMenu: () -> Unit
) {
    val context = LocalContext.current
    var paused by remember { mutableStateOf(false) }
    var showInventory by remember { mutableStateOf(false) }
    var showChat by remember { mutableStateOf(false) }
    var showMissions by remember { mutableStateOf(true) }
    var micEnabled by remember { mutableStateOf(false) }
    var voiceActive by remember { mutableStateOf(false) }
    var customChatText by remember { mutableStateOf("") }

    // Left virtual joystick visual offset
    var joyKnobX by remember { mutableFloatStateOf(0f) }
    var joyKnobY by remember { mutableFloatStateOf(0f) }

    val voiceMonitor = remember {
        VoiceActivityMonitor { active ->
            voiceActive = active
            onVoiceActiveChanged(active)
        }
    }
    DisposableEffect(Unit) {
        onDispose { voiceMonitor.stop() }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micEnabled = voiceMonitor.start()
        } else {
            micEnabled = false
            sim.showToast("Izin mikrofon ditolak.")
        }
    }

    val glRenderer = remember(sim) {
        HorrorGLRenderer(sim, settings.quality) { snap ->
            onUpdateSnapshot(snap)
        }
    }
    LaunchedEffect(settings.quality) {
        glRenderer.quality = settings.quality
    }

    LaunchedEffect(hudSnapshot.phase) {
        if (hudSnapshot.phase != MatchPhase.PLAYING) {
            onMatchFinished(hudSnapshot)
        }
    }

    BackHandler {
        when {
            showInventory -> showInventory = false
            showChat -> showChat = false
            else -> paused = !paused
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        // Real-time 3D OpenGL ES SurfaceView
        AndroidView(
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(2)
                    setRenderer(glRenderer)
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Atmospheric & feedback overlays (Damage, Restrained Jump-Scare, Under-Bed / Wardrobe Hiding)
        if (hudSnapshot.hidden) {
            if (hudSnapshot.hidingType == HidingSpotType.UNDER_BED) {
                // Looking out horizontally underneath bed frame
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to ObsidianBg,
                                0.30f to ObsidianBg.copy(alpha = 0.96f),
                                0.36f to Color.Transparent,
                                0.78f to Color.Transparent,
                                0.95f to ObsidianBg.copy(alpha = 0.78f),
                                1.0f to ObsidianBg
                            )
                        )
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                0.28f to Color.Transparent,
                                0.62f to ObsidianBg.copy(alpha = 0.88f),
                                1.0f to ObsidianBg
                            )
                        )
                )
            }
        }
        if (hudSnapshot.weaponBlastFlash > 0.02f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            0.10f to LanternAmberBright.copy(alpha = (hudSnapshot.weaponBlastFlash * 0.42f).coerceAtMost(0.45f)),
                            0.72f to Color.Transparent
                        )
                    )
            )
        }
        if (hudSnapshot.damageFlash > 0.02f || hudSnapshot.jumpScareFlash > 0.02f) {
            val alpha = maxOf(hudSnapshot.damageFlash * 0.45f, hudSnapshot.jumpScareFlash * 0.65f).coerceAtMost(0.78f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            0.18f to Color.Transparent,
                            1.0f to RitualCrimson.copy(alpha = alpha)
                        )
                    )
            )
        }

        // Subtle center reticle with combat hit-confirm flash
        if (!paused && !hudSnapshot.hidden) {
            val hit = hudSnapshot.hitConfirmFlash
            Canvas(modifier = Modifier.align(Alignment.Center).size(22.dp)) {
                drawCircle(
                    color = if (hit > 0.1f) LanternAmberBright else Color.White.copy(alpha = 0.58f),
                    radius = (2.6f + hit * 1.4f).dp.toPx()
                )
                if (hit > 0.08f) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val s = 6.dp.toPx()
                    val g = 3.dp.toPx()
                    val hc = RitualCrimsonBright.copy(alpha = hit.coerceAtMost(1f))
                    drawLine(hc, Offset(c.x - s, c.y - s), Offset(c.x - g, c.y - g), strokeWidth = 2.dp.toPx())
                    drawLine(hc, Offset(c.x + s, c.y - s), Offset(c.x + g, c.y - g), strokeWidth = 2.dp.toPx())
                    drawLine(hc, Offset(c.x - s, c.y + s), Offset(c.x - g, c.y + g), strokeWidth = 2.dp.toPx())
                    drawLine(hc, Offset(c.x + s, c.y + s), Offset(c.x + g, c.y + g), strokeWidth = 2.dp.toPx())
                }
            }
        }

        // Fullscreen Right-Half Camera Look Drag Pad (placed behind HUD buttons)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(settings.lookSensitivity, paused) {
                    if (paused) return@pointerInput
                    awaitPointerEventScope {
                        var activeId: Long? = null
                        var lastX = 0f
                        var lastY = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val width = size.width
                            for (change in event.changes) {
                                if (activeId == null && change.pressed && change.position.x > width * 0.36f) {
                                    activeId = change.id.value
                                    lastX = change.position.x
                                    lastY = change.position.y
                                } else if (change.id.value == activeId) {
                                    if (!change.pressed) {
                                        activeId = null
                                    } else {
                                        val dx = change.position.x - lastX
                                        val dy = change.position.y - lastY
                                        lastX = change.position.x
                                        lastY = change.position.y
                                        sim.applyLookDelta(dx, dy, settings.lookSensitivity)
                                        change.consume()
                                    }
                                }
                            }
                        }
                    }
                }
        )

        // Safe-Area HUD Layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // --- TOP BAR: Vitals + Zone + Teammates + System Buttons ---
            Row(
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Vitals & Zone
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Surface(
                        color = ObsidianSurface.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, if (hudSnapshot.monsterState == MonsterAIState.CHASE) RitualCrimsonBright else FogBorder),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp).width(165.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(hudSnapshot.zoneName, style = MaterialTheme.typography.labelMedium, color = LanternAmberBright, maxLines = 1)
                            }
                            LinearProgressIndicator(
                                progress = { (hudSnapshot.hp / 100f).coerceIn(0f, 1f) },
                                color = if (hudSnapshot.hp < 35) RitualCrimsonBright else SafeEmerald,
                                trackColor = ObsidianBg,
                                modifier = Modifier.fillMaxWidth().height(6.dp)
                            )
                            LinearProgressIndicator(
                                progress = { (hudSnapshot.stamina / 100f).coerceIn(0f, 1f) },
                                color = LanternAmber,
                                trackColor = ObsidianBg,
                                modifier = Modifier.fillMaxWidth().height(5.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.BatteryChargingFull, contentDescription = null, tint = if (hudSnapshot.battery < 20) RitualCrimsonBright else SpectralTealBright, modifier = Modifier.size(14.dp))
                                    Text("${hudSnapshot.battery}%", style = MaterialTheme.typography.labelSmall, color = MistText)
                                }
                                val m = hudSnapshot.elapsedSec / 60
                                val s = hudSnapshot.elapsedSec % 60
                                Text("%02d:%02d".format(m, s), style = MaterialTheme.typography.labelSmall, color = MistTextMuted)
                            }
                        }
                    }

                    // Collapsible Mission Tracker
                    Surface(
                        color = ObsidianSurface.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, FogBorder),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable { showMissions = !showMissions }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp).widthIn(max = 220.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                if (showMissions) "MISI (Tutup)" else "MISI (${hudSnapshot.relicsCollected}/3 Jimat)",
                                style = MaterialTheme.typography.labelMedium,
                                color = SpectralTealBright
                            )
                            if (showMissions) {
                                hudSnapshot.missions.forEach { ms ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = if (ms.done) SafeEmerald else FogBorder,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            ms.title,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (ms.done) MistTextMuted else if (ms.isSide) LanternAmberBright else MistText,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Center toast / danger alert
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (hudSnapshot.monsterState == MonsterAIState.CHASE && hudSnapshot.nearestMonsterDist < 22f) {
                        Surface(
                            color = RitualCrimson.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                "MONSTER MENGEJAR! (${hudSnapshot.nearestMonsterDist.toInt()}m)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MistText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (hudSnapshot.toastMessage != null) {
                        Surface(
                            color = ObsidianSurface.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, LanternAmber.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                hudSnapshot.toastMessage,
                                style = MaterialTheme.typography.labelMedium,
                                color = MistText,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                    if (hudSnapshot.nearestMonsterMaxHp > 0 && hudSnapshot.nearestMonsterHp > 0) {
                        Surface(
                            color = ObsidianSurface.copy(alpha = 0.86f),
                            border = BorderStroke(1.dp, RitualCrimsonBright.copy(alpha = 0.8f)),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp).width(156.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    "${hudSnapshot.nearestMonsterName.uppercase()} • ${hudSnapshot.nearestMonsterHp}/${hudSnapshot.nearestMonsterMaxHp}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RitualCrimsonBright
                                )
                                LinearProgressIndicator(
                                    progress = { (hudSnapshot.nearestMonsterHp.toFloat() / hudSnapshot.nearestMonsterMaxHp.toFloat()).coerceIn(0f, 1f) },
                                    color = RitualCrimsonBright,
                                    trackColor = ObsidianBg,
                                    modifier = Modifier.fillMaxWidth().height(5.dp).padding(top = 2.dp)
                                )
                            }
                        }
                    }
                    if (hudSnapshot.hidden) {
                        Surface(color = ObsidianSurface.copy(alpha = 0.9f), shape = RoundedCornerShape(6.dp)) {
                            Text(
                                if (hudSnapshot.hidingType == HidingSpotType.UNDER_BED) "BERSEMBUNYI DI KOLONG KASUR" else stringResource(R.string.hud_hidden_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = SpectralTealBright,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Right top: Teammates + Inventory / Chat / Mic / Pause
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (sim.isMultiplayer) {
                            Surface(
                                color = ObsidianSurface.copy(alpha = 0.78f),
                                border = BorderStroke(1.dp, if (voiceActive) LanternAmber else FogBorder),
                                shape = CircleShape
                            ) {
                                IconButton(
                                    onClick = {
                                        if (micEnabled) {
                                            voiceMonitor.stop()
                                            micEnabled = false
                                        } else {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context, Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (granted) {
                                                micEnabled = voiceMonitor.start()
                                            } else {
                                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("hud_mic_button")
                                ) {
                                    Icon(
                                        if (micEnabled) Icons.Filled.Mic else Icons.Filled.MicOff,
                                        contentDescription = stringResource(R.string.cd_mic),
                                        tint = if (voiceActive) LanternAmberBright else if (micEnabled) SafeEmerald else MistTextMuted
                                    )
                                }
                            }
                            Surface(
                                color = ObsidianSurface.copy(alpha = 0.78f),
                                border = BorderStroke(1.dp, FogBorder),
                                shape = CircleShape
                            ) {
                                IconButton(onClick = { showChat = true }, modifier = Modifier.testTag("hud_chat_button")) {
                                    Icon(Icons.Filled.ChatBubble, contentDescription = stringResource(R.string.cd_chat), tint = SpectralTealBright)
                                }
                            }
                        }
                        Surface(
                            color = ObsidianSurface.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, FogBorder),
                            shape = CircleShape
                        ) {
                            IconButton(onClick = { showInventory = true }, modifier = Modifier.testTag("hud_inventory_button")) {
                                Icon(Icons.Filled.Backpack, contentDescription = stringResource(R.string.cd_inventory), tint = LanternAmberBright)
                            }
                        }
                        Surface(
                            color = ObsidianSurface.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, FogBorder),
                            shape = CircleShape
                        ) {
                            IconButton(onClick = { paused = true }, modifier = Modifier.testTag("hud_pause_button")) {
                                Icon(Icons.Filled.Pause, contentDescription = stringResource(R.string.cd_pause), tint = MistText)
                            }
                        }
                    }

                    // Live multiplayer teammate status pills
                    if (hudSnapshot.remotePlayers.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = Alignment.End) {
                            hudSnapshot.remotePlayers.forEach { mate ->
                                Surface(
                                    color = ObsidianSurface.copy(alpha = 0.75f),
                                    border = BorderStroke(1.dp, if (mate.downed) RitualCrimsonBright else if (mate.voiceActive) LanternAmber else FogBorder),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        "${mate.displayName} • ${if (mate.downed) "TUMBANG ${mate.bleedOutSec}d" else "${mate.hp}HP"} • ${mate.distMeters.toInt()}m",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (mate.downed) RitualCrimsonBright else MistText,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // --- BOTTOM LEFT: Virtual Analog Joystick ---
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 8.dp, start = 8.dp)
                    .size(134.dp)
                    .testTag("virtual_joystick")
                    .pointerInput(paused) {
                        if (paused) return@pointerInput
                        awaitPointerEventScope {
                            val maxRadius = size.width * 0.42f
                            var pointerId: Long? = null
                            while (true) {
                                val event = awaitPointerEvent()
                                for (change in event.changes) {
                                    if (pointerId == null && change.pressed) {
                                        pointerId = change.id.value
                                    }
                                    if (change.id.value == pointerId) {
                                        if (!change.pressed) {
                                            pointerId = null
                                            joyKnobX = 0f
                                            joyKnobY = 0f
                                            sim.moveInputX = 0f
                                            sim.moveInputY = 0f
                                        } else {
                                            val cx = size.width / 2f
                                            val cy = size.height / 2f
                                            val dx = change.position.x - cx
                                            val dy = change.position.y - cy
                                            val dist = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
                                            val clamped = dist.coerceAtMost(maxRadius)
                                            val nx = (dx / dist) * (clamped / maxRadius)
                                            val ny = (dy / dist) * (clamped / maxRadius)
                                            joyKnobX = nx * maxRadius
                                            joyKnobY = ny * maxRadius
                                            // Forward is negative screen Y
                                            sim.moveInputX = nx
                                            sim.moveInputY = -ny
                                            change.consume()
                                        }
                                    }
                                }
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val r = size.width * 0.46f
                    drawCircle(ObsidianSurface.copy(alpha = 0.55f), radius = r, center = c)
                    drawCircle(FogBorder.copy(alpha = 0.85f), radius = r, center = c, style = Stroke(2.dp.toPx()))
                    drawCircle(
                        LanternAmber.copy(alpha = 0.88f),
                        radius = 24.dp.toPx(),
                        center = Offset(c.x + joyKnobX, c.y + joyKnobY)
                    )
                }
            }

            // --- BOTTOM CENTER: Context-Sensitive Interact / Revive Button ---
            val prompt = hudSnapshot.prompt
            if (prompt != null) {
                Surface(
                    color = if (prompt.kind == "REVIVE") RitualCrimson else LanternAmber,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 22.dp)
                        .height(50.dp)
                        .clickable { sim.triggerInteract() }
                        .testTag("hud_interact_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.TouchApp, contentDescription = stringResource(R.string.cd_interact), tint = ObsidianBg)
                        Text(prompt.label.uppercase(), style = MaterialTheme.typography.labelLarge, color = ObsidianBg)
                    }
                }
            }

            // --- BOTTOM RIGHT: Weapon Switch + Attack + Action Buttons ---
            Column(
                modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 6.dp, end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End
            ) {
                // Weapon switcher chip (tap to cycle unlocked weapons)
                if (!hudSnapshot.hidden && !hudSnapshot.downed) {
                    Surface(
                        color = ObsidianSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, LanternAmber.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .clickable(enabled = hudSnapshot.unlockedWeapons.size > 1) { sim.cycleWeapon() }
                            .testTag("hud_weapon_switch_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Security, contentDescription = "Senjata", tint = LanternAmberBright, modifier = Modifier.size(16.dp))
                            val suffix = if (hudSnapshot.unlockedWeapons.size > 1) " (${hudSnapshot.unlockedWeapons.size})" else ""
                            Text(
                                "${hudSnapshot.equippedWeapon.displayName}$suffix",
                                style = MaterialTheme.typography.labelMedium,
                                color = MistText
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Attack Button (SERANG)
                    Surface(
                        color = RitualCrimson.copy(alpha = if (hudSnapshot.hidden) 0.35f else 0.92f),
                        border = BorderStroke(1.5.dp, RitualCrimsonBright),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(62.dp)
                            .clickable(enabled = !hudSnapshot.hidden && !hudSnapshot.downed) { sim.attackWithWeapon() }
                            .testTag("hud_attack_button")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Filled.Security, contentDescription = "Serang Monster", tint = MistText, modifier = Modifier.size(20.dp))
                            Text("SERANG", style = MaterialTheme.typography.labelSmall, color = MistText)
                        }
                    }
                    ActionRoundButton(
                        label = "Senter",
                        active = hudSnapshot.flashlightOn,
                        testTag = "hud_flashlight_button",
                        onClick = { sim.toggleFlashlight() }
                    ) {
                        Icon(
                            if (hudSnapshot.flashlightOn) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                            contentDescription = stringResource(R.string.cd_flashlight),
                            tint = if (hudSnapshot.flashlightOn) ObsidianBg else MistText
                        )
                    }
                    ActionRoundButton(
                        label = "Lompat",
                        active = false,
                        testTag = "hud_jump_button",
                        onClick = { sim.requestJump() }
                    ) {
                        Text("↑", style = MaterialTheme.typography.titleLarge, color = MistText)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionRoundButton(
                        label = "Jongkok",
                        active = hudSnapshot.crouching,
                        testTag = "hud_crouch_button",
                        onClick = { sim.toggleCrouch() }
                    ) {
                        Icon(
                            Icons.Filled.VisibilityOff,
                            contentDescription = stringResource(R.string.cd_crouch),
                            tint = if (hudSnapshot.crouching) ObsidianBg else MistText
                        )
                    }
                    ActionRoundButton(
                        label = "Lari",
                        active = hudSnapshot.sprinting,
                        testTag = "hud_sprint_button",
                        onClick = { sim.sprintHeld = !sim.sprintHeld }
                    ) {
                        Icon(
                            Icons.Filled.DirectionsRun,
                            contentDescription = stringResource(R.string.cd_sprint),
                            tint = if (hudSnapshot.sprinting) ObsidianBg else MistText
                        )
                    }
                }
            }

            // Downed bleed-out banner
            if (hudSnapshot.downed) {
                Surface(
                    color = RitualCrimson.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(stringResource(R.string.status_downed), style = MaterialTheme.typography.headlineLarge, color = MistText)
                        Text(
                            "Menunggu rekan menyelamatkan... (${hudSnapshot.bleedOutSec} detik)",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MistText
                        )
                    }
                }
            }
        }

        // --- INVENTORY MODAL ---
        if (showInventory) {
            Dialog(onDismissRequest = { showInventory = false }) {
                Surface(
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, FogBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.widthIn(min = 340.dp, max = 460.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("INVENTARIS TAS", style = MaterialTheme.typography.headlineSmall, color = LanternAmberBright)
                        if (hudSnapshot.inventory.isEmpty()) {
                            Text("Tas masih kosong. Jelajahi desa untuk mencari item.", color = MistTextMuted)
                        } else {
                            hudSnapshot.inventory.groupingBy { it }.eachCount().forEach { (item, count) ->
                                Surface(
                                    color = ObsidianSurfaceHigh,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${item.displayName} x$count", style = MaterialTheme.typography.titleMedium, color = MistText)
                                            Text(item.description, style = MaterialTheme.typography.labelSmall, color = MistTextMuted)
                                        }
                                        if (item == ItemType.BATTERY || item == ItemType.MEDKIT) {
                                            Button(
                                                onClick = { sim.useInventoryItem(item) },
                                                modifier = Modifier.height(48.dp)
                                            ) {
                                                Text("PAKAI")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        OutlinedButton(onClick = { showInventory = false }, modifier = Modifier.align(Alignment.End).height(48.dp)) {
                            Text("Tutup")
                        }
                    }
                }
            }
        }

        // --- QUICK CHAT MODAL ---
        if (showChat) {
            Dialog(onDismissRequest = { showChat = false }) {
                Surface(
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, FogBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.widthIn(min = 380.dp, max = 500.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("QUICK CHAT TIM", style = MaterialTheme.typography.titleLarge, color = SpectralTealBright)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(QuickChatType.HELP, QuickChatType.MONSTER, QuickChatType.KEY, QuickChatType.REVIVE).forEach { qt ->
                                OutlinedButton(
                                    onClick = {
                                        onSendQuickChat(qt, qt.presetText)
                                        showChat = false
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text(qt.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }
                        LazyColumn(modifier = Modifier.height(100.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(messages.takeLast(8), key = { it.id }) { msg ->
                                Text("${msg.senderName}: ${msg.text}", style = MaterialTheme.typography.bodyMedium, color = MistText)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customChatText,
                                onValueChange = { customChatText = it.take(120) },
                                placeholder = { Text("Ketik pesan...") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    if (customChatText.isNotBlank()) {
                                        onSendQuickChat(QuickChatType.CHAT, customChatText)
                                        customChatText = ""
                                        showChat = false
                                    }
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("KIRIM")
                            }
                        }
                    }
                }
            }
        }

        // --- PAUSE OVERLAY ---
        if (paused) {
            Box(
                modifier = Modifier.fillMaxSize().background(ObsidianBg.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, FogBorder),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.width(320.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("PERMAINAN DIJEDA", style = MaterialTheme.typography.headlineSmall, color = LanternAmberBright)
                        Button(
                            onClick = { paused = false },
                            colors = ButtonDefaults.buttonColors(containerColor = LanternAmber, contentColor = ObsidianBg),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_resume_button")
                        ) {
                            Text("LANJUTKAN")
                        }
                        OutlinedButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_settings_button")
                        ) {
                            Text("PENGATURAN GRAFIS")
                        }
                        OutlinedButton(
                            onClick = onExitToMenu,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_exit_button")
                        ) {
                            Text("KELUAR KE MENU", color = RitualCrimsonBright)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionRoundButton(
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        color = if (active) LanternAmber else ObsidianSurface.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, if (active) LanternAmberBright else FogBorder),
        shape = CircleShape,
        modifier = Modifier
            .size(56.dp)
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            content()
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) ObsidianBg else MistTextMuted
            )
        }
    }
}
