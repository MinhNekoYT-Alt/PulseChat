package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.database.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class ChatRoom(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val iconName: String = "forum",
    val createdByUid: String = "",
    val createdByName: String = "",
    val lastMessageText: String = "",
    val lastSenderName: String = "",
    val lastMessageAt: Long = 0L,
    val createdAt: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    val id: String = "",
    val roomId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderAvatarColor: String = "#4F46E5",
    val text: String = "",
    val timestamp: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class TypingMember(
    val uid: String = "",
    val displayName: String = "",
    val updatedAt: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class PresenceInfo(
    val uid: String = "",
    val displayName: String = "",
    val online: Boolean = false,
    val lastSeen: Long = 0L
)

sealed interface RtdbConnectionStatus {
    data object Connecting : RtdbConnectionStatus
    data class Connected(val databaseUrl: String) : RtdbConnectionStatus
    data class Disconnected(val databaseUrl: String, val reason: String? = null) : RtdbConnectionStatus
}
