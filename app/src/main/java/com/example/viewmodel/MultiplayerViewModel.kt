package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GameRoom
import com.example.data.GraphicsQuality
import com.example.data.MultiplayerRepository
import com.example.data.QuickChatType
import com.example.data.RoomMessage
import com.example.data.RoomPlayer
import com.example.data.UiState
import com.example.engine.DifficultyMode
import com.example.engine.MonsterAIState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MultiplayerViewModel(
    private val repository: MultiplayerRepository,
    val currentUserId: String
) : ViewModel() {

    private val _activeRoomId = MutableStateFlow<String?>(null)
    val activeRoomId: StateFlow<String?> = _activeRoomId.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    val publicRooms: StateFlow<UiState<List<GameRoom>>> = repository.observePublicWaitingRooms()
        .map<List<GameRoom>, UiState<List<GameRoom>>> { UiState.Success(it) }
        .catch { error -> emit(unwrapOrRethrow(error, "Gagal memuat daftar room publik")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val myRooms: StateFlow<UiState<List<GameRoom>>> = repository.observeMyActiveRooms()
        .map<List<GameRoom>, UiState<List<GameRoom>>> { UiState.Success(it) }
        .catch { error -> emit(unwrapOrRethrow(error, "Gagal memuat room aktif")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val activeRoom: StateFlow<GameRoom?> = _activeRoomId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeRoom(id) }
        .catch { error ->
            unwrapOrRethrow(error, "Koneksi room terputus")
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val activeMembers: StateFlow<List<RoomPlayer>> = activeRoom
        .map { room -> room?.let { it.id to it.memberUids } }
        .distinctUntilChanged()
        .flatMapLatest { pair ->
            if (pair == null) flowOf(emptyList())
            else repository.observeMembers(pair.first, pair.second)
        }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeMessages: StateFlow<List<RoomMessage>> = _activeRoomId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeMessages(id) }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    fun clearError() {
        _errorMessage.value = null
    }

    fun selectRoom(roomId: String?) {
        _activeRoomId.value = roomId
    }

    fun createRoom(
        name: String,
        displayName: String,
        privateRoom: Boolean,
        maxPlayers: Int,
        difficulty: DifficultyMode,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            _busy.value = true
            _errorMessage.value = null
            repository.createRoom(name, displayName, privateRoom, maxPlayers, difficulty)
                .onSuccess { roomId ->
                    _activeRoomId.value = roomId
                    onCreated(roomId)
                }
                .onFailure { _errorMessage.value = it.localizedMessage ?: "Gagal membuat room." }
            _busy.value = false
        }
    }

    fun joinRoomByCode(code: String, displayName: String, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            _errorMessage.value = null
            repository.joinRoomByCode(code, displayName)
                .onSuccess { roomId ->
                    _activeRoomId.value = roomId
                    onJoined(roomId)
                }
                .onFailure { _errorMessage.value = it.localizedMessage ?: "Gagal bergabung ke room." }
            _busy.value = false
        }
    }

    fun leaveActiveRoom(onLeft: () -> Unit) {
        val room = activeRoom.value ?: run {
            _activeRoomId.value = null
            onLeft()
            return
        }
        viewModelScope.launch {
            _busy.value = true
            repository.leaveRoom(room.id, room)
            _activeRoomId.value = null
            _busy.value = false
            onLeft()
        }
    }

    fun deleteRoom(room: GameRoom) {
        viewModelScope.launch {
            _busy.value = true
            repository.deleteRoomCompletely(room)
                .onSuccess {
                    if (_activeRoomId.value == room.id) _activeRoomId.value = null
                }
                .onFailure {
                    _errorMessage.value = it.localizedMessage ?: "Gagal menghapus room."
                }
            _busy.value = false
        }
    }

    fun pingHeartbeat() {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            repository.pingRoomHeartbeat(roomId)
        }
    }

    fun toggleReady(currentReady: Boolean) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            repository.setPlayerReady(roomId, !currentReady)
                .onFailure { _errorMessage.value = it.localizedMessage ?: "Gagal mengubah status siap." }
        }
    }

    fun changeDifficulty(difficulty: DifficultyMode) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            repository.setDifficulty(roomId, difficulty)
                .onFailure { _errorMessage.value = it.localizedMessage ?: "Gagal mengubah kesulitan." }
        }
    }

    fun startMatch() {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            _busy.value = true
            repository.startMatch(roomId)
                .onFailure { _errorMessage.value = it.localizedMessage ?: "Gagal memulai permainan." }
            _busy.value = false
        }
    }

    fun sendQuickMessage(displayName: String, text: String, quickType: QuickChatType) {
        val room = activeRoom.value ?: return
        viewModelScope.launch {
            repository.sendQuickMessage(room.id, displayName, text, quickType, room.memberUids)
                .onFailure { _errorMessage.value = it.localizedMessage ?: "Gagal mengirim pesan." }
        }
    }

    fun syncPlayerPosition(
        displayName: String,
        x: Float, y: Float, z: Float, yaw: Float,
        hp: Int, stamina: Int,
        crouching: Boolean, sprinting: Boolean,
        flashlightOn: Boolean, hidden: Boolean,
        downed: Boolean, alive: Boolean,
        bleedOutSec: Int, voiceActive: Boolean
    ) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            repository.syncOwnPlayer(
                roomId, displayName, x, y, z, yaw, hp, stamina,
                crouching, sprinting, flashlightOn, hidden, downed, alive, bleedOutSec, voiceActive
            )
        }
    }

    fun syncHostMonster(x: Float, z: Float, state: MonsterAIState) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            repository.syncHostMonster(roomId, x, z, state)
        }
    }

    fun syncWorldProgress(collectedIds: List<String>, generatorOn: Boolean, ritualProgress: Int) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            repository.syncWorldProgress(roomId, collectedIds, generatorOn, ritualProgress)
        }
    }

    fun syncRevive(targetUid: String, progress: Int, revivedNow: Boolean) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            repository.syncReviveTeammate(roomId, targetUid, progress, revivedNow)
        }
    }

    fun finishMatch(victory: Boolean, displayName: String, revives: Int, elapsedSec: Int, quality: GraphicsQuality) {
        val roomId = _activeRoomId.value
        viewModelScope.launch {
            if (roomId != null) {
                repository.finishRoom(roomId, victory)
            }
            repository.saveProfileResult(displayName, victory, revives, elapsedSec, quality)
        }
    }

    private fun unwrapOrRethrow(error: Throwable, fallback: String): UiState.Error {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return UiState.Error((firestoreError ?: error).message ?: fallback)
    }
}
