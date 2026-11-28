package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val avatarColorHex: String = "#4F46E5",
    val photoUrl: String? = null,
    val fcmToken: String? = null,
    val rtdbUrl: String? = null,
    val notificationsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object AvatarPalette {
    val hexOptions: List<String> = listOf(
        "#4F46E5", // Electric Indigo
        "#0F766E", // Deep Teal
        "#10B981", // Emerald Mint
        "#E11D48", // Crimson Rose
        "#D97706", // Warm Amber
        "#7C3AED", // Royal Violet
        "#0284C7", // Cerulean Sky
        "#DB2777"  // Berry Pink
    )
}
