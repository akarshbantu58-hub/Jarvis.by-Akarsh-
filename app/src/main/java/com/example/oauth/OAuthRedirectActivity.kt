package com.example.oauth

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.example.JarvisApplication
import com.example.MainActivity
import kotlinx.coroutines.launch

/**
 * Dedicated OAuth 2.0 redirect receiver for verified URI `jarvisai://oauth/callback`.
 * Immediately forwards the URI to [UniversalOAuthManager] for strict allowlist & CSRF
 * state validation, then returns the user to [MainActivity].
 */
class OAuthRedirectActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val callbackUri = intent?.data
        val app = application as? JarvisApplication

        if (callbackUri != null && app != null) {
            lifecycleScope.launch {
                app.container.universalOAuthManager.handleRedirectUri(callbackUri)
                returnToMainApp()
            }
        } else {
            returnToMainApp()
        }
    }

    private fun returnToMainApp() {
        val next = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_OAUTH_CALLBACK_HANDLED, true)
        }
        startActivity(next)
        finish()
    }

    companion object {
        const val EXTRA_OAUTH_CALLBACK_HANDLED = "extra_oauth_callback_handled"
    }
}
