package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pulsechat_prefs")

class AppPreferences(private val context: Context) {
    private val appContext = context.applicationContext

    val guestProfileFlow: Flow<UserProfile?> = appContext.dataStore.data.map { prefs ->
        val guestId = prefs[KEY_GUEST_ID]?.takeIf { it.isNotBlank() }
        val displayName = prefs[KEY_DISPLAY_NAME]?.trim()?.takeIf { it.isNotEmpty() }
        if (guestId != null && displayName != null) {
            UserProfile(
                userId = guestId,
                displayName = displayName,
                avatarColorHex = prefs[KEY_AVATAR_COLOR] ?: "#4F46E5",
                fcmToken = prefs[KEY_FCM_TOKEN]?.takeIf { it.isNotBlank() },
                rtdbUrl = prefs[KEY_RTDB_URL]?.takeIf { it.isNotBlank() },
                notificationsEnabled = prefs[KEY_LOCAL_ALERTS_ENABLED] ?: true
            )
        } else {
            null
        }
    }

    val rtdbUrlFlow: Flow<String?> = appContext.dataStore.data.map { prefs ->
        prefs[KEY_RTDB_URL]?.takeIf { it.isNotBlank() }
    }

    val fcmTokenFlow: Flow<String?> = appContext.dataStore.data.map { prefs ->
        prefs[KEY_FCM_TOKEN]?.takeIf { it.isNotBlank() }
    }

    val subscribedTopicsFlow: Flow<Set<String>> = appContext.dataStore.data.map { prefs ->
        prefs[KEY_SUBSCRIBED_TOPICS] ?: emptySet()
    }

    val localAlertsEnabledFlow: Flow<Boolean> = appContext.dataStore.data.map { prefs ->
        prefs[KEY_LOCAL_ALERTS_ENABLED] ?: true
    }

    suspend fun getOrCreateGuestId(): String {
        val current = appContext.dataStore.data.first()[KEY_GUEST_ID]?.takeIf { it.isNotBlank() }
        if (current != null) return current
        val created = "guest_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        appContext.dataStore.edit { prefs ->
            prefs[KEY_GUEST_ID] = prefs[KEY_GUEST_ID]?.takeIf { it.isNotBlank() } ?: created
        }
        return appContext.dataStore.data.first()[KEY_GUEST_ID] ?: created
    }

    suspend fun getGuestProfileSnapshot(): UserProfile? = guestProfileFlow.first()

    suspend fun saveGuestProfile(displayName: String, avatarColorHex: String): UserProfile {
        val trimmedName = displayName.trim()
        require(trimmedName.length in 2..30) {
            "Tên hiển thị phải từ 2 đến 30 ký tự."
        }
        val guestId = getOrCreateGuestId()
        appContext.dataStore.edit { prefs ->
            prefs[KEY_GUEST_ID] = guestId
            prefs[KEY_DISPLAY_NAME] = trimmedName
            prefs[KEY_AVATAR_COLOR] = avatarColorHex
        }
        val prefs = appContext.dataStore.data.first()
        return UserProfile(
            userId = guestId,
            displayName = trimmedName,
            avatarColorHex = avatarColorHex,
            fcmToken = prefs[KEY_FCM_TOKEN]?.takeIf { it.isNotBlank() },
            rtdbUrl = prefs[KEY_RTDB_URL]?.takeIf { it.isNotBlank() },
            notificationsEnabled = prefs[KEY_LOCAL_ALERTS_ENABLED] ?: true
        )
    }

    suspend fun clearGuestProfile() {
        appContext.dataStore.edit { prefs ->
            prefs.remove(KEY_DISPLAY_NAME)
        }
    }

    suspend fun getRtdbUrl(): String? = rtdbUrlFlow.first()

    suspend fun setRtdbUrl(url: String?) {
        appContext.dataStore.edit { prefs ->
            val trimmed = url?.trim()
            if (trimmed.isNullOrEmpty()) {
                prefs.remove(KEY_RTDB_URL)
            } else {
                prefs[KEY_RTDB_URL] = trimmed
            }
        }
    }

    suspend fun saveFcmToken(token: String) {
        appContext.dataStore.edit { prefs ->
            prefs[KEY_FCM_TOKEN] = token
        }
    }

    suspend fun setTopicSubscribed(roomId: String, subscribed: Boolean) {
        appContext.dataStore.edit { prefs ->
            val current = prefs[KEY_SUBSCRIBED_TOPICS] ?: emptySet()
            prefs[KEY_SUBSCRIBED_TOPICS] = if (subscribed) current + roomId else current - roomId
        }
    }

    suspend fun setLocalAlertsEnabled(enabled: Boolean) {
        appContext.dataStore.edit { prefs ->
            prefs[KEY_LOCAL_ALERTS_ENABLED] = enabled
        }
    }

    private companion object {
        val KEY_GUEST_ID = stringPreferencesKey("guest_id")
        val KEY_DISPLAY_NAME = stringPreferencesKey("guest_display_name")
        val KEY_AVATAR_COLOR = stringPreferencesKey("guest_avatar_color")
        val KEY_RTDB_URL = stringPreferencesKey("rtdb_url")
        val KEY_FCM_TOKEN = stringPreferencesKey("fcm_token")
        val KEY_SUBSCRIBED_TOPICS = stringSetPreferencesKey("subscribed_topics")
        val KEY_LOCAL_ALERTS_ENABLED = booleanPreferencesKey("local_alerts_enabled")
    }
}
