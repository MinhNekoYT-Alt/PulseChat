package com.example.notifications

import android.util.Log
import com.example.data.local.AppPreferences
import com.example.data.remote.RealtimeChatRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PulseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "Refreshed FCM token received")
        serviceScope.launch {
            val prefs = AppPreferences(applicationContext)
            prefs.saveFcmToken(token)
            val guestProfile = prefs.getGuestProfileSnapshot()
            if (guestProfile != null) {
                RealtimeChatRepository(
                    initialCustomUrl = guestProfile.rtdbUrl,
                    initialGuestId = guestProfile.userId
                ).syncFcmTokenToRtdb(guestProfile.displayName, token)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val roomId = data["roomId"]
        val roomName = data["roomName"]
        val senderName = data["senderName"]

        val title = message.notification?.title
            ?: senderName?.let { name ->
                if (!roomName.isNullOrBlank()) "$name • $roomName" else name
            }
            ?: roomName
            ?: "PulseChat"

        val body = message.notification?.body
            ?: data["body"]
            ?: data["text"]
            ?: "Bạn có tin nhắn mới"

        serviceScope.launch {
            val alertsEnabled = AppPreferences(applicationContext).localAlertsEnabledFlow.first()
            if (alertsEnabled) {
                NotificationHelper.showMessageNotification(
                    context = applicationContext,
                    title = title,
                    body = body,
                    roomId = roomId,
                    roomName = roomName
                )
            }
        }
    }

    private companion object {
        const val TAG = "PulseMessagingService"
    }
}
