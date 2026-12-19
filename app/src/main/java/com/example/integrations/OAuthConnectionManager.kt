package com.example.integrations

import android.content.Context
import android.content.SharedPreferences

/**
 * Secure metadata tracker for service connections and OAuth status.
 * NEVER collects or stores app passwords. Supports master disconnect & token wipe.
 */
class OAuthConnectionManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(
        "jarvis_oauth_connections",
        Context.MODE_PRIVATE
    )

    fun isConnected(appId: String): Boolean = prefs.getBoolean("conn_$appId", false)

    fun connect(appId: String, modeLabel: String = "Intent/Local") {
        prefs.edit()
            .putBoolean("conn_$appId", true)
            .putString("mode_$appId", modeLabel)
            .putLong("time_$appId", System.currentTimeMillis())
            .apply()
    }

    fun disconnect(appId: String) {
        prefs.edit()
            .remove("conn_$appId")
            .remove("mode_$appId")
            .remove("time_$appId")
            .apply()
    }

    fun masterDisconnectAll() {
        prefs.edit().clear().apply()
    }

    fun getConnectionMode(appId: String): String =
        prefs.getString("mode_$appId", "Not connected").orEmpty()
}
