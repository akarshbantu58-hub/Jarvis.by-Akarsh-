package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.JarvisViewModel
import com.example.ui.navigation.JarvisRootApp
import com.example.ui.theme.JarvisTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI, ViewModel, or Firebase call
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            val viewModel: JarvisViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            JarvisTheme(
                themeMode = settings.themeMode,
                accentPreset = settings.accentPreset,
                customAccentArgb = settings.customAccentArgb
            ) {
                JarvisRootApp(viewModel = viewModel)
            }
        }
        handleAssistantLaunchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAssistantLaunchIntent(intent)
    }

    private fun handleAssistantLaunchIntent(launchIntent: Intent?) {
        if (launchIntent?.getBooleanExtra(com.example.oauth.OAuthRedirectActivity.EXTRA_OAUTH_CALLBACK_HANDLED, false) == true) {
            val vm = ViewModelProvider(this)[JarvisViewModel::class.java]
            vm.refreshOAuthAccounts()
            launchIntent.removeExtra(com.example.oauth.OAuthRedirectActivity.EXTRA_OAUTH_CALLBACK_HANDLED)
        }
        if (launchIntent?.getBooleanExtra(com.example.overlay.JarvisOverlayService.EXTRA_OPEN_CHAT, false) == true) {
            val vm = ViewModelProvider(this)[JarvisViewModel::class.java]
            vm.requestOpenChat()
            launchIntent.removeExtra(com.example.overlay.JarvisOverlayService.EXTRA_OPEN_CHAT)
        }
        val action = launchIntent?.action ?: return
        if (action == Intent.ACTION_ASSIST ||
            action == Intent.ACTION_VOICE_COMMAND ||
            action == Intent.ACTION_SEARCH_LONG_PRESS
        ) {
            val vm = ViewModelProvider(this)[JarvisViewModel::class.java]
            vm.startVoiceCommandCapture()
        }
    }
}
