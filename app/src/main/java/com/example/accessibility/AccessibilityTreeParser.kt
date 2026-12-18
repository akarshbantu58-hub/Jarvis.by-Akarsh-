package com.example.accessibility

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

class AccessibilityTreeParser {
    companion object {
        private const val MAX_NODES = 220
        private const val MAX_DEPTH = 14

        private val BLOCKED_PACKAGES = setOf(
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.systemui",
            "com.samsung.android.biometrics.app.setting"
        )

        private val PROTECTED_KEYWORDS = listOf(
            "enter password", "enter pin", "biometric", "fingerprint",
            "verify your identity", "captcha", "i'm not a robot",
            "confirm payment", "pay now", "card number", "cvv",
            "security warning", "two-factor", "2fa", "verification code"
        )
    }

    fun parse(root: AccessibilityNodeInfo?): ScreenSnapshot? {
        if (root == null) return null
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg in BLOCKED_PACKAGES) {
            return ScreenSnapshot(
                packageName = pkg,
                nodes = emptyList(),
                hasProtectedContent = true,
                protectionReason = "Android system permission/security UI"
            )
        }

        val collected = ArrayList<UiNodeSnapshot>(64)
        var protectionReason: String? = null
        var nextId = 1

        fun traverse(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > MAX_DEPTH || collected.size >= MAX_NODES) return
            val text = node.text?.toString()
            val desc = node.contentDescription?.toString()
            val isPassword = node.isPassword

            if (isPassword) {
                protectionReason = "Password field present"
                return
            }
            val combined = "${text.orEmpty()} ${desc.orEmpty()}".lowercase()
            PROTECTED_KEYWORDS.firstOrNull { combined.contains(it) }?.let { match ->
                protectionReason = "Protected screen ($match)"
            }

            val rect = Rect()
            node.getBoundsInScreen(rect)
            collected.add(
                UiNodeSnapshot(
                    id = nextId++,
                    packageName = node.packageName?.toString() ?: pkg,
                    className = node.className?.toString().orEmpty(),
                    viewId = node.viewIdResourceName,
                    text = text,
                    contentDescription = desc,
                    isClickable = node.isClickable,
                    isEditable = node.isEditable,
                    isScrollable = node.isScrollable,
                    isPassword = false,
                    bounds = rect
                )
            )

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                traverse(child, depth + 1)
            }
        }

        traverse(root, 0)
        return ScreenSnapshot(
            packageName = pkg,
            nodes = collected,
            hasProtectedContent = protectionReason != null,
            protectionReason = protectionReason
        )
    }
}
