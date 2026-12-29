package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class RoomStatus { WAITING, PLAYING, VICTORY, DEFEAT }

enum class QuickChatType(val label: String, val presetText: String) {
    HELP("Tolong!", "Tolong, aku butuh bantuan di sini!"),
    MONSTER("Monster!", "Awas, monster mendekat!"),
    KEY("Kunci/Item", "Aku menemukan kunci atau jimat ritual!"),
    REVIVE("Revive!", "Ada rekan tumbang, ayo revive!"),
    RITUAL("Area Ritual", "Berkumpul di Area Ritual sekarang!"),
    CHAT("Pesan", "")
}

@Keep
@IgnoreExtraProperties
data class GameRoom(
    @DocumentId val id: String = "",
    val code: String = "",
    val name: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val privateRoom: Boolean = false,
    val status: String = RoomStatus.WAITING.name,
    val maxPlayers: Long = 4L,
    val memberUids: List<String> = emptyList(),
    val playerCount: Long = 1L,
    val difficulty: String = "NORMAL",
    val monsterX: Double = 0.0,
    val monsterZ: Double = -45.0,
    val monsterState: String = "PATROL",
    val ritualProgress: Long = 0L,
    val generatorOn: Boolean = false,
    val collectedItemIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomPlayer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val roomId: String = "",
    val displayName: String = "",
    val ready: Boolean = false,
    val x: Double = 0.0,
    val y: Double = 0.0,
    val z: Double = 44.0,
    val yaw: Double = 180.0,
    val hp: Long = 100L,
    val stamina: Long = 100L,
    val crouching: Boolean = false,
    val sprinting: Boolean = false,
    val flashlightOn: Boolean = true,
    val hidden: Boolean = false,
    val downed: Boolean = false,
    val alive: Boolean = true,
    val bleedOutSec: Long = 60L,
    val reviveProgress: Long = 0L,
    val voiceActive: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val quickType: String = QuickChatType.CHAT.name,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlayerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val matchesPlayed: Long = 0L,
    val wins: Long = 0L,
    val revives: Long = 0L,
    val bestTimeSec: Long = 0L,
    val graphicsQuality: String = GraphicsQuality.HIGH.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
