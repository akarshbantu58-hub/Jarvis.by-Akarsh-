package com.example.notifications

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CapturedNotificationItem(
    val id: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val preview: String,
    val timestamp: Long,
    val isQuestion: Boolean,
    val categoryHint: String
)

/**
 * User-opt-in NotificationListenerService keeping only a small bounded in-memory buffer
 * of non-sensitive notification metadata so JARVIS can organize notifications and prepare
 * reply suggestions when explicitly asked. Sensitive/finance/OTP notifications are skipped.
 */
class JarvisNotificationListenerService : NotificationListenerService() {
    companion object {
        private const val MAX_BUFFER = 30
        private val SENSITIVE_KEYWORDS = listOf("otp", "verification code", "one-time", "pin", "password", "cvv", "transaction", "debited", "credited")
        private val BLOCKED_FINANCE_PACKAGES = setOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "com.paypal.android.p2pmobile",
            "com.csam.icici.bank.imobile",
            "com.sbi.lotusintouch",
            "com.snapwork.hdfc"
        )

        private val _recentNotifications = MutableStateFlow<List<CapturedNotificationItem>>(emptyList())
        val recentNotifications: StateFlow<List<CapturedNotificationItem>> = _recentNotifications.asStateFlow()

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun isPermissionGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            val target = ComponentName(context, JarvisNotificationListenerService::class.java).flattenToString()
            return flat.contains(target)
        }

        fun clearBuffer() {
            _recentNotifications.value = emptyList()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
    }

    override fun onListenerDisconnected() {
        _isConnected.value = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        val pkg = posted.packageName ?: return
        if (pkg == packageName || pkg in BLOCKED_FINANCE_PACKAGES) return
        val extras = posted.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val combinedLower = "$title $text".lowercase()
        if (SENSITIVE_KEYWORDS.any { it in combinedLower }) return

        val category = when {
            pkg.contains("whatsapp") || pkg.contains("telegram") || pkg.contains("signal") ||
                pkg.contains("messaging") || pkg.contains("orca") || pkg.contains("discord") ||
                pkg.contains("slack") -> "Messages"
            pkg.contains("gm") || pkg.contains("outlook") -> "Email"
            pkg.contains("instagram") || pkg.contains("facebook") || pkg.contains("twitter") ||
                pkg.contains("linkedin") || pkg.contains("reddit") -> "Social"
            else -> "General"
        }

        val appLabel = runCatching {
            val pm = applicationContext.packageManager
            val appInfo = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(appInfo).toString()
        }.getOrDefault(pkg.substringAfterLast('.'))

        val item = CapturedNotificationItem(
            id = "${posted.id}_${posted.postTime}",
            packageName = pkg,
            appLabel = appLabel,
            title = title.take(80),
            preview = text.take(180),
            timestamp = posted.postTime,
            isQuestion = text.contains('?'),
            categoryHint = category
        )

        val updated = (listOf(item) + _recentNotifications.value.filterNot { it.id == item.id })
            .take(MAX_BUFFER)
        _recentNotifications.value = updated
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val key = sbn ?: return
        val targetId = "${key.id}_${key.postTime}"
        _recentNotifications.value = _recentNotifications.value.filterNot { it.id == targetId }
    }
}
