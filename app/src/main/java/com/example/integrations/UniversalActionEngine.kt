package com.example.integrations

import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import java.net.URLEncoder

data class PlannedIntentAction(
    val intent: Intent,
    val description: String,
    val fallbackAppPackage: String? = null
)

/**
 * Translates natural-language commands into the best real Android intent
 * (navigation, web search, YouTube search, share draft, Settings deep links).
 */
class UniversalActionEngine {
    fun buildIntentForCommand(rawCommand: String, matchedProfile: AppCapabilityProfile?): PlannedIntentAction? {
        val lower = rawCommand.lowercase()

        // Navigation / Google Maps
        if (lower.startsWith("navigate to ") || lower.contains("directions to ")) {
            val dest = rawCommand.replace(Regex("(?i).*?(navigate to|directions to)\\s+"), "").trim()
            if (dest.isNotEmpty()) {
                val uri = Uri.parse("google.navigation:q=${URLEncoder.encode(dest, "UTF-8")}")
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage("com.google.android.apps.maps")
                }
                return PlannedIntentAction(intent, "Launch navigation to \"$dest\" in Google Maps.", "com.google.android.apps.maps")
            }
        }

        // YouTube video search
        if (lower.contains("youtube") && lower.contains("search")) {
            val query = rawCommand.replace(Regex("(?i).*?search(\\s+for)?\\s+"), "")
                .replace(Regex("(?i)\\s+on\\s+youtube.*"), "").trim()
            if (query.isNotEmpty()) {
                val uri = Uri.parse("https://www.youtube.com/results?search_query=${URLEncoder.encode(query, "UTF-8")}")
                val intent = Intent(Intent.ACTION_VIEW, uri)
                return PlannedIntentAction(intent, "Open YouTube search for \"$query\".", "com.google.android.youtube")
            }
        }

        // Product comparison / web search
        if (lower.contains("compare ") || (lower.contains("search") && matchedProfile?.category == AppCategory.BROWSERS_SEARCH)) {
            val query = rawCommand.replace(Regex("(?i)^(hey\\s+)?jarvis[,\\s]*"), "")
                .replace(Regex("(?i)(open\\s+(my\\s+)?browser\\s+and\\s+search(\\s+for)?|search(\\s+for)?)"), "")
                .trim()
            if (query.isNotEmpty()) {
                val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                    putExtra(SearchManager.QUERY, query)
                }
                return PlannedIntentAction(intent, "Run web search for \"$query\".")
            }
        }

        // Email / Gmail draft
        if (matchedProfile?.id == "gmail" || lower.contains("compose email") || lower.contains("send email")) {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:")
                putExtra(Intent.EXTRA_SUBJECT, "Draft from JARVIS AI")
            }
            return PlannedIntentAction(intent, "Open email composer draft for user review.")
        }

        // Share text to Notion / Keep / Todoist / Slack / Telegram
        if (matchedProfile != null && matchedProfile.id in setOf("notion", "gkeep", "todoist", "trello") &&
            (lower.contains("create a task") || lower.contains("add task") || lower.contains("note"))
        ) {
            val text = rawCommand.replace(Regex("(?i).*?(create a task|add task|note)( in ${Regex.escape(matchedProfile.appName)})?"), "").trim()
                .ifBlank { rawCommand }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                setPackage(matchedProfile.packageName)
            }
            return PlannedIntentAction(intent, "Share task draft to ${matchedProfile.appName} for confirmation.", matchedProfile.packageName)
        }

        // Android Settings shortcut
        if (matchedProfile?.id == "settings") {
            val action = when {
                lower.contains("wifi") || lower.contains("wi-fi") -> Settings.ACTION_WIFI_SETTINGS
                lower.contains("bluetooth") -> Settings.ACTION_BLUETOOTH_SETTINGS
                lower.contains("battery") -> Settings.ACTION_BATTERY_SAVER_SETTINGS
                lower.contains("display") -> Settings.ACTION_DISPLAY_SETTINGS
                lower.contains("accessibility") -> Settings.ACTION_ACCESSIBILITY_SETTINGS
                else -> Settings.ACTION_SETTINGS
            }
            return PlannedIntentAction(Intent(action), "Open Android Settings.")
        }

        return null
    }
}
