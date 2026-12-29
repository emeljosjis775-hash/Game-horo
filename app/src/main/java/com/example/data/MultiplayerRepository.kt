package com.example.data

import android.content.Context
import com.example.R
import com.example.engine.DifficultyMode
import com.example.engine.MonsterAIState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

/**
 * Online multiplayer repository backed by the provisioned named Firestore database.
 * Zero default-DB calls, 100% aligned with firestore.rules, structured error logging,
 * Result<T> mutations, and ServerTimestampBehavior.ESTIMATE reads.
 */
class MultiplayerRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Silakan masuk dengan Google terlebih dahulu.")

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    fun observePublicWaitingRooms(): Flow<List<GameRoom>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("rooms")
                .whereEqualTo("privateRoom", false)
                .whereEqualTo("status", RoomStatus.WAITING.name)
                .limit(25)
                .snapshots()
                .map { snap ->
                    val cutoffSec = (System.currentTimeMillis() / 1000L) - STALE_ROOM_SECONDS
                    snap.toObjects(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { room ->
                            val ts = room.updatedAt?.seconds ?: room.createdAt?.seconds ?: Long.MAX_VALUE
                            ts >= cutoffSec
                        }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, "rooms")
                    throw error
                }
        )
    }

    fun observeMyActiveRooms(): Flow<List<GameRoom>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("rooms")
                .whereArrayContains("memberUids", uid)
                .limit(10)
                .snapshots()
                .map { snap ->
                    val cutoffSec = (System.currentTimeMillis() / 1000L) - STALE_ROOM_SECONDS
                    snap.toObjects(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { room ->
                            val isAliveStatus = room.status == RoomStatus.WAITING.name || room.status == RoomStatus.PLAYING.name
                            val ts = room.updatedAt?.seconds ?: room.createdAt?.seconds ?: Long.MAX_VALUE
                            isAliveStatus && ts >= cutoffSec
                        }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, "rooms")
                    throw error
                }
        )
    }

    fun observeRoom(roomId: String): Flow<GameRoom?> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId"
        emitAll(
            db.collection("rooms").document(roomId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.GET, path)
                    throw error
                }
        )
    }

    /** Direct per-member doc listeners (zero list queries on players subcollection). */
    fun observeMembers(roomId: String, memberUids: List<String>): Flow<List<RoomPlayer>> {
        if (memberUids.isEmpty()) return flowOf(emptyList())
        val flows = memberUids.take(4).map { memberUid ->
            db.collection("rooms").document(roomId)
                .collection("players").document(memberUid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(RoomPlayer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { emit(null) }
        }
        return combine(flows) { arr -> arr.filterNotNull() }
    }

    fun observeMessages(roomId: String): Flow<List<RoomMessage>> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId/messages"
        emitAll(
            db.collection("rooms").document(roomId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .limit(40)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RoomMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun createRoom(
        name: String,
        displayName: String,
        privateRoom: Boolean,
        maxPlayers: Int,
        difficulty: DifficultyMode
    ): Result<String> {
        var path = "rooms"
        return try {
            val uid = requireUserId()
            // Enforce max 1 active room per user; auto-delete stale rooms left behind
            val existingSnap = db.collection("rooms")
                .whereArrayContains("memberUids", uid)
                .limit(10)
                .get()
                .await()
            val cutoffSec = (System.currentTimeMillis() / 1000L) - STALE_ROOM_SECONDS
            val existingRooms = existingSnap.toObjects(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            for (r in existingRooms) {
                val ts = r.updatedAt?.seconds ?: r.createdAt?.seconds ?: 0L
                val isFinished = r.status == RoomStatus.VICTORY.name || r.status == RoomStatus.DEFEAT.name
                if (isFinished || ts < cutoffSec) {
                    if (r.hostId == uid) {
                        runCatching { db.collection("rooms").document(r.id).collection("players").document(uid).delete().await() }
                        runCatching { db.collection("rooms").document(r.id).delete().await() }
                    }
                } else {
                    return Result.failure(
                        IllegalStateException("Kamu sudah memiliki room aktif (${r.code}). Lanjutkan atau hapus room lama terlebih dahulu.")
                    )
                }
            }

            val cleanName = name.trim().take(32).ifBlank { "Malam Desa Kelam" }.let {
                if (it.length < 3) "Desa $it" else it
            }
            val cleanHost = displayName.trim().take(40).ifBlank { "Survivor" }
            val code = generateRoomCode()
            val roomId = "room_$code"
            path = "rooms/$roomId"

            val roomPayload = mapOf(
                "code" to code,
                "name" to cleanName,
                "hostId" to uid,
                "hostName" to cleanHost,
                "privateRoom" to privateRoom,
                "status" to RoomStatus.WAITING.name,
                "maxPlayers" to maxPlayers.coerceIn(2, 4).toLong(),
                "memberUids" to listOf(uid),
                "playerCount" to 1L,
                "difficulty" to difficulty.name,
                "monsterX" to -8.0,
                "monsterZ" to -12.0,
                "monsterState" to MonsterAIState.PATROL.name,
                "ritualProgress" to 0L,
                "generatorOn" to false,
                "collectedItemIds" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("rooms").document(roomId).set(roomPayload).await()

            val playerPayload = makeInitialPlayerPayload(uid, roomId, cleanHost, 0)
            db.collection("rooms").document(roomId).collection("players").document(uid).set(playerPayload).await()
            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun pingRoomHeartbeat(roomId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("rooms").document(roomId)
                .update(mapOf("updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteRoomCompletely(room: GameRoom): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("rooms").document(room.id)
            if (room.hostId == uid) {
                runCatching { docRef.collection("players").document(uid).delete().await() }
                docRef.delete().await()
            } else {
                val remaining = room.memberUids.filter { it != uid }
                runCatching { docRef.collection("players").document(uid).delete().await() }
                if (remaining.isNotEmpty()) {
                    docRef.update(
                        mapOf(
                            "memberUids" to remaining,
                            "playerCount" to remaining.size.toLong(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        private const val STALE_ROOM_SECONDS = 600L // 10 minutes without host heartbeat
    }

    suspend fun joinRoomByCode(rawCode: String, displayName: String): Result<String> {
        val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }.take(8)
        if (code.length < 4) {
            return Result.failure(IllegalArgumentException("Kode room minimal 4 karakter."))
        }
        val roomId = if (code.startsWith("ROOM_")) code.lowercase() else "room_$code"
        val path = "rooms/$roomId"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(40).ifBlank { "Survivor" }
            val docRef = db.collection("rooms").document(roomId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Room dengan kode $code tidak ditemukan."))
            }
            val room = snap.toObject(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Data room tidak valid."))

            if (uid !in room.memberUids) {
                if (room.status != RoomStatus.WAITING.name) {
                    return Result.failure(IllegalStateException("Permainan di room ini sudah dimulai."))
                }
                if (room.playerCount >= room.maxPlayers) {
                    return Result.failure(IllegalStateException("Room sudah penuh."))
                }
                val updatedMembers = (room.memberUids + uid).distinct().take(4)
                docRef.update(
                    mapOf(
                        "memberUids" to updatedMembers,
                        "playerCount" to updatedMembers.size.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val spawnIdx = (room.memberUids.indexOf(uid).takeIf { it >= 0 } ?: room.memberUids.size) % 4
            val playerDoc = docRef.collection("players").document(uid)
            if (!playerDoc.get().await().exists()) {
                playerDoc.set(makeInitialPlayerPayload(uid, roomId, cleanName, spawnIdx)).await()
            }
            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(roomId: String, room: GameRoom): Result<Unit> {
        val path = "rooms/$roomId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("rooms").document(roomId)
            if (room.hostId == uid) {
                runCatching { docRef.collection("players").document(uid).delete().await() }
                docRef.delete().await()
            } else {
                val remaining = room.memberUids.filter { it != uid }
                runCatching { docRef.collection("players").document(uid).delete().await() }
                if (remaining.isNotEmpty()) {
                    docRef.update(
                        mapOf(
                            "memberUids" to remaining,
                            "playerCount" to remaining.size.toLong(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setPlayerReady(roomId: String, ready: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("rooms").document(roomId).collection("players").document(uid)
                .update(mapOf("ready" to ready, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/$roomId/players")
            Result.failure(e)
        }
    }

    suspend fun startMatch(roomId: String): Result<Unit> {
        val path = "rooms/$roomId"
        return try {
            requireUserId()
            db.collection("rooms").document(roomId)
                .update(mapOf("status" to RoomStatus.PLAYING.name, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setDifficulty(roomId: String, difficulty: DifficultyMode): Result<Unit> {
        return try {
            requireUserId()
            db.collection("rooms").document(roomId)
                .update(mapOf("difficulty" to difficulty.name, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/$roomId")
            Result.failure(e)
        }
    }

    suspend fun syncOwnPlayer(
        roomId: String,
        displayName: String,
        x: Float, y: Float, z: Float, yaw: Float,
        hp: Int, stamina: Int,
        crouching: Boolean, sprinting: Boolean,
        flashlightOn: Boolean, hidden: Boolean,
        downed: Boolean, alive: Boolean,
        bleedOutSec: Int, voiceActive: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("rooms").document(roomId).collection("players").document(uid)
                .update(
                    mapOf(
                        "displayName" to displayName.take(40).ifBlank { "Survivor" },
                        "x" to x.toDouble().coerceIn(-199.0, 199.0),
                        "y" to y.toDouble().coerceIn(-19.0, 49.0),
                        "z" to z.toDouble().coerceIn(-199.0, 199.0),
                        "yaw" to yaw.toDouble().coerceIn(-719.0, 719.0),
                        "hp" to hp.coerceIn(0, 100).toLong(),
                        "stamina" to stamina.coerceIn(0, 100).toLong(),
                        "crouching" to crouching,
                        "sprinting" to sprinting,
                        "flashlightOn" to flashlightOn,
                        "hidden" to hidden,
                        "downed" to downed,
                        "alive" to alive,
                        "bleedOutSec" to bleedOutSec.coerceIn(0, 60).toLong(),
                        "voiceActive" to voiceActive,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/$roomId/players")
            Result.failure(e)
        }
    }

    suspend fun syncReviveTeammate(roomId: String, targetUid: String, progress: Int, revived: Boolean): Result<Unit> {
        return try {
            requireUserId()
            val payload = if (revived) {
                mapOf(
                    "downed" to false,
                    "hp" to 55L,
                    "bleedOutSec" to 60L,
                    "reviveProgress" to 100L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "reviveProgress" to progress.coerceIn(0, 100).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            db.collection("rooms").document(roomId).collection("players").document(targetUid)
                .update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/$roomId/players/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun syncHostMonster(roomId: String, x: Float, z: Float, state: MonsterAIState): Result<Unit> {
        return try {
            requireUserId()
            db.collection("rooms").document(roomId).update(
                mapOf(
                    "monsterX" to x.toDouble().coerceIn(-199.0, 199.0),
                    "monsterZ" to z.toDouble().coerceIn(-199.0, 199.0),
                    "monsterState" to state.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/$roomId")
            Result.failure(e)
        }
    }

    suspend fun syncWorldProgress(
        roomId: String,
        collectedItemIds: List<String>,
        generatorOn: Boolean,
        ritualProgress: Int
    ): Result<Unit> {
        return try {
            requireUserId()
            db.collection("rooms").document(roomId).update(
                mapOf(
                    "collectedItemIds" to collectedItemIds.distinct().take(30),
                    "generatorOn" to generatorOn,
                    "ritualProgress" to ritualProgress.coerceIn(0, 3).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/$roomId")
            Result.failure(e)
        }
    }

    suspend fun finishRoom(roomId: String, victory: Boolean): Result<Unit> {
        return try {
            requireUserId()
            db.collection("rooms").document(roomId).update(
                mapOf(
                    "status" to if (victory) RoomStatus.VICTORY.name else RoomStatus.DEFEAT.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/$roomId")
            Result.failure(e)
        }
    }

    suspend fun sendQuickMessage(
        roomId: String,
        senderName: String,
        text: String,
        quickType: QuickChatType,
        memberUids: List<String>
    ): Result<Unit> {
        val cleanText = text.trim().take(120)
        if (cleanText.isEmpty()) return Result.failure(IllegalArgumentException("Pesan kosong."))
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "senderId" to uid,
                "senderName" to senderName.trim().take(40).ifBlank { "Survivor" },
                "text" to cleanText,
                "quickType" to quickType.name,
                "memberUids" to memberUids.distinct().take(4),
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("rooms").document(roomId).collection("messages").document()
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "rooms/$roomId/messages")
            Result.failure(e)
        }
    }

    suspend fun saveProfileResult(
        displayName: String,
        victory: Boolean,
        revives: Int,
        elapsedSec: Int,
        quality: GraphicsQuality
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val ref = db.collection("player_profiles").document(uid)
            val snap = ref.get().await()
            val cleanName = displayName.trim().take(40).ifBlank { "Penjelajah" }
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanName,
                        "matchesPlayed" to 1L,
                        "wins" to if (victory) 1L else 0L,
                        "revives" to revives.coerceAtLeast(0).toLong(),
                        "bestTimeSec" to if (victory) elapsedSec.coerceIn(1, 86400).toLong() else 0L,
                        "graphicsQuality" to quality.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val prev = snap.toObject(PlayerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val prevBest = prev?.bestTimeSec ?: 0L
                val newBest = if (victory && (prevBest == 0L || elapsedSec < prevBest)) {
                    elapsedSec.coerceIn(1, 86400).toLong()
                } else prevBest
                ref.update(
                    mapOf(
                        "displayName" to cleanName,
                        "matchesPlayed" to ((prev?.matchesPlayed ?: 0L) + 1L),
                        "wins" to ((prev?.wins ?: 0L) + if (victory) 1L else 0L),
                        "revives" to ((prev?.revives ?: 0L) + revives.coerceAtLeast(0).toLong()),
                        "bestTimeSec" to newBest,
                        "graphicsQuality" to quality.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "player_profiles")
            Result.failure(e)
        }
    }

    private fun makeInitialPlayerPayload(uid: String, roomId: String, name: String, spawnIdx: Int): Map<String, Any> {
        val sp = com.example.engine.WorldMap.spawnPoints[spawnIdx % 4]
        return mapOf(
            "userId" to uid,
            "roomId" to roomId,
            "displayName" to name,
            "ready" to false,
            "x" to sp.x.toDouble(),
            "y" to sp.y.toDouble(),
            "z" to sp.z.toDouble(),
            "yaw" to 180.0,
            "hp" to 100L,
            "stamina" to 100L,
            "crouching" to false,
            "sprinting" to false,
            "flashlightOn" to true,
            "hidden" to false,
            "downed" to false,
            "alive" to true,
            "bleedOutSec" to 60L,
            "reviveProgress" to 0L,
            "voiceActive" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun logStreamErrorIfActive(uid: String, error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        if (auth.currentUser?.uid == uid) {
            handleFirestoreError(firestoreError ?: error, op, path)
        }
    }
}
