package com.example.data.remote

import android.util.Log
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.PresenceInfo
import com.example.data.model.RtdbConnectionStatus
import com.example.data.model.TypingMember
import com.google.firebase.FirebaseApp
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.tasks.await

@OptIn(ExperimentalCoroutinesApi::class)
class RealtimeChatRepository(
    initialCustomUrl: String? = null,
    initialGuestId: String = ""
) {
    private val _databaseUrl = MutableStateFlow(resolveDatabaseUrl(initialCustomUrl))
    val databaseUrl: StateFlow<String> = _databaseUrl.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _refreshTrigger = MutableStateFlow(0)

    @Volatile
    private var activeGuestId: String = initialGuestId

    fun setGuestId(guestId: String) {
        activeGuestId = guestId.trim()
    }

    private fun resolveDatabaseUrl(customUrl: String?): String {
        val cleanedCustom = customUrl?.trim()?.takeIf { it.startsWith("https://") }
        if (cleanedCustom != null) return cleanedCustom.trimEnd('/')

        val options = try {
            FirebaseApp.getInstance().options
        } catch (e: Exception) {
            null
        }
        val configuredUrl = options?.databaseUrl?.trim()?.takeIf { it.isNotBlank() }
        if (configuredUrl != null) return configuredUrl.trimEnd('/')

        val projectId = options?.projectId?.takeIf { it.isNotBlank() } ?: "gen-lang-client-0202924361"
        return "https://$projectId-default-rtdb.firebaseio.com"
    }

    fun updateDatabaseUrl(newCustomUrl: String?) {
        val resolved = resolveDatabaseUrl(newCustomUrl)
        _lastError.value = null
        if (_databaseUrl.value != resolved) {
            _databaseUrl.value = resolved
        } else {
            _refreshTrigger.value += 1
        }
    }

    fun retryConnection() {
        _lastError.value = null
        _refreshTrigger.value += 1
    }

    private fun getDatabaseForUrl(url: String): FirebaseDatabase {
        return FirebaseDatabase.getInstance(url)
    }

    private fun requireUid(): String {
        return activeGuestId.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Vui lòng nhập tên khách trước khi truy cập phòng chat.")
    }

    fun observeConnectionStatus(): Flow<RtdbConnectionStatus> =
        combine(_databaseUrl, _refreshTrigger) { url, _ -> url }.flatMapLatest { url ->
            callbackFlow {
                trySend(RtdbConnectionStatus.Connecting)
                val db = try {
                    getDatabaseForUrl(url)
                } catch (e: Exception) {
                    _lastError.value = e.localizedMessage
                    trySend(RtdbConnectionStatus.Disconnected(url, e.localizedMessage))
                    close()
                    return@callbackFlow
                }

                val connectedRef = db.getReference(".info/connected")
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val connected = snapshot.getValue(Boolean::class.java) ?: false
                        if (connected) {
                            _lastError.value = null
                            trySend(RtdbConnectionStatus.Connected(url))
                        } else {
                            trySend(RtdbConnectionStatus.Disconnected(url, _lastError.value))
                        }
                    }

                    override fun onCancelled(error: DatabaseError) {
                        Log.w(TAG, "RTDB connection listener cancelled: ${error.message}")
                        _lastError.value = error.message
                        trySend(RtdbConnectionStatus.Disconnected(url, error.message))
                    }
                }
                connectedRef.addValueEventListener(listener)
                awaitClose { connectedRef.removeEventListener(listener) }
            }
        }

    fun observeRooms(): Flow<Result<List<ChatRoom>>> =
        combine(_databaseUrl, _refreshTrigger) { url, _ -> url }.flatMapLatest { url ->
            callbackFlow {
                val db = try {
                    getDatabaseForUrl(url)
                } catch (e: Exception) {
                    trySend(Result.failure(e))
                    close()
                    return@callbackFlow
                }

                val roomsRef = db.getReference("rooms").orderByChild("lastMessageAt")
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val rooms = snapshot.children.mapNotNull { child ->
                            try {
                                child.getValue(ChatRoom::class.java)?.let { room ->
                                    if (room.id.isBlank()) room.copy(id = child.key.orEmpty()) else room
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Failed parsing room ${child.key}", e)
                                null
                            }
                        }.sortedByDescending { it.lastMessageAt.coerceAtLeast(it.createdAt) }
                        _lastError.value = null
                        trySend(Result.success(rooms))
                    }

                    override fun onCancelled(error: DatabaseError) {
                        Log.e(TAG, "observeRooms cancelled: ${error.message}")
                        _lastError.value = error.message
                        trySend(Result.failure(error.toException()))
                    }
                }
                roomsRef.addValueEventListener(listener)
                awaitClose { roomsRef.removeEventListener(listener) }
            }
        }

    suspend fun ensureDefaultRoomIfEmpty(creatorName: String): Result<Unit> {
        val url = _databaseUrl.value
        return try {
            val uid = requireUid()
            val db = getDatabaseForUrl(url)
            val roomsRoot = db.getReference("rooms")
            val existingRooms = roomsRoot.limitToFirst(1).get().await()
            if (!existingRooms.hasChildren()) {
                val generalRef = roomsRoot.child("general")
                val payload = mapOf(
                    "id" to "general",
                    "name" to "Sảnh Chung",
                    "description" to "Phòng trò chuyện thời gian thật dành cho mọi thành viên",
                    "iconName" to "forum",
                    "createdByUid" to uid,
                    "createdByName" to creatorName,
                    "lastMessageText" to "Chào mừng bạn đến với PulseChat!",
                    "lastSenderName" to "Hệ thống",
                    "lastMessageAt" to ServerValue.TIMESTAMP,
                    "createdAt" to ServerValue.TIMESTAMP
                )
                generalRef.setValue(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "ensureDefaultRoomIfEmpty failed: ${e.message}")
            _lastError.value = e.localizedMessage
            Result.failure(e)
        }
    }

    suspend fun createRoom(
        name: String,
        description: String,
        iconName: String,
        creatorName: String
    ): Result<String> {
        val url = _databaseUrl.value
        return try {
            val uid = requireUid()
            val trimmedName = name.trim()
            require(trimmedName.length in 1..60) { "Tên phòng phải từ 1 đến 60 ký tự." }
            val db = getDatabaseForUrl(url)
            val newRef = db.getReference("rooms").push()
            val roomId = newRef.key ?: throw IllegalStateException("Không thể tạo ID phòng.")
            val payload = mapOf(
                "id" to roomId,
                "name" to trimmedName,
                "description" to description.trim().take(120),
                "iconName" to iconName,
                "createdByUid" to uid,
                "createdByName" to creatorName,
                "lastMessageText" to "Phòng mới đã được tạo",
                "lastSenderName" to creatorName,
                "lastMessageAt" to ServerValue.TIMESTAMP,
                "createdAt" to ServerValue.TIMESTAMP
            )
            newRef.setValue(payload).await()
            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "createRoom failed", e)
            _lastError.value = e.localizedMessage
            Result.failure(e)
        }
    }

    fun observeMessages(roomId: String): Flow<Result<List<ChatMessage>>> =
        _databaseUrl.flatMapLatest { url ->
            callbackFlow {
                val db = try {
                    getDatabaseForUrl(url)
                } catch (e: Exception) {
                    trySend(Result.failure(e))
                    close()
                    return@callbackFlow
                }

                val query = db.getReference("messages")
                    .child(roomId)
                    .orderByChild("timestamp")
                    .limitToLast(150)

                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val messages = snapshot.children.mapNotNull { child ->
                            try {
                                child.getValue(ChatMessage::class.java)?.let { msg ->
                                    if (msg.id.isBlank()) msg.copy(id = child.key.orEmpty()) else msg
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Failed parsing message ${child.key}", e)
                                null
                            }
                        }.sortedBy { it.timestamp }
                        _lastError.value = null
                        trySend(Result.success(messages))
                    }

                    override fun onCancelled(error: DatabaseError) {
                        Log.e(TAG, "observeMessages($roomId) cancelled: ${error.message}")
                        _lastError.value = error.message
                        trySend(Result.failure(error.toException()))
                    }
                }
                query.addValueEventListener(listener)
                awaitClose { query.removeEventListener(listener) }
            }
        }

    suspend fun sendMessage(
        roomId: String,
        senderName: String,
        senderAvatarColor: String,
        text: String
    ): Result<Unit> {
        val url = _databaseUrl.value
        return try {
            val uid = requireUid()
            val trimmed = text.trim()
            require(trimmed.isNotEmpty() && trimmed.length <= 2000) {
                "Tin nhắn phải từ 1 đến 2000 ký tự."
            }
            val db = getDatabaseForUrl(url)
            val msgRef = db.getReference("messages").child(roomId).push()
            val msgId = msgRef.key ?: throw IllegalStateException("Không thể tạo ID tin nhắn.")

            val msgPayload = mapOf(
                "id" to msgId,
                "roomId" to roomId,
                "senderUid" to uid,
                "senderName" to senderName,
                "senderAvatarColor" to senderAvatarColor,
                "text" to trimmed,
                "timestamp" to ServerValue.TIMESTAMP
            )

            val roomSummaryUpdates = mapOf(
                "lastMessageText" to trimmed.take(100),
                "lastSenderName" to senderName,
                "lastMessageAt" to ServerValue.TIMESTAMP
            )

            msgRef.setValue(msgPayload).await()
            db.getReference("rooms").child(roomId).updateChildren(roomSummaryUpdates).await()
            // Clear typing flag after sending
            db.getReference("typing").child(roomId).child(uid).removeValue()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "sendMessage failed", e)
            _lastError.value = e.localizedMessage
            Result.failure(e)
        }
    }

    fun setTyping(roomId: String, displayName: String, isTyping: Boolean) {
        val uid = activeGuestId.takeIf { it.isNotBlank() } ?: return
        val url = _databaseUrl.value
        try {
            val typingRef = getDatabaseForUrl(url).getReference("typing").child(roomId).child(uid)
            if (isTyping) {
                typingRef.onDisconnect().removeValue()
                typingRef.setValue(
                    mapOf(
                        "uid" to uid,
                        "displayName" to displayName,
                        "updatedAt" to ServerValue.TIMESTAMP
                    )
                )
            } else {
                typingRef.removeValue()
            }
        } catch (e: Exception) {
            Log.w(TAG, "setTyping failed: ${e.message}")
        }
    }

    fun observeTyping(roomId: String, currentUid: String): Flow<List<TypingMember>> =
        _databaseUrl.flatMapLatest { url ->
            callbackFlow {
                val db = try {
                    getDatabaseForUrl(url)
                } catch (_: Exception) {
                    trySend(emptyList())
                    close()
                    return@callbackFlow
                }

                val ref = db.getReference("typing").child(roomId)
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val now = System.currentTimeMillis()
                        val activeTypers = snapshot.children.mapNotNull { child ->
                            child.getValue(TypingMember::class.java)
                        }.filter { member ->
                            member.uid.isNotBlank() &&
                                member.uid != currentUid &&
                                (member.updatedAt == 0L || kotlin.math.abs(now - member.updatedAt) < 30_000L)
                        }
                        trySend(activeTypers)
                    }

                    override fun onCancelled(error: DatabaseError) {
                        trySend(emptyList())
                    }
                }
                ref.addValueEventListener(listener)
                awaitClose { ref.removeEventListener(listener) }
            }
        }

    fun setupPresence(displayName: String) {
        val uid = activeGuestId.takeIf { it.isNotBlank() } ?: return
        val url = _databaseUrl.value
        try {
            val db = getDatabaseForUrl(url)
            val presenceRef = db.getReference("presence").child(uid)
            val connectedRef = db.getReference(".info/connected")
            connectedRef.addListenerForSingleValueEvent(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val connected = snapshot.getValue(Boolean::class.java) ?: false
                    if (connected) {
                        presenceRef.onDisconnect().setValue(
                            mapOf(
                                "uid" to uid,
                                "displayName" to displayName,
                                "online" to false,
                                "lastSeen" to ServerValue.TIMESTAMP
                            )
                        )
                        presenceRef.setValue(
                            mapOf(
                                "uid" to uid,
                                "displayName" to displayName,
                                "online" to true,
                                "lastSeen" to ServerValue.TIMESTAMP
                            )
                        )
                    }
                }

                override fun onCancelled(error: DatabaseError) {}
            })
        } catch (e: Exception) {
            Log.w(TAG, "setupPresence failed: ${e.message}")
        }
    }

    suspend fun markOffline() {
        val uid = activeGuestId.takeIf { it.isNotBlank() } ?: return
        val url = _databaseUrl.value
        try {
            getDatabaseForUrl(url).getReference("presence").child(uid).updateChildren(
                mapOf(
                    "online" to false,
                    "lastSeen" to ServerValue.TIMESTAMP
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "markOffline failed: ${e.message}")
        }
    }

    fun observeOnlineUsers(): Flow<List<PresenceInfo>> =
        combine(_databaseUrl, _refreshTrigger) { url, _ -> url }.flatMapLatest { url ->
            callbackFlow {
                val db = try {
                    getDatabaseForUrl(url)
                } catch (_: Exception) {
                    trySend(emptyList())
                    close()
                    return@callbackFlow
                }

                val ref = db.getReference("presence")
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val users = snapshot.children.mapNotNull { child ->
                            child.getValue(PresenceInfo::class.java)
                        }.filter { it.online }
                        trySend(users)
                    }

                    override fun onCancelled(error: DatabaseError) {
                        trySend(emptyList())
                    }
                }
                ref.addValueEventListener(listener)
                awaitClose { ref.removeEventListener(listener) }
            }
        }

    suspend fun syncFcmTokenToRtdb(displayName: String, token: String) {
        val uid = activeGuestId.takeIf { it.isNotBlank() } ?: return
        if (token.isBlank()) return
        val url = _databaseUrl.value
        try {
            getDatabaseForUrl(url).getReference("userTokens").child(uid).setValue(
                mapOf(
                    "token" to token,
                    "displayName" to displayName,
                    "updatedAt" to ServerValue.TIMESTAMP
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "syncFcmTokenToRtdb failed: ${e.message}")
        }
    }

    private companion object {
        const val TAG = "RealtimeChatRepo"
    }
}
