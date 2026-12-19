package com.example.agent

import android.content.Context
import android.content.Intent
import com.example.accessibility.AccessibilityController
import com.example.accessibility.AppNavigator
import kotlinx.coroutines.delay

data class ActionOutcome(
    val success: Boolean,
    val detail: String,
    val screenChanged: Boolean = false
)

/**
 * Semantic Android computer-use controller prioritizing Accessibility actions
 * and official Android intents over fragile raw screen coordinates.
 * Never bypasses security screens, passwords, biometrics, CAPTCHAs, or payments.
 */
class ActionController(
    private val context: Context,
    private val accessibilityController: AccessibilityController,
    private val appNavigator: AppNavigator,
    private val screenReader: ScreenReader
) {
    suspend fun launchApp(packageName: String, appName: String): ActionOutcome {
        val before = screenReader.readCurrentScreen()
        val launched = runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)

        if (!launched) {
            return ActionOutcome(false, "$appName ($packageName) is not installed or has no launch activity.")
        }
        delay(850L)
        val after = screenReader.readCurrentScreen()
        return ActionOutcome(
            success = true,
            detail = "Opened $appName.",
            screenChanged = after.hasChangedFrom(before)
        )
    }

    suspend fun tapElement(labelOrQuery: String): ActionOutcome {
        val before = screenReader.readCurrentScreen()
        if (!before.isServiceActive) {
            return ActionOutcome(false, "Accessibility Service is disabled. Enable it to tap UI elements.")
        }
        if (before.isProtected) {
            return ActionOutcome(false, "Blocked on protected screen (${before.protectionReason}).")
        }
        val clicked = accessibilityController.clickByText(labelOrQuery)
            .let { ok -> if (ok) true else accessibilityController.virtualTapByText(labelOrQuery).isSuccess }
        delay(550L)
        val after = screenReader.readCurrentScreen()
        return if (clicked) {
            ActionOutcome(true, "Tapped \"$labelOrQuery\".", after.hasChangedFrom(before))
        } else {
            ActionOutcome(false, "Element \"$labelOrQuery\" not found on ${after.appTitleHint}.")
        }
    }

    suspend fun enterText(text: String): ActionOutcome {
        val before = screenReader.readCurrentScreen()
        if (!before.isServiceActive) {
            return ActionOutcome(false, "Accessibility Service is disabled.")
        }
        if (before.isProtected) {
            return ActionOutcome(false, "Blocked from entering text on protected screen.")
        }
        val ok = accessibilityController.enterText(text)
        delay(400L)
        return if (ok) {
            ActionOutcome(true, "Entered draft text into active field (not sent).", true)
        } else {
            ActionOutcome(false, "No editable text field found on ${before.appTitleHint}.")
        }
    }

    suspend fun performInAppSearch(query: String): ActionOutcome {
        val before = screenReader.readCurrentScreen()
        if (!before.isServiceActive) {
            return ActionOutcome(false, "Accessibility Service is disabled.")
        }
        if (before.isProtected) {
            return ActionOutcome(false, "Search blocked on protected screen.")
        }
        val result = accessibilityController.performInAppSearch(query)
        delay(700L)
        val after = screenReader.readCurrentScreen()
        return if (result.isSuccess) {
            ActionOutcome(true, result.getOrNull() ?: "Searched \"$query\" inside ${after.appTitleHint}.", after.hasChangedFrom(before))
        } else {
            ActionOutcome(false, result.exceptionOrNull()?.message ?: "Could not locate search bar in ${before.appTitleHint}.")
        }
    }

    suspend fun scrollDown(): ActionOutcome {
        val before = screenReader.readCurrentScreen()
        if (!before.isServiceActive) return ActionOutcome(false, "Accessibility Service is disabled.")
        val ok = accessibilityController.scrollForward()
        delay(450L)
        val after = screenReader.readCurrentScreen()
        return ActionOutcome(ok, if (ok) "Scrolled down." else "Scroll action unavailable on this view.", after.hasChangedFrom(before))
    }

    suspend fun scrollUp(): ActionOutcome {
        val before = screenReader.readCurrentScreen()
        if (!before.isServiceActive) return ActionOutcome(false, "Accessibility Service is disabled.")
        val ok = accessibilityController.scrollBackward()
        delay(450L)
        val after = screenReader.readCurrentScreen()
        return ActionOutcome(ok, if (ok) "Scrolled up." else "Scroll up unavailable on this view.", after.hasChangedFrom(before))
    }

    suspend fun navigateBack(): ActionOutcome {
        if (!accessibilityController.isServiceActive()) return ActionOutcome(false, "Accessibility Service is disabled.")
        val ok = accessibilityController.performBack()
        delay(400L)
        return ActionOutcome(ok, if (ok) "Navigated back." else "Back action failed.")
    }

    suspend fun waitForLoad(maxWaitMs: Long = 3000L): ActionOutcome {
        var elapsed = 0L
        while (elapsed < maxWaitMs) {
            val state = screenReader.readCurrentScreen()
            if (!state.isLoading) {
                return ActionOutcome(true, "Screen settled on ${state.appTitleHint}.")
            }
            delay(500L)
            elapsed += 500L
        }
        return ActionOutcome(true, "Continued after waiting ${maxWaitMs}ms for loading state.")
    }

    fun openSafeIntent(intent: Intent, description: String): ActionOutcome {
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ActionOutcome(true, description, true)
        }.getOrElse { err ->
            ActionOutcome(false, "Could not execute intent: ${err.localizedMessage}")
        }
    }

    fun getNavigator(): AppNavigator = appNavigator
}
