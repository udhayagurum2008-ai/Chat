package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.notifications.ChatNotificationManager
import com.example.ui.navigation.CampusMeshApp
import com.example.ui.theme.CampusMeshTheme
import com.example.ui.viewmodel.CampusMeshViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: CampusMeshViewModel by viewModels {
        CampusMeshViewModel.factory((application as CampusMeshApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
            CampusMeshTheme(
                themeMode = prefs.themeMode,
                textSize = prefs.chatTextSize,
                reduceMotionPreference = prefs.reduceMotion,
            ) {
                CampusMeshApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshHardwareHealth(this)
    }

    private fun handleIntent(intent: Intent?) {
        val conversationId = intent?.getStringExtra(ChatNotificationManager.EXTRA_CONVERSATION_ID)
        if (!conversationId.isNullOrBlank()) {
            viewModel.requestOpenConversation(conversationId)
        }
    }
}
