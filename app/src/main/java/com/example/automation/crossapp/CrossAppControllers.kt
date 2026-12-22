package com.example.automation.crossapp

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.example.accessibility.AccessibilityController
import com.example.accessibility.ActionExecutor
import com.example.accessibility.ElementFinder
import com.example.accessibility.JarvisAccessibilityService
import com.example.accessibility.ScreenSnapshot
import com.example.accessibility.UiNodeSnapshot
import kotlinx.coroutines.delay

class JarvisScreenAnalyzer(private val accessibilityController: AccessibilityController) {
    fun analyze(): ScreenSnapshot? = accessibilityController.inspectScreen()
    fun isServiceReady(): Boolean = accessibilityController.isServiceActive()
    fun currentPackage(): String = accessibilityController.currentPackage()
}

class UIElementDetector(private val finder: ElementFinder = ElementFinder()) {
    fun findMatchingNodes(root: AccessibilityNodeInfo?, keywords: List<String>): List<AccessibilityNodeInfo> {
        if (root == null || keywords.isEmpty()) return emptyList()
        return keywords.flatMap { kw ->
            finder.findByTextOrDescription(root, kw, clickableOnly = true)
                .ifEmpty { finder.findByTextOrDescription(root, kw, clickableOnly = false) }
        }.distinct()
    }

    fun findEditableForKeywords(root: AccessibilityNodeInfo?, keywords: List<String>): AccessibilityNodeInfo? {
        return finder.findFirstEditable(root, keywords)
    }

    fun detectImageCandidates(snapshot: ScreenSnapshot?): List<UiNodeSnapshot> {
        if (snapshot == null || snapshot.hasProtectedContent) return emptyList()
        return snapshot.nodes.filter { node ->
            val cls = node.className.lowercase()
            val desc = node.displayLabel.lowercase()
            (cls.contains("image") || desc.contains("generated") || desc.contains("image")) &&
                node.bounds.width() >= 180 && node.bounds.height() >= 180
        }
    }

    fun verifyRecipientCandidates(
        snapshot: ScreenSnapshot?,
        recipientQuery: String
    ): RecipientVerificationResult {
        val normalizedQuery = recipientQuery.trim().lowercase()
        if (normalizedQuery.isEmpty() || snapshot == null || snapshot.hasProtectedContent) {
            return RecipientVerificationResult.NotFound
        }
        val labels = snapshot.nodes
            .mapNotNull { it.displayLabel.trim().takeIf { lbl -> lbl.isNotEmpty() } }
            .distinct()
        val exact = labels.filter { it.equals(normalizedQuery, ignoreCase = true) }
        if (exact.size == 1) return RecipientVerificationResult.ExactMatch(exact.first())
        val partial = labels.filter { it.lowercase().contains(normalizedQuery) }
        return when {
            partial.isEmpty() -> RecipientVerificationResult.NotFound
            partial.size == 1 -> RecipientVerificationResult.ExactMatch(partial.first())
            else -> RecipientVerificationResult.Ambiguous(partial.take(5))
        }
    }
}

class VirtualTouchController(
    private val accessibilityController: AccessibilityController,
    private val finder: ElementFinder = ElementFinder(),
    private val executor: ActionExecutor = ActionExecutor(finder)
) {
    suspend fun tapByKeywords(keywords: List<String>): Result<String> {
        val service = JarvisAccessibilityService.instance
            ?: return Result.failure(IllegalStateException("Accessibility Service is disabled. Enable JARVIS in Android Settings."))
        val snapshot = accessibilityController.inspectScreen()
        if (snapshot?.hasProtectedContent == true) {
            return Result.failure(IllegalStateException("Paused on protected screen (${snapshot.protectionReason})."))
        }
        val root = service.currentRoot()
            ?: return Result.failure(IllegalStateException("No active screen window found."))
        val detector = UIElementDetector(finder)
        val target = detector.findMatchingNodes(root, keywords).firstOrNull()
            ?: return Result.failure(IllegalStateException("Element matching ${keywords.joinToString("/")} not visible."))
        if (executor.clickNode(service, target)) {
            val label = target.text?.toString() ?: target.contentDescription?.toString() ?: keywords.first()
            return Result.success("Tapped '$label'")
        }
        val rect = Rect()
        target.getBoundsInScreen(rect)
        if (!rect.isEmpty && executor.dispatchVirtualTap(service, rect.exactCenterX(), rect.exactCenterY())) {
            return Result.success("Dispatched virtual tap at (${rect.centerX()}, ${rect.centerY()})")
        }
        return Result.failure(IllegalStateException("Found control but tap action was rejected by Android."))
    }
}

class SmartTextInput(
    private val accessibilityController: AccessibilityController,
    private val finder: ElementFinder = ElementFinder()
) {
    suspend fun enterText(
        text: String,
        hintKeywords: List<String>,
        submitIme: Boolean = false
    ): Result<String> {
        val service = JarvisAccessibilityService.instance
            ?: return Result.failure(IllegalStateException("Accessibility Service is disabled."))
        val snapshot = accessibilityController.inspectScreen()
        if (snapshot?.hasProtectedContent == true) {
            return Result.failure(IllegalStateException("Blocked safely on protected screen (${snapshot.protectionReason})."))
        }
        val root = service.currentRoot()
            ?: return Result.failure(IllegalStateException("No active screen window."))
        val field = finder.findFirstEditable(root, hintKeywords)
            ?: return Result.failure(IllegalStateException("No editable input field matched ${hintKeywords.joinToString("/")}."))
        if (field.isPassword) {
            return Result.failure(IllegalStateException("Refusing to type into a password field."))
        }
        field.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        field.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        delay(220)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!ok) {
            return Result.failure(IllegalStateException("Target app rejected ACTION_SET_TEXT input."))
        }
        if (submitIme && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return Result.success("Entered ${text.length} chars")
    }
}

class GestureController(private val accessibilityController: AccessibilityController) {
    fun scrollVertical(forward: Boolean): Boolean =
        if (forward) accessibilityController.scrollForward() else accessibilityController.scrollBackward()

    fun scrollHorizontal(toRight: Boolean): Boolean {
        val service = JarvisAccessibilityService.instance ?: return false
        val dm = service.resources.displayMetrics
        val cy = dm.heightPixels * 0.5f
        val startX = if (toRight) dm.widthPixels * 0.8f else dm.widthPixels * 0.2f
        val endX = if (toRight) dm.widthPixels * 0.2f else dm.widthPixels * 0.8f
        val path = Path().apply {
            moveTo(startX, cy)
            lineTo(endX, cy)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 280L)
        return service.dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun longPressCenter(x: Float, y: Float, durationMs: Long = 650L): Boolean {
        val service = JarvisAccessibilityService.instance ?: return false
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        return service.dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun pressBack(): Boolean = accessibilityController.performBack()
    fun pressHome(): Boolean = accessibilityController.performHome()
    fun openRecents(): Boolean =
        JarvisAccessibilityService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS) ?: false
}

class AppLauncher(private val context: Context) {
    fun launchByPackage(packageName: String): Result<String> {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return Result.failure(IllegalStateException("App '$packageName' is not installed on this device."))
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching {
            context.startActivity(launchIntent)
            packageName
        }
    }

    fun isInstalled(packageName: String): Boolean =
        context.packageManager.getLaunchIntentForPackage(packageName) != null

    fun resolveWhatsAppPackage(): String? = when {
        isInstalled("com.whatsapp") -> "com.whatsapp"
        isInstalled("com.whatsapp.w4b") -> "com.whatsapp.w4b"
        else -> null
    }

    fun resolveGeminiPackage(): String? = when {
        isInstalled("com.google.android.apps.bard") -> "com.google.android.apps.bard"
        else -> null
    }
}

class AppSwitcher(
    private val appLauncher: AppLauncher,
    private val screenAnalyzer: JarvisScreenAnalyzer
) {
    suspend fun switchAndVerify(targetPackage: String, timeoutMs: Long = 5000L): Result<String> {
        val launch = appLauncher.launchByPackage(targetPackage)
        if (launch.isFailure) return launch
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            delay(350)
            if (!screenAnalyzer.isServiceReady()) {
                return Result.success("Launched $targetPackage (Accessibility Service inactive — cannot verify foreground)")
            }
            if (screenAnalyzer.currentPackage().equals(targetPackage, ignoreCase = true)) {
                return Result.success("Foreground verified: $targetPackage")
            }
        }
        return Result.failure(IllegalStateException("Timed out waiting for $targetPackage to enter foreground."))
    }
}

class CrossAppTaskVerifier(
    private val screenAnalyzer: JarvisScreenAnalyzer,
    private val elementDetector: UIElementDetector = UIElementDetector()
) {
    fun verifyForegroundApp(expectedPackage: String): Boolean =
        screenAnalyzer.currentPackage().equals(expectedPackage, ignoreCase = true)

    fun verifyImagePresent(): Boolean =
        elementDetector.detectImageCandidates(screenAnalyzer.analyze()).isNotEmpty()

    fun verifyMessageTextVisible(snippet: String): Boolean {
        if (snippet.isBlank()) return false
        val summary = screenAnalyzer.analyze()?.summarizeVisibleText(2500).orEmpty()
        return summary.contains(snippet.take(24), ignoreCase = true)
    }

    fun verifyRecipientOnScreen(recipientQuery: String): RecipientVerificationResult =
        elementDetector.verifyRecipientCandidates(screenAnalyzer.analyze(), recipientQuery)
}

class ErrorRecoveryManager(private val maxRetries: Int = 2) {
    private val executedKeys = linkedSetOf<String>()

    fun canExecuteOnce(idempotencyKey: String): Boolean {
        if (executedKeys.contains(idempotencyKey)) return false
        return true
    }

    fun markExecuted(idempotencyKey: String) {
        executedKeys.add(idempotencyKey)
    }

    fun shouldRetry(attemptCount: Int, errorMessage: String): Boolean {
        if (attemptCount >= maxRetries) return false
        val lower = errorMessage.lowercase()
        // Never blindly retry protected screens, missing installs, ambiguous contacts, or user cancellations
        if (lower.contains("protected") ||
            lower.contains("not installed") ||
            lower.contains("ambiguous") ||
            lower.contains("cancelled") ||
            lower.contains("disabled")
        ) return false
        return true
    }

    fun reset() {
        executedKeys.clear()
    }
}
