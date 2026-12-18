package com.example.accessibility

import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import com.example.core.InstalledAppsProvider
import kotlinx.coroutines.delay

class AccessibilityController {
    private val parser = AccessibilityTreeParser()
    private val finder = ElementFinder()
    private val executor = ActionExecutor(finder)

    fun isServiceActive(): Boolean = JarvisAccessibilityService.isConnected.value

    fun currentPackage(): String = JarvisAccessibilityService.activePackage.value

    fun inspectScreen(): ScreenSnapshot? {
        val service = JarvisAccessibilityService.instance ?: return JarvisAccessibilityService.latestSnapshot.value
        val root = service.currentRoot()
        return parser.parse(root) ?: JarvisAccessibilityService.latestSnapshot.value
    }

    fun findMatchingLabels(query: String): List<String> {
        val service = JarvisAccessibilityService.instance ?: return emptyList()
        val root = service.currentRoot() ?: return emptyList()
        return finder.findByTextOrDescription(root, query)
            .mapNotNull { it.text?.toString() ?: it.contentDescription?.toString() }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun clickByText(query: String): Boolean {
        val service = JarvisAccessibilityService.instance ?: return false
        val snapshot = inspectScreen()
        if (snapshot?.hasProtectedContent == true) return false
        return executor.clickByText(service, service.currentRoot(), query)
    }

    suspend fun virtualTapByText(query: String): Result<String> {
        val service = JarvisAccessibilityService.instance
            ?: return Result.failure(IllegalStateException("Accessibility Service is disabled."))
        val snapshot = inspectScreen()
        if (snapshot?.hasProtectedContent == true) {
            return Result.failure(IllegalStateException("Blocked safely on protected screen (${snapshot.protectionReason})."))
        }
        val root = service.currentRoot()
            ?: return Result.failure(IllegalStateException("No active screen window available."))
        val match = finder.findByTextOrDescription(root, query, clickableOnly = true).firstOrNull()
            ?: finder.findByTextOrDescription(root, query, clickableOnly = false).firstOrNull()
            ?: return Result.failure(IllegalStateException("Could not find '$query' on current screen."))

        if (executor.clickNode(service, match)) {
            return Result.success("Tapped '$query'")
        }
        val rect = Rect()
        match.getBoundsInScreen(rect)
        if (!rect.isEmpty && executor.dispatchVirtualTap(service, rect.exactCenterX(), rect.exactCenterY())) {
            return Result.success("Virtual tapped '$query' at (${rect.centerX()}, ${rect.centerY()})")
        }
        return Result.failure(IllegalStateException("Unable to tap '$query'."))
    }

    suspend fun virtualTapCoordinates(x: Float, y: Float): Boolean {
        val service = JarvisAccessibilityService.instance ?: return false
        val snapshot = inspectScreen()
        if (snapshot?.hasProtectedContent == true) return false
        return executor.dispatchVirtualTap(service, x, y)
    }

    suspend fun performInAppSearch(query: String): Result<String> {
        val service = JarvisAccessibilityService.instance
            ?: return Result.failure(IllegalStateException("Accessibility Service is disabled."))
        val snapshot = inspectScreen()
        if (snapshot?.hasProtectedContent == true) {
            return Result.failure(IllegalStateException("Protected screen detected (${snapshot.protectionReason})."))
        }
        val root = service.currentRoot()
            ?: return Result.failure(IllegalStateException("No active app window."))

        // 1. Try existing search EditText first; otherwise virtual-tap search trigger icon/bar
        var entered = executor.enterText(root, query, listOf("search", "find", "explore"), submitIme = true)
        if (!entered) {
            val trigger = finder.findSearchTrigger(root)
            if (trigger != null) {
                executor.clickNode(service, trigger)
                delay(650)
                val updatedRoot = service.currentRoot()
                entered = executor.enterText(updatedRoot, query, listOf("search", "find", "explore"), submitIme = true)
            }
        }
        return if (entered) {
            Result.success("Searched for '$query' in ${currentPackage().ifBlank { "active app" }}")
        } else {
            Result.failure(IllegalStateException("No search bar or search icon found on current screen."))
        }
    }

    fun enterText(text: String, hintKeywords: List<String> = emptyList(), submitIme: Boolean = false): Boolean {
        val service = JarvisAccessibilityService.instance ?: return false
        val snapshot = inspectScreen()
        if (snapshot?.hasProtectedContent == true) return false
        return executor.enterText(service.currentRoot(), text, hintKeywords, submitIme)
    }

    fun scrollForward(): Boolean {
        val service = JarvisAccessibilityService.instance ?: return false
        val snapshot = inspectScreen()
        if (snapshot?.hasProtectedContent == true) return false
        return executor.scrollForward(service, service.currentRoot())
    }

    fun scrollBackward(): Boolean {
        val service = JarvisAccessibilityService.instance ?: return false
        val snapshot = inspectScreen()
        if (snapshot?.hasProtectedContent == true) return false
        return executor.scrollBackward(service, service.currentRoot())
    }

    fun performBack(): Boolean = executor.performBack(JarvisAccessibilityService.instance)

    fun performHome(): Boolean = executor.performHome(JarvisAccessibilityService.instance)
}

class AppNavigator(
    private val context: Context,
    private val appsProvider: InstalledAppsProvider,
    private val accessibilityController: AccessibilityController
) {
    suspend fun openApp(appQueryOrPackage: String, waitMs: Long = 1800L): Result<String> {
        val app = appsProvider.findAppByQuery(appQueryOrPackage)
            ?: if (appsProvider.isPackageInstalled(appQueryOrPackage)) {
                com.example.core.LaunchableApp(appQueryOrPackage, appQueryOrPackage)
            } else null

        if (app == null) {
            return Result.failure(IllegalStateException("Application '$appQueryOrPackage' is not installed on this device."))
        }
        val launched = appsProvider.launchApp(app.packageName)
        if (!launched) {
            return Result.failure(IllegalStateException("Android could not launch '${app.appName}'."))
        }
        delay(waitMs)
        return Result.success(app.packageName)
    }

    fun openUrlInBrowser(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openYouTubeSearch(query: String): Boolean {
        val encoded = Uri.encode(query)
        val uri = Uri.parse("https://www.youtube.com/results?search_query=$encoded")
        val ytIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.youtube")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(ytIntent)
            true
        }.getOrElse {
            openUrlInBrowser(uri.toString())
        }
    }

    fun isInForeground(expectedPackage: String): Boolean {
        return accessibilityController.currentPackage().equals(expectedPackage, ignoreCase = true)
    }
}
