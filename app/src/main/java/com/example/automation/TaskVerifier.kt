package com.example.automation

import com.example.accessibility.AccessibilityController

class TaskVerifier(private val accessibilityController: AccessibilityController) {
    fun verifyTargetApp(expectedPackageOrKeyword: String): Pair<Boolean, String> {
        if (!accessibilityController.isServiceActive()) {
            return true to "App intent dispatched (enable Accessibility Service for live UI verification)."
        }
        val activePkg = accessibilityController.currentPackage()
        if (activePkg.isBlank()) {
            return false to "Unable to verify foreground window package."
        }
        val matches = activePkg.contains(expectedPackageOrKeyword, ignoreCase = true) ||
            expectedPackageOrKeyword.contains(activePkg, ignoreCase = true)
        return if (matches) {
            true to "Verified active screen in $activePkg."
        } else {
            false to "Expected $expectedPackageOrKeyword in foreground, but active window is $activePkg."
        }
    }
}

class TaskRecoveryManager(private val accessibilityController: AccessibilityController) {
    fun inspectForRecovery(): String {
        if (!accessibilityController.isServiceActive()) {
            return "Accessibility Service is disabled. Enable it in Permissions to allow UI reinspection."
        }
        val snapshot = accessibilityController.inspectScreen()
            ?: return "Active screen tree unavailable."
        if (snapshot.hasProtectedContent) {
            return "Stopped safely on protected screen (${snapshot.protectionReason})."
        }
        return "Reinspected ${snapshot.packageName} (${snapshot.nodes.size} accessible elements)."
    }
}
