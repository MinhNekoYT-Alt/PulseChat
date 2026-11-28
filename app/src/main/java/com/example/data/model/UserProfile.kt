package com.example.data.model

data class UserProfile(
    val userId: String = "",
    val displayName: String = "",
    val avatarColorHex: String = "#4F46E5",
    val fcmToken: String? = null,
    val rtdbUrl: String? = null,
    val notificationsEnabled: Boolean = true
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
