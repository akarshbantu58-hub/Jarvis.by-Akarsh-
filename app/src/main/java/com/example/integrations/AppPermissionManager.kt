package com.example.integrations

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.example.core.PermissionManager
import com.example.notifications.JarvisNotificationListenerService

/**
 * Checks required permissions per app integration profile honestly and supplies
 * system Settings intents when a user chooses to grant a permission.
 */
class AppPermissionManager(
    private val context: Context,
    private val permissionManager: PermissionManager
) {
    fun getMissingPermissions(profile: AppCapabilityProfile): List<String> {
        val missing = mutableListOf<String>()
        profile.requiredPermissions.forEach { perm ->
            when {
                perm.contains("Accessibility", ignoreCase = true) && !permissionManager.isAccessibilityEnabled() ->
                    missing.add("Accessibility Service")
                perm.contains("Notification", ignoreCase = true) && !JarvisNotificationListenerService.isPermissionGranted(context) ->
                    missing.add("Notification Access")
                perm.contains("Camera", ignoreCase = true) -> {
                    val granted = permissionManager.getAllStatuses()
                        .firstOrNull { it.kind == com.example.core.PermissionKind.CAMERA }?.isGranted == true
                    if (!granted) missing.add("Camera Permission")
                }
            }
        }
        return missing.distinct()
    }

    fun openNotificationListenerSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
