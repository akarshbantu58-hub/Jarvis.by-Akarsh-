package com.example.core

import android.Manifest
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.accessibility.JarvisAccessibilityService

enum class PermissionKind {
    MICROPHONE,
    NOTIFICATIONS,
    OVERLAY,
    ACCESSIBILITY,
    DEFAULT_ASSISTANT,
    LOCATION,
    CAMERA
}

data class PermissionStatusItem(
    val kind: PermissionKind,
    val title: String,
    val purpose: String,
    val isGranted: Boolean,
    val isOptional: Boolean,
    val disableInstructions: String
)

class PermissionManager(private val context: Context) {

    fun isMicrophoneGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun isNotificationGranted(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    fun isOverlayGranted(): Boolean = Settings.canDrawOverlays(context)

    fun isAccessibilityEnabled(): Boolean {
        if (JarvisAccessibilityService.isConnected.value) return true
        val expected = ComponentName(context, JarvisAccessibilityService::class.java).flattenToString()
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    fun isDefaultAssistant(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                return roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
            }
        }
        val current = Settings.Secure.getString(context.contentResolver, "assistant").orEmpty()
        return current.contains(context.packageName, ignoreCase = true)
    }

    fun isLocationGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun isCameraGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    fun getAllStatuses(): List<PermissionStatusItem> = listOf(
        PermissionStatusItem(
            kind = PermissionKind.MICROPHONE,
            title = "Microphone (Voice & Wake Word)",
            purpose = "Required only when you tap Speak or enable the hands-free foreground listener.",
            isGranted = isMicrophoneGranted(),
            isOptional = false,
            disableInstructions = "Android Settings > Apps > JARVIS AI > Permissions > Microphone"
        ),
        PermissionStatusItem(
            kind = PermissionKind.NOTIFICATIONS,
            title = "Notifications",
            purpose = "Displays persistent foreground service controls, reminders, and timer alerts.",
            isGranted = isNotificationGranted(),
            isOptional = false,
            disableInstructions = "Android Settings > Apps > JARVIS AI > Notifications"
        ),
        PermissionStatusItem(
            kind = PermissionKind.OVERLAY,
            title = "Floating Assistant Overlay",
            purpose = "Allows the draggable JARVIS orb to float over other apps when you turn it on.",
            isGranted = isOverlayGranted(),
            isOptional = false,
            disableInstructions = "Android Settings > Apps > Special app access > Display over other apps"
        ),
        PermissionStatusItem(
            kind = PermissionKind.ACCESSIBILITY,
            title = "Accessibility Service",
            purpose = "Lets JARVIS read visible UI elements and execute approved steps in WhatsApp, Instagram, and other apps.",
            isGranted = isAccessibilityEnabled(),
            isOptional = false,
            disableInstructions = "Android Settings > Accessibility > Installed apps > JARVIS AI"
        ),
        PermissionStatusItem(
            kind = PermissionKind.DEFAULT_ASSISTANT,
            title = "Default Digital Assistant",
            purpose = "Integrates JARVIS with Android system assistant gestures via VoiceInteractionService.",
            isGranted = isDefaultAssistant(),
            isOptional = true,
            disableInstructions = "Android Settings > Apps > Default apps > Digital assistant app"
        ),
        PermissionStatusItem(
            kind = PermissionKind.LOCATION,
            title = "Approximate Location",
            purpose = "Optional coarse location for local weather lookup; manual city entry works without it.",
            isGranted = isLocationGranted(),
            isOptional = true,
            disableInstructions = "Android Settings > Apps > JARVIS AI > Permissions > Location"
        ),
        PermissionStatusItem(
            kind = PermissionKind.CAMERA,
            title = "Camera",
            purpose = "Optional camera access if you choose to capture an image directly inside tools.",
            isGranted = isCameraGranted(),
            isOptional = true,
            disableInstructions = "Android Settings > Apps > JARVIS AI > Permissions > Camera"
        )
    )

    fun createOverlaySettingsIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun createAccessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun createDefaultAssistantRoleIntent(): Intent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
            ) {
                return roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
            }
        }
        return null
    }

    fun createDefaultAssistantSettingsIntent(): Intent =
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun createAppDetailsSettingsIntent(): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
