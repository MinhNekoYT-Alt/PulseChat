package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pulsechat_prefs")

class AppPreferences(private val context: Context) {
    private val appContext = context.applicationContext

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
        val KEY_RTDB_URL = stringPreferencesKey("rtdb_url")
        val KEY_FCM_TOKEN = stringPreferencesKey("fcm_token")
        val KEY_SUBSCRIBED_TOPICS = stringSetPreferencesKey("subscribed_topics")
        val KEY_LOCAL_ALERTS_ENABLED = booleanPreferencesKey("local_alerts_enabled")
    }
}
