package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.CompletableDeferred

class ActionExecutor(private val finder: ElementFinder) {

    fun clickNode(service: AccessibilityService?, node: AccessibilityNodeInfo?): Boolean {
        if (node == null || node.isPassword) return false
        val target = finder.findClickableNode(node) ?: node
        if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        // Fallback: genuine virtual gesture tap at the element's screen bounds center
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (!rect.isEmpty && service != null) {
            return dispatchVirtualTapSync(service, rect.exactCenterX(), rect.exactCenterY())
        }
        return false
    }

    fun clickByText(service: AccessibilityService?, root: AccessibilityNodeInfo?, query: String): Boolean {
        val matches = finder.findByTextOrDescription(root, query, clickableOnly = true)
            .ifEmpty { finder.findByTextOrDescription(root, query, clickableOnly = false) }
        val target = matches.firstOrNull() ?: return false
        return clickNode(service, target)
    }

    fun dispatchVirtualTapSync(service: AccessibilityService?, x: Float, y: Float): Boolean {
        if (service == null || x < 0f || y < 0f) return false
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return service.dispatchGesture(gesture, null, null)
    }

    suspend fun dispatchVirtualTap(service: AccessibilityService?, x: Float, y: Float): Boolean {
        if (service == null || x < 0f || y < 0f) return false
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val result = CompletableDeferred<Boolean>()
        val dispatched = service.dispatchGesture(
            gesture,
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    result.complete(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    result.complete(false)
                }
            },
            null
        )
        return if (dispatched) result.await() else false
    }

    fun dispatchVirtualSwipe(
        service: AccessibilityService?,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 320L
    ): Boolean {
        if (service == null) return false
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return service.dispatchGesture(gesture, null, null)
    }

    fun enterText(
        root: AccessibilityNodeInfo?,
        text: String,
        hintKeywords: List<String> = emptyList(),
        submitIme: Boolean = false
    ): Boolean {
        val editable = finder.findFirstEditable(root, hintKeywords) ?: return false
        if (editable.isPassword) return false
        editable.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        editable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val setOk = editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (setOk && submitIme && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            editable.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return setOk
    }

    fun scrollForward(service: AccessibilityService?, root: AccessibilityNodeInfo?): Boolean {
        val scrollable = finder.findFirstScrollable(root)
        if (scrollable != null && scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
            return true
        }
        if (service != null) {
            val dm = service.resources.displayMetrics
            val cx = dm.widthPixels * 0.5f
            return dispatchVirtualSwipe(service, cx, dm.heightPixels * 0.72f, cx, dm.heightPixels * 0.28f)
        }
        return false
    }

    fun scrollBackward(service: AccessibilityService?, root: AccessibilityNodeInfo?): Boolean {
        val scrollable = finder.findFirstScrollable(root)
        if (scrollable != null && scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
            return true
        }
        if (service != null) {
            val dm = service.resources.displayMetrics
            val cx = dm.widthPixels * 0.5f
            return dispatchVirtualSwipe(service, cx, dm.heightPixels * 0.30f, cx, dm.heightPixels * 0.74f)
        }
        return false
    }

    fun performBack(service: AccessibilityService?): Boolean {
        return service?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) ?: false
    }

    fun performHome(service: AccessibilityService?): Boolean {
        return service?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) ?: false
    }
}
