package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.local.AppPreferences
import com.example.data.model.ChatRoom
import com.example.data.model.RtdbConnectionStatus
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.remote.RealtimeChatRepository
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.delay

@Composable
fun PulseChatApp(
    deepLinkRoomId: String?,
    onDeepLinkConsumed: () -> Unit
) {
    val context = LocalContext.current

    val sessionViewModel: SessionViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                SessionViewModel(
                    chatRepository = RealtimeChatRepository(),
                    appPreferences = AppPreferences(app)
                )
            }
        }
    )

    val profileState by sessionViewModel.profileState.collectAsStateWithLifecycle()
    val isSavingProfile by sessionViewModel.isSavingProfile.collectAsStateWithLifecycle()
    val actionMessage by sessionViewModel.actionMessage.collectAsStateWithLifecycle()

    var hasNotificationPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val grantedNow = NotificationHelper.hasNotificationPermission(context)
                if (grantedNow && !hasNotificationPermission) {
                    sessionViewModel.refreshFcmToken()
                }
                hasNotificationPermission = grantedNow
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        if (granted) {
            sessionViewModel.refreshFcmToken()
        }
    }

    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            hasNotificationPermission = true
        }
    }

    when (val state = profileState) {
        is UiState.Loading -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    TextButton(onClick = { sessionViewModel.resetGuestProfile() }) {
                        Text(stringResource(R.string.reset_guest_profile))
                    }
                }
            }
        }

        is UiState.Success -> {
            val profile = state.data
            if (profile == null) {
                NameSetupScreen(
                    isSaving = isSavingProfile,
                    errorMessage = actionMessage,
                    onConfirmName = { chosenName, avatarColor ->
                        sessionViewModel.saveDisplayName(
                            displayName = chosenName,
                            avatarColorHex = avatarColor
                        )
                    }
                )
            } else {
                LaunchedEffect(profile.userId, profile.displayName) {
                    sessionViewModel.onProfileLoaded(profile)
                }

                // Request runtime notification permission gracefully once the guest enters chat
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !NotificationHelper.hasNotificationPermission(context)
                    ) {
                        delay(400L)
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                key(profile.userId) {
                    ChatWorkspace(
                        profile = profile,
                        sessionViewModel = sessionViewModel,
                        hasNotificationPermission = hasNotificationPermission,
                        deepLinkRoomId = deepLinkRoomId,
                        onDeepLinkConsumed = onDeepLinkConsumed,
                        onRequestNotificationPermission = requestNotifications,
                        onResetGuestProfile = { sessionViewModel.resetGuestProfile() }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatWorkspace(
    profile: UserProfile,
    sessionViewModel: SessionViewModel,
    hasNotificationPermission: Boolean,
    deepLinkRoomId: String?,
    onDeepLinkConsumed: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onResetGuestProfile: () -> Unit
) {
    val roomsState by sessionViewModel.roomsState.collectAsStateWithLifecycle()
    val connectionStatus by sessionViewModel.connectionStatus.collectAsStateWithLifecycle()
    val onlineUsers by sessionViewModel.onlineUsers.collectAsStateWithLifecycle()
    val subscribedTopics by sessionViewModel.subscribedTopics.collectAsStateWithLifecycle()
    val fcmToken by sessionViewModel.fcmToken.collectAsStateWithLifecycle()
    val localAlertsEnabled by sessionViewModel.localAlertsEnabled.collectAsStateWithLifecycle()
    val activeRtdbUrl by sessionViewModel.activeRtdbUrl.collectAsStateWithLifecycle()
    val actionMessage by sessionViewModel.actionMessage.collectAsStateWithLifecycle()

    var selectedRoomId by remember { mutableStateOf<String?>(null) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    val rooms = (roomsState as? UiState.Success)?.data.orEmpty()
    val selectedRoom: ChatRoom? = remember(rooms, selectedRoomId) {
        rooms.firstOrNull { it.id == selectedRoomId }
    }

    // Auto-seed default room once RTDB connects if rooms list is empty
    var autoSeedAttempted by remember { mutableStateOf(false) }
    LaunchedEffect(connectionStatus, roomsState) {
        val currentRooms = (roomsState as? UiState.Success)?.data
        if (connectionStatus is RtdbConnectionStatus.Connected &&
            currentRooms != null &&
            currentRooms.isEmpty() &&
            !autoSeedAttempted
        ) {
            autoSeedAttempted = true
            sessionViewModel.seedDefaultRoomIfEmpty(profile.displayName)
        }
    }

    // Handle deep-link from push notification
    LaunchedEffect(deepLinkRoomId, rooms) {
        if (!deepLinkRoomId.isNullOrBlank() && rooms.any { it.id == deepLinkRoomId }) {
            selectedRoomId = deepLinkRoomId
            onDeepLinkConsumed()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            sessionViewModel.clearActionMessage()
        }
    }

    // Foreground alert bridge: notify user when a new message arrives in another room while app is open
    val context = LocalContext.current
    var latestSeenRoomTimestamps by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    LaunchedEffect(rooms, selectedRoomId, localAlertsEnabled) {
        if (latestSeenRoomTimestamps.isEmpty() && rooms.isNotEmpty()) {
            latestSeenRoomTimestamps = rooms.associate { it.id to it.lastMessageAt }
        } else if (rooms.isNotEmpty()) {
            rooms.forEach { room ->
                val prevTs = latestSeenRoomTimestamps[room.id] ?: 0L
                if (room.lastMessageAt > prevTs &&
                    room.id != selectedRoomId &&
                    room.lastSenderName != profile.displayName &&
                    room.lastSenderName != "Hệ thống" &&
                    localAlertsEnabled
                ) {
                    NotificationHelper.showMessageNotification(
                        context = context,
                        title = "${room.lastSenderName} • ${room.name}",
                        body = room.lastMessageText,
                        roomId = room.id,
                        roomName = room.name
                    )
                }
            }
            latestSeenRoomTimestamps = rooms.associate { it.id to it.lastMessageAt }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpandedLayout = maxWidth >= 720.dp

            if (isExpandedLayout) {
                Row(modifier = Modifier.fillMaxSize()) {
                    RoomsScreen(
                        profile = profile,
                        roomsState = roomsState,
                        connectionStatus = connectionStatus,
                        activeRtdbUrl = activeRtdbUrl,
                        onlineUsers = onlineUsers,
                        subscribedTopics = subscribedTopics,
                        selectedRoomId = selectedRoom?.id ?: rooms.firstOrNull()?.id,
                        hasNotificationPermission = hasNotificationPermission,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onSelectRoom = { selectedRoomId = it.id },
                        onCreateRoom = { name, desc, icon ->
                            sessionViewModel.createRoom(name, desc, icon, profile.displayName) { newId ->
                                selectedRoomId = newId
                            }
                        },
                        onRetryConnection = {
                            sessionViewModel.retryRtdbConnection(profile.displayName)
                        },
                        onOpenSettings = { showSettingsSheet = true },
                        modifier = Modifier
                            .weight(0.4f)
                            .fillMaxHeight()
                    )

                    VerticalDivider()

                    val detailRoom = selectedRoom ?: rooms.firstOrNull()
                    if (detailRoom != null) {
                        key(detailRoom.id) {
                            val chatVm: ChatRoomViewModel = viewModel(
                                key = "${profile.userId}_${detailRoom.id}",
                                factory = viewModelFactory {
                                    initializer {
                                        ChatRoomViewModel(
                                            roomId = detailRoom.id,
                                            currentUserId = profile.userId,
                                            chatRepository = sessionViewModel.chatRepository
                                        )
                                    }
                                }
                            )
                            ChatScreen(
                                room = detailRoom,
                                profile = profile,
                                viewModel = chatVm,
                                isTopicSubscribed = subscribedTopics.contains(detailRoom.id),
                                showBackButton = false,
                                onToggleTopicSubscription = {
                                    sessionViewModel.toggleRoomTopicSubscription(detailRoom.id, detailRoom.name)
                                },
                                onBack = { selectedRoomId = null },
                                modifier = Modifier
                                    .weight(0.6f)
                                    .fillMaxHeight()
                            )
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(0.6f)
                                .fillMaxHeight()
                        ) {
                            Text(
                                text = "Chọn một phòng để bắt đầu trò chuyện",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                val activeRoom = selectedRoom
                if (activeRoom == null) {
                    RoomsScreen(
                        profile = profile,
                        roomsState = roomsState,
                        connectionStatus = connectionStatus,
                        activeRtdbUrl = activeRtdbUrl,
                        onlineUsers = onlineUsers,
                        subscribedTopics = subscribedTopics,
                        selectedRoomId = null,
                        hasNotificationPermission = hasNotificationPermission,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onSelectRoom = { selectedRoomId = it.id },
                        onCreateRoom = { name, desc, icon ->
                            sessionViewModel.createRoom(name, desc, icon, profile.displayName) { newId ->
                                selectedRoomId = newId
                            }
                        },
                        onRetryConnection = {
                            sessionViewModel.retryRtdbConnection(profile.displayName)
                        },
                        onOpenSettings = { showSettingsSheet = true }
                    )
                } else {
                    key(activeRoom.id) {
                        val chatVm: ChatRoomViewModel = viewModel(
                            key = "${profile.userId}_${activeRoom.id}",
                            factory = viewModelFactory {
                                initializer {
                                    ChatRoomViewModel(
                                        roomId = activeRoom.id,
                                        currentUserId = profile.userId,
                                        chatRepository = sessionViewModel.chatRepository
                                    )
                                }
                            }
                        )
                        ChatScreen(
                            room = activeRoom,
                            profile = profile,
                            viewModel = chatVm,
                            isTopicSubscribed = subscribedTopics.contains(activeRoom.id),
                            showBackButton = true,
                            onToggleTopicSubscription = {
                                sessionViewModel.toggleRoomTopicSubscription(activeRoom.id, activeRoom.name)
                            },
                            onBack = { selectedRoomId = null }
                        )
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        SettingsSheet(
            profile = profile,
            fcmToken = fcmToken,
            localAlertsEnabled = localAlertsEnabled,
            hasNotificationPermission = hasNotificationPermission,
            activeRtdbUrl = activeRtdbUrl,
            connectionStatus = connectionStatus,
            onDismiss = { showSettingsSheet = false },
            onSaveProfile = { name, colorHex ->
                sessionViewModel.saveDisplayName(name, colorHex) {
                    showSettingsSheet = false
                }
            },
            onToggleAlerts = { sessionViewModel.toggleLocalAlerts(it) },
            onRequestNotificationPermission = onRequestNotificationPermission,
            onSaveRtdbUrl = { sessionViewModel.updateRtdbUrl(it) },
            onResetGuestProfile = {
                showSettingsSheet = false
                onResetGuestProfile()
            }
        )
    }
}
