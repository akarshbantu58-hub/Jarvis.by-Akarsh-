package com.example.accessibility

import android.content.Context
import android.content.Intent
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
        return executor.clickByText(service.currentRoot(), query)
    }

    fun enterText(text: String, hintKeywords: List<String> = emptyList()): Boolean {
        val service = JarvisAccessibilityService.instance ?: return false
        val snapshot = inspectScreen()
        if (snapshot?.hasProtectedContent == true) return false
        return executor.enterText(service.currentRoot(), text, hintKeywords)
    }

    fun scrollForward(): Boolean {
        val service = JarvisAccessibilityService.instance ?: return false
        val snapshot = inspectScreen()
        if (snapshot?.hasProtectedContent == true) return false
        return executor.scrollForward(service.currentRoot())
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
