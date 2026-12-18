package com.example.accessibility

import android.view.accessibility.AccessibilityNodeInfo

class ElementFinder {

    fun findByTextOrDescription(
        root: AccessibilityNodeInfo?,
        query: String,
        clickableOnly: Boolean = false
    ): List<AccessibilityNodeInfo> {
        if (root == null || query.isBlank()) return emptyList()
        val q = query.trim().lowercase()
        val results = mutableListOf<AccessibilityNodeInfo>()

        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 16 || node.isPassword) return
            val text = node.text?.toString()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
            val hint = node.hintText?.toString()?.lowercase().orEmpty()
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val matches = text.contains(q) || desc.contains(q) || hint.contains(q) ||
                (q.length >= 3 && viewId.substringAfterLast('/').contains(q))
            if (matches && (!clickableOnly || hasClickableAncestor(node))) {
                results.add(node)
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { visit(it, depth + 1) }
            }
        }

        visit(root, 0)
        return results
    }

    fun findSearchTrigger(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        val keywords = listOf("search", "explore", "find", "look up")
        for (kw in keywords) {
            val clickable = findByTextOrDescription(root, kw, clickableOnly = true).firstOrNull()
            if (clickable != null) return clickable
        }
        for (kw in keywords) {
            val anyNode = findByTextOrDescription(root, kw, clickableOnly = false).firstOrNull()
            if (anyNode != null) return anyNode
        }
        return null
    }

    fun findFirstEditable(root: AccessibilityNodeInfo?, hintKeywords: List<String> = emptyList()): AccessibilityNodeInfo? {
        if (root == null) return null
        val editables = mutableListOf<AccessibilityNodeInfo>()

        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 16 || node.isPassword) return
            if (node.isEditable || node.className?.toString()?.contains("EditText") == true) {
                editables.add(node)
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { visit(it, depth + 1) }
            }
        }

        visit(root, 0)
        if (editables.isEmpty()) return null
        if (hintKeywords.isNotEmpty()) {
            editables.firstOrNull { node ->
                val text = "${node.text ?: ""} ${node.contentDescription ?: ""} ${node.hintText ?: ""} ${node.viewIdResourceName ?: ""}".lowercase()
                hintKeywords.any { text.contains(it.lowercase()) }
            }?.let { return it }
        }
        return editables.firstOrNull()
    }

    fun findFirstScrollable(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        fun visit(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
            if (depth > 16) return null
            if (node.isScrollable) return node
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { child ->
                    visit(child, depth + 1)?.let { return it }
                }
            }
            return null
        }
        return visit(root, 0)
    }

    fun findClickableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var current = node
        var hops = 0
        while (current != null && hops < 6) {
            if (current.isClickable && !current.isPassword) return current
            current = current.parent
            hops++
        }
        return null
    }

    private fun hasClickableAncestor(node: AccessibilityNodeInfo): Boolean = findClickableNode(node) != null
}
