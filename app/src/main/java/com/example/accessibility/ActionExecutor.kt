package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

class ActionExecutor(private val finder: ElementFinder) {

    fun clickNode(node: AccessibilityNodeInfo?): Boolean {
        if (node == null || node.isPassword) return false
        val target = finder.findClickableNode(node) ?: node
        return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun clickByText(root: AccessibilityNodeInfo?, query: String): Boolean {
        val matches = finder.findByTextOrDescription(root, query, clickableOnly = true)
            .ifEmpty { finder.findByTextOrDescription(root, query, clickableOnly = false) }
        val target = matches.firstOrNull() ?: return false
        return clickNode(target)
    }

    fun enterText(root: AccessibilityNodeInfo?, text: String, hintKeywords: List<String> = emptyList()): Boolean {
        val editable = finder.findFirstEditable(root, hintKeywords) ?: return false
        if (editable.isPassword) return false
        editable.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun scrollForward(root: AccessibilityNodeInfo?): Boolean {
        val scrollable = finder.findFirstScrollable(root) ?: return false
        return scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
    }

    fun scrollBackward(root: AccessibilityNodeInfo?): Boolean {
        val scrollable = finder.findFirstScrollable(root) ?: return false
        return scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
    }

    fun performBack(service: AccessibilityService?): Boolean {
        return service?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) ?: false
    }

    fun performHome(service: AccessibilityService?): Boolean {
        return service?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) ?: false
    }
}
