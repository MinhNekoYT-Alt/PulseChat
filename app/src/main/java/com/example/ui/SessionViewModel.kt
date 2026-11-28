package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppPreferences
import com.example.data.model.ChatRoom
import com.example.data.model.PresenceInfo
import com.example.data.model.RtdbConnectionStatus
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.remote.RealtimeChatRepository
import com.google.firebase.Firebase
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.messaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class SessionViewModel(
    val chatRepository: RealtimeChatRepository,
    private val appPreferences: AppPreferences
) : ViewModel() {

    val profileState: StateFlow<UiState<UserProfile?>> = appPreferences.guestProfileFlow
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error reading guest profile", error)
            emit(UiState.Error(error.message ?: "Không thể tải hồ sơ khách"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val connectionStatus: StateFlow<RtdbConnectionStatus> = chatRepository.observeConnectionStatus()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = RtdbConnectionStatus.Connecting
        )

    val roomsState: StateFlow<UiState<List<ChatRoom>>> = chatRepository.observeRooms()
        .map { result ->
            result.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.localizedMessage ?: "Không thể kết nối Realtime Database") }
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val onlineUsers: StateFlow<List<PresenceInfo>> = chatRepository.observeOnlineUsers()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val subscribedTopics: StateFlow<Set<String>> = appPreferences.subscribedTopicsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptySet()
        )

    val fcmToken: StateFlow<String?> = appPreferences.fcmTokenFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    val localAlertsEnabled: StateFlow<Boolean> = appPreferences.localAlertsEnabledFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = true
        )

    val activeRtdbUrl: StateFlow<String> = chatRepository.databaseUrl

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isSavingProfile = MutableStateFlow(false)
    val isSavingProfile: StateFlow<Boolean> = _isSavingProfile.asStateFlow()

    private var lastInitializedKey: String? = null

    init {
        viewModelScope.launch {
            val savedUrl = appPreferences.getRtdbUrl()
            if (!savedUrl.isNullOrBlank()) {
                chatRepository.updateDatabaseUrl(savedUrl)
            }
            val guestId = appPreferences.getOrCreateGuestId()
            chatRepository.setGuestId(guestId)
            refreshFcmToken()
        }
    }

    fun onProfileLoaded(profile: UserProfile) {
        chatRepository.setGuestId(profile.userId)
        val key = "${profile.userId}:${profile.displayName}"
        if (lastInitializedKey != key) {
            lastInitializedKey = key
            chatRepository.setupPresence(profile.displayName)
            viewModelScope.launch {
                chatRepository.ensureDefaultRoomIfEmpty(profile.displayName)
                val token = fcmToken.value ?: appPreferences.fcmTokenFlow.first()
                if (!token.isNullOrBlank()) {
                    chatRepository.syncFcmTokenToRtdb(profile.displayName, token)
                }
            }
        }
    }

    fun seedDefaultRoomIfEmpty(displayName: String) {
        viewModelScope.launch {
            chatRepository.ensureDefaultRoomIfEmpty(displayName)
        }
    }

    fun retryRtdbConnection(displayName: String) {
        viewModelScope.launch {
            chatRepository.retryConnection()
            chatRepository.setupPresence(displayName)
            chatRepository.ensureDefaultRoomIfEmpty(displayName)
        }
    }

    @Suppress("DEPRECATION")
    fun refreshFcmToken() {
        viewModelScope.launch {
            try {
                val token = FirebaseMessaging.getInstance().token.await()
                if (token.isNotBlank()) {
                    appPreferences.saveFcmToken(token)
                    val currentName = (profileState.value as? UiState.Success)?.data?.displayName
                    if (!currentName.isNullOrBlank()) {
                        chatRepository.syncFcmTokenToRtdb(currentName, token)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Unable to fetch FCM token: ${e.message}")
            }
        }
    }

    fun saveDisplayName(
        displayName: String,
        avatarColorHex: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSavingProfile.value = true
            try {
                val profile = appPreferences.saveGuestProfile(displayName, avatarColorHex)
                chatRepository.setGuestId(profile.userId)
                lastInitializedKey = "${profile.userId}:${profile.displayName}"
                chatRepository.setupPresence(profile.displayName)
                chatRepository.ensureDefaultRoomIfEmpty(profile.displayName)
                val token = fcmToken.value ?: appPreferences.fcmTokenFlow.first()
                if (!token.isNullOrBlank()) {
                    chatRepository.syncFcmTokenToRtdb(profile.displayName, token)
                }
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = e.localizedMessage ?: "Không thể lưu tên khách"
            } finally {
                _isSavingProfile.value = false
            }
        }
    }

    fun createRoom(
        name: String,
        description: String,
        iconName: String,
        creatorName: String,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val result = chatRepository.createRoom(name, description, iconName, creatorName)
            result.fold(
                onSuccess = { roomId -> onCreated(roomId) },
                onFailure = { error ->
                    _actionMessage.value = error.localizedMessage ?: "Không thể tạo phòng chat"
                }
            )
        }
    }

    fun updateRtdbUrl(newUrl: String?) {
        viewModelScope.launch {
            val cleaned = newUrl?.trim()?.takeIf { it.isNotEmpty() }
            if (cleaned != null && !cleaned.startsWith("https://")) {
                _actionMessage.value = "URL Realtime Database phải bắt đầu bằng https://"
                return@launch
            }
            appPreferences.setRtdbUrl(cleaned)
            chatRepository.updateDatabaseUrl(cleaned)
            val profile = (profileState.value as? UiState.Success)?.data
            if (profile != null) {
                chatRepository.setGuestId(profile.userId)
                chatRepository.setupPresence(profile.displayName)
                chatRepository.ensureDefaultRoomIfEmpty(profile.displayName)
            }
            _actionMessage.value = if (cleaned == null) {
                "Đã khôi phục URL mặc định"
            } else {
                "Đã cập nhật URL Realtime Database"
            }
        }
    }

    fun toggleRoomTopicSubscription(roomId: String, roomName: String) {
        viewModelScope.launch {
            val topic = "room_${roomId.replace(Regex("[^a-zA-Z0-9-_.~%]"), "_")}"
            val currentlySubscribed = subscribedTopics.value.contains(roomId)
            try {
                if (currentlySubscribed) {
                    Firebase.messaging.unsubscribeFromTopic(topic).await()
                    appPreferences.setTopicSubscribed(roomId, false)
                    _actionMessage.value = "Đã tắt thông báo đẩy cho $roomName"
                } else {
                    Firebase.messaging.subscribeToTopic(topic).await()
                    appPreferences.setTopicSubscribed(roomId, true)
                    _actionMessage.value = "Đã bật thông báo đẩy cho $roomName"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Topic subscription error", e)
                _actionMessage.value = "Không thể cập nhật chủ đề FCM: ${e.localizedMessage}"
            }
        }
    }

    fun toggleLocalAlerts(enabled: Boolean) {
        viewModelScope.launch {
            appPreferences.setLocalAlertsEnabled(enabled)
        }
    }

    fun resetGuestProfile() {
        viewModelScope.launch {
            withContext(NonCancellable) {
                lastInitializedKey = null
                chatRepository.markOffline()
                appPreferences.clearGuestProfile()
            }
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    private companion object {
        const val TAG = "SessionViewModel"
    }
}
