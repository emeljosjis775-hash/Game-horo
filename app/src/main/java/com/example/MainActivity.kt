package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.GameSettings
import com.example.data.MultiplayerRepository
import com.example.data.QuickChatType
import com.example.data.RoomCleanupService
import com.example.data.RoomStatus
import com.example.data.SettingsRepository
import com.example.data.attemptAutoSignIn
import com.example.data.authStateFlow
import com.example.data.onGoogleSignInClicked
import com.example.data.signOutUser
import com.example.engine.DifficultyMode
import com.example.engine.GameHudSnapshot
import com.example.engine.GameSimulation
import com.example.engine.MonsterAIState
import com.example.engine.RemotePlayerRender
import com.example.engine.SpatialAudioEngine
import com.example.engine.Vec3
import com.example.ui.EndScreen
import com.example.ui.GameScreen
import com.example.ui.LobbyScreen
import com.example.ui.RoomWaitingScreen
import com.example.ui.SettingsDialog
import com.example.ui.TitleScreen
import com.example.ui.theme.DesaKelamTheme
import com.example.viewmodel.MultiplayerViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sqrt

private enum class AppScreen { TITLE, SOLO_GAME, MULTI_LOBBY, MULTI_WAITING, MULTI_GAME, END }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Immersive fullscreen landscape game presentation
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        setContent {
            DesaKelamTheme {
                DesaKelamApp()
            }
        }
    }
}

@Composable
private fun DesaKelamApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsRepo = remember { SettingsRepository(context) }
    val settings by settingsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = GameSettings())
    val credentialManager = remember { CredentialManager.create(context) }

    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    var screen by remember { mutableStateOf(AppScreen.TITLE) }
    var soloDifficulty by remember { mutableStateOf(DifficultyMode.NORMAL) }
    var showSettings by remember { mutableStateOf(false) }
    var authLoading by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    var activeSim by remember { mutableStateOf<GameSimulation?>(null) }
    var hudSnapshot by remember { mutableStateOf(GameHudSnapshot()) }
    var endSnapshot by remember { mutableStateOf(GameHudSnapshot()) }

    val audioEngine = remember { SpatialAudioEngine() }
    LaunchedEffect(settings.masterVolume, settings.musicVolume, settings.sfxVolume) {
        audioEngine.masterVolume = settings.masterVolume
        audioEngine.musicVolume = settings.musicVolume
        audioEngine.sfxVolume = settings.sfxVolume
    }
    DisposableEffect(Unit) {
        audioEngine.start()
        onDispose { audioEngine.stop() }
    }

    // Attempt silent Google Auto Sign-In on startup (separate single-option request)
    LaunchedEffect(Unit) {
        attemptAutoSignIn(context, credentialManager, scope)
    }

    fun startSolo() {
        val sim = GameSimulation(
            isMultiplayer = false,
            isHost = true,
            difficulty = soloDifficulty,
            spawnIndex = 0,
            audio = audioEngine
        )
        activeSim = sim
        hudSnapshot = sim.snapshot()
        screen = AppScreen.SOLO_GAME
    }

    val startInteractiveSignIn: (Boolean) -> Unit = { openLobbyAfter ->
        authLoading = true
        authError = null
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = {
                authLoading = false
                if (openLobbyAfter) screen = AppScreen.MULTI_LOBBY
            },
            onAuthError = { msg ->
                authLoading = false
                authError = msg
            },
            onAuthCancelled = {
                authLoading = false
            }
        )
    }

    when (screen) {
        AppScreen.TITLE -> {
            TitleScreen(
                soloDifficulty = soloDifficulty,
                onSelectDifficulty = { soloDifficulty = it },
                signedInEmail = currentUser?.email,
                displayName = currentUser?.displayName?.takeIf { it.isNotBlank() } ?: settings.displayName,
                isAuthLoading = authLoading,
                authError = authError,
                onPlaySolo = { startSolo() },
                onOpenMultiplayer = {
                    if (currentUser != null) {
                        screen = AppScreen.MULTI_LOBBY
                    } else {
                        startInteractiveSignIn(true)
                    }
                },
                onSignInGoogle = { startInteractiveSignIn(false) },
                onSignOut = {
                    RoomCleanupService.clear(context)
                    signOutUser(credentialManager, scope) {
                        if (screen == AppScreen.MULTI_LOBBY || screen == AppScreen.MULTI_WAITING || screen == AppScreen.MULTI_GAME) {
                            screen = AppScreen.TITLE
                        }
                    }
                },
                onOpenSettings = { showSettings = true }
            )
        }

        AppScreen.SOLO_GAME -> {
            val sim = activeSim
            if (sim == null) {
                screen = AppScreen.TITLE
            } else {
                GameScreen(
                    sim = sim,
                    settings = settings,
                    hudSnapshot = hudSnapshot,
                    messages = emptyList(),
                    onUpdateSnapshot = { hudSnapshot = it },
                    onVoiceActiveChanged = {},
                    onSendQuickChat = { _, _ -> },
                    onOpenSettings = { showSettings = true },
                    onMatchFinished = { snap ->
                        endSnapshot = snap
                        screen = AppScreen.END
                    },
                    onExitToMenu = {
                        activeSim = null
                        screen = AppScreen.TITLE
                    }
                )
            }
        }

        AppScreen.MULTI_LOBBY, AppScreen.MULTI_WAITING, AppScreen.MULTI_GAME -> {
            val user = currentUser
            if (user == null) {
                screen = AppScreen.TITLE
            } else {
                key(user.uid) {
                    val mpVm: MultiplayerViewModel = viewModel(
                        key = user.uid,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY])
                                val dbId = app.getString(R.string.firestore_database_id)
                                val db = FirebaseFirestore.getInstance(dbId)
                                MultiplayerViewModel(MultiplayerRepository(db), user.uid)
                            }
                        }
                    )
                    val effectiveName = (user.displayName?.takeIf { it.isNotBlank() } ?: settings.displayName).take(32)
                    val publicRooms by mpVm.publicRooms.collectAsStateWithLifecycle()
                    val myRooms by mpVm.myRooms.collectAsStateWithLifecycle()
                    val activeRoom by mpVm.activeRoom.collectAsStateWithLifecycle()
                    val activeMembers by mpVm.activeMembers.collectAsStateWithLifecycle()
                    val activeMessages by mpVm.activeMessages.collectAsStateWithLifecycle()
                    val busy by mpVm.busy.collectAsStateWithLifecycle()
                    val errorMsg by mpVm.errorMessage.collectAsStateWithLifecycle()

                    when (screen) {
                        AppScreen.MULTI_LOBBY -> {
                            LobbyScreen(
                                displayName = effectiveName,
                                publicRoomsState = publicRooms,
                                myRoomsState = myRooms,
                                busy = busy,
                                errorMessage = errorMsg,
                                onCreateRoom = { name, priv, maxP, diff ->
                                    mpVm.createRoom(name, effectiveName, priv, maxP, diff) {
                                        screen = AppScreen.MULTI_WAITING
                                    }
                                },
                                onJoinCode = { code ->
                                    mpVm.joinRoomByCode(code, effectiveName) {
                                        screen = AppScreen.MULTI_WAITING
                                    }
                                },
                                onResumeRoom = { roomId ->
                                    mpVm.selectRoom(roomId)
                                    screen = AppScreen.MULTI_WAITING
                                },
                                onDeleteRoom = { room ->
                                    mpVm.deleteRoom(room)
                                },
                                onClearError = { mpVm.clearError() },
                                onBack = {
                                    RoomCleanupService.clear(context)
                                    screen = AppScreen.TITLE
                                }
                            )
                        }

                        AppScreen.MULTI_WAITING -> {
                            val room = activeRoom
                            LaunchedEffect(room?.id, room?.hostId) {
                                if (room != null) {
                                    val isHost = room.hostId == user.uid
                                    RoomCleanupService.track(context, room.id, isHost)
                                    while (isHost && room.status == RoomStatus.WAITING.name) {
                                        delay(45_000L)
                                        mpVm.pingHeartbeat()
                                    }
                                }
                            }
                            LaunchedEffect(room?.status) {
                                if (room != null && room.status == RoomStatus.PLAYING.name) {
                                    val isHost = room.hostId == user.uid
                                    val diff = DifficultyMode.entries.firstOrNull { it.name == room.difficulty } ?: DifficultyMode.NORMAL
                                    val spawnIdx = room.memberUids.indexOf(user.uid).coerceAtLeast(0)
                                    val sim = GameSimulation(
                                        isMultiplayer = true,
                                        isHost = isHost,
                                        difficulty = diff,
                                        spawnIndex = spawnIdx,
                                        audio = audioEngine
                                    )
                                    sim.onWorldSyncDelta = { delta ->
                                        if (delta.collectedItemId != null) {
                                            val merged = (sim.collectedIds + delta.collectedItemId).distinct()
                                            mpVm.syncWorldProgress(merged, sim.generatorOn, sim.ritualProgress)
                                        } else if (delta.generatorTurnedOn || delta.ritualCompleted) {
                                            mpVm.syncWorldProgress(sim.collectedIds.toList(), sim.generatorOn, sim.ritualProgress)
                                        }
                                        if (delta.reviveTargetUid != null) {
                                            mpVm.syncRevive(delta.reviveTargetUid, delta.reviveProgress, delta.revivedNow)
                                        }
                                    }
                                    activeSim = sim
                                    hudSnapshot = sim.snapshot()
                                    screen = AppScreen.MULTI_GAME
                                }
                            }

                            if (room != null) {
                                RoomWaitingScreen(
                                    room = room,
                                    members = activeMembers,
                                    messages = activeMessages,
                                    currentUserId = user.uid,
                                    onToggleReady = { mpVm.toggleReady(it) },
                                    onChangeDifficulty = { mpVm.changeDifficulty(it) },
                                    onStartMatch = { mpVm.startMatch() },
                                    onSendQuickChat = { qt, txt -> mpVm.sendQuickMessage(effectiveName, txt, qt) },
                                    onLeave = {
                                        RoomCleanupService.clear(context)
                                        mpVm.leaveActiveRoom { screen = AppScreen.MULTI_LOBBY }
                                    }
                                )
                            } else {
                                RoomCleanupService.clear(context)
                                screen = AppScreen.MULTI_LOBBY
                            }
                        }

                        AppScreen.MULTI_GAME -> {
                            val sim = activeSim
                            val room = activeRoom
                            var voiceActiveFlag by remember { mutableStateOf(false) }

                            if (sim != null && room != null) {
                                // Apply remote room world progress & host monster sync
                                LaunchedEffect(room) {
                                    val mState = MonsterAIState.entries.firstOrNull { it.name == room.monsterState }
                                    sim.applyNetworkRoomState(
                                        remoteCollectedIds = room.collectedItemIds,
                                        remoteGeneratorOn = room.generatorOn,
                                        remoteRitualProgress = room.ritualProgress.toInt(),
                                        remoteMonsterX = room.monsterX.toFloat(),
                                        remoteMonsterZ = room.monsterZ.toFloat(),
                                        remoteMonsterState = mState
                                    )
                                }
                                // Map remote members to 3D avatars & handle incoming revive
                                LaunchedEffect(activeMembers, hudSnapshot.playerX, hudSnapshot.playerZ) {
                                    val myDoc = activeMembers.firstOrNull { it.userId == user.uid }
                                    if (myDoc != null && !myDoc.downed && sim.downed) {
                                        sim.receiveRevive(myDoc.hp.toInt())
                                    }
                                    sim.remotePlayers = activeMembers
                                        .filter { it.userId != user.uid }
                                        .map { m ->
                                            val dx = m.x.toFloat() - sim.playerX
                                            val dz = m.z.toFloat() - sim.playerZ
                                            RemotePlayerRender(
                                                uid = m.userId,
                                                displayName = m.displayName,
                                                x = m.x.toFloat(),
                                                y = m.y.toFloat(),
                                                z = m.z.toFloat(),
                                                yaw = m.yaw.toFloat(),
                                                hp = m.hp.toInt(),
                                                crouching = m.crouching,
                                                sprinting = m.sprinting,
                                                flashlightOn = m.flashlightOn,
                                                hidden = m.hidden,
                                                downed = m.downed,
                                                alive = m.alive,
                                                bleedOutSec = m.bleedOutSec.toInt(),
                                                voiceActive = m.voiceActive,
                                                distMeters = sqrt(dx * dx + dz * dz)
                                            )
                                        }
                                }
                                // Real-time position & host monster sync loop (~4 Hz for responsive low-cost updates)
                                LaunchedEffect(room.id) {
                                    while (true) {
                                        delay(260)
                                        mpVm.syncPlayerPosition(
                                            displayName = effectiveName,
                                            x = sim.playerX,
                                            y = sim.playerY,
                                            z = sim.playerZ,
                                            yaw = sim.playerYaw,
                                            hp = sim.hp.toInt(),
                                            stamina = sim.stamina.toInt(),
                                            crouching = sim.crouching,
                                            sprinting = sim.sprinting,
                                            flashlightOn = sim.flashlightOn,
                                            hidden = sim.hidden,
                                            downed = sim.downed,
                                            alive = sim.phase != com.example.engine.MatchPhase.DEFEAT,
                                            bleedOutSec = sim.bleedOutTimer.toInt(),
                                            voiceActive = voiceActiveFlag
                                        )
                                        if (sim.isHost) {
                                            sim.monsters.firstOrNull()?.let { st ->
                                                mpVm.syncHostMonster(st.x, st.z, st.aiState)
                                            }
                                        }
                                    }
                                }

                                GameScreen(
                                    sim = sim,
                                    settings = settings,
                                    hudSnapshot = hudSnapshot,
                                    messages = activeMessages,
                                    onUpdateSnapshot = { hudSnapshot = it },
                                    onVoiceActiveChanged = { voiceActiveFlag = it },
                                    onSendQuickChat = { qt, txt -> mpVm.sendQuickMessage(effectiveName, txt, qt) },
                                    onOpenSettings = { showSettings = true },
                                    onMatchFinished = { snap ->
                                        RoomCleanupService.clear(context)
                                        mpVm.finishMatch(
                                            victory = snap.phase == com.example.engine.MatchPhase.VICTORY,
                                            displayName = effectiveName,
                                            revives = snap.revivesDone,
                                            elapsedSec = snap.elapsedSec,
                                            quality = settings.quality
                                        )
                                        endSnapshot = snap
                                        screen = AppScreen.END
                                    },
                                    onExitToMenu = {
                                        RoomCleanupService.clear(context)
                                        mpVm.leaveActiveRoom {
                                            activeSim = null
                                            screen = AppScreen.TITLE
                                        }
                                    }
                                )
                            } else {
                                RoomCleanupService.clear(context)
                                screen = AppScreen.MULTI_LOBBY
                            }
                        }
                        else -> {}
                    }
                }
            }
        }

        AppScreen.END -> {
            EndScreen(
                snapshot = endSnapshot,
                onPlayAgain = {
                    if (activeSim?.isMultiplayer == true && currentUser != null) {
                        screen = AppScreen.MULTI_LOBBY
                    } else {
                        startSolo()
                    }
                },
                onReturnMenu = {
                    activeSim = null
                    screen = AppScreen.TITLE
                }
            )
        }
    }

    if (showSettings) {
        SettingsDialog(
            initial = settings,
            onSave = { updated ->
                scope.launch { settingsRepo.saveSettings(updated) }
                showSettings = false
            },
            onDismiss = { showSettings = false }
        )
    }
}
