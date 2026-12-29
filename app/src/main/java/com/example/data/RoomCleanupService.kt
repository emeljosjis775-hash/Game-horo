package com.example.data

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Tracks the currently joined multiplayer room so that if the user swipes/closes the app
 * from recents, the host's room is immediately deleted (or a member cleanly leaves it).
 */
class RoomCleanupService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(EXTRA_ROOM_ID)?.let { activeRoomId = it }
        if (intent?.hasExtra(EXTRA_IS_HOST) == true) {
            activeIsHost = intent.getBooleanExtra(EXTRA_IS_HOST, false)
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val roomId = activeRoomId
        val isHost = activeIsHost
        val uid = Firebase.auth.currentUser?.uid
        activeRoomId = null
        activeIsHost = false

        if (roomId != null && uid != null) {
            try {
                val dbId = getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                serviceScope.launch {
                    runCatching {
                        val docRef = db.collection("rooms").document(roomId)
                        if (isHost) {
                            // Delete host player doc then delete room so it disappears immediately
                            runCatching { docRef.collection("players").document(uid).delete().await() }
                            docRef.delete().await()
                        } else {
                            val snap = docRef.get().await()
                            if (snap.exists()) {
                                @Suppress("UNCHECKED_CAST")
                                val members = (snap.get("memberUids") as? List<String>).orEmpty().filter { it != uid }
                                runCatching { docRef.collection("players").document(uid).delete().await() }
                                if (members.isNotEmpty()) {
                                    docRef.update(
                                        mapOf(
                                            "memberUids" to members,
                                            "playerCount" to members.size.toLong(),
                                            "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                        )
                                    ).await()
                                }
                            }
                        }
                    }.onFailure {
                        Log.w("RoomCleanupService", "Failed to cleanup room on exit: ${it.message}")
                    }
                    stopSelf()
                }
            } catch (e: Exception) {
                Log.w("RoomCleanupService", "Cleanup init failed: ${e.message}")
                stopSelf()
            }
        } else {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ROOM_ID = "extra_room_id"
        const val EXTRA_IS_HOST = "extra_is_host"

        @Volatile
        var activeRoomId: String? = null

        @Volatile
        var activeIsHost: Boolean = false

        fun track(context: android.content.Context, roomId: String, isHost: Boolean) {
            activeRoomId = roomId
            activeIsHost = isHost
            runCatching {
                context.startService(
                    Intent(context, RoomCleanupService::class.java).apply {
                        putExtra(EXTRA_ROOM_ID, roomId)
                        putExtra(EXTRA_IS_HOST, isHost)
                    }
                )
            }
        }

        fun clear(context: android.content.Context) {
            activeRoomId = null
            activeIsHost = false
            runCatching {
                context.stopService(Intent(context, RoomCleanupService::class.java))
            }
        }
    }
}
