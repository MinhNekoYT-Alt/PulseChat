package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.notifications.NotificationHelper
import com.example.ui.PulseChatApp
import com.example.ui.theme.PulseChatTheme

class MainActivity : ComponentActivity() {

    private var deepLinkRoomId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.ensureNotificationChannel(this)
        deepLinkRoomId = intent?.getStringExtra(NotificationHelper.EXTRA_ROOM_ID)

        setContent {
            PulseChatTheme {
                PulseChatApp(
                    deepLinkRoomId = deepLinkRoomId,
                    onDeepLinkConsumed = { deepLinkRoomId = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val roomId = intent.getStringExtra(NotificationHelper.EXTRA_ROOM_ID)
        if (!roomId.isNullOrBlank()) {
            deepLinkRoomId = roomId
        }
    }
}
