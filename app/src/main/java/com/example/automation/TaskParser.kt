package com.example.automation

import com.example.core.InstalledAppsProvider

sealed interface ParsedCommandIntent {
    data class MultiTask(val tasks: List<AutonomousTask>) : ParsedCommandIntent
    data class ScreenQuery(val question: String) : ParsedCommandIntent
    data class Conversation(val prompt: String) : ParsedCommandIntent
}

class TaskParser(
    private val registry: ActionRegistry,
    private val appsProvider: InstalledAppsProvider
) {
    private val wakePrefixRegex = Regex("^\\s*(hey\\s+jarvis|ok\\s+jarvis|jarvis)[,:\\s]*", RegexOption.IGNORE_CASE)
    private val compoundSplitter = Regex("\\s*(?:,\\s*then|\\band\\s+then\\b|\\bthen\\b)\\s*", RegexOption.IGNORE_CASE)

    fun parse(rawInput: String): ParsedCommandIntent {
        val cleaned = rawInput.replace(wakePrefixRegex, "").trim()
        if (cleaned.isEmpty()) return ParsedCommandIntent.Conversation("")

        val lower = cleaned.lowercase()
        if (lower.contains("read my screen") ||
            lower.contains("what is this page") ||
            lower.contains("explain this error") ||
            lower.contains("find the search button") ||
            lower.contains("what's on my screen")
        ) {
            return ParsedCommandIntent.ScreenQuery(cleaned)
        }

        val segments = cleaned.split(compoundSplitter).map { it.trim() }.filter { it.isNotEmpty() }
        val plannedTasks = segments.mapNotNull { segment -> parseSingleSegment(segment) }

        return if (plannedTasks.isNotEmpty()) {
            ParsedCommandIntent.MultiTask(plannedTasks)
        } else {
            ParsedCommandIntent.Conversation(cleaned)
        }
    }

    private fun parseSingleSegment(segment: String): AutonomousTask? {
        val lower = segment.lowercase().trim()
        return when {
            lower.startsWith("tap ") || lower.startsWith("click ") || lower.startsWith("press ") ->
                buildVirtualTapTask(segment)
            lower.contains("scroll down") || lower == "scroll" ->
                buildSimpleGestureTask(segment, "Scroll Down", ActionType.ACCESSIBILITY_SCROLL)
            lower.contains("scroll up") ->
                buildSimpleGestureTask(segment, "Scroll Up", ActionType.ACCESSIBILITY_SCROLL_UP)
            lower == "go back" || lower == "back" ->
                buildSimpleGestureTask(segment, "Navigate Back", ActionType.GLOBAL_BACK)
            lower == "go home" || lower == "home screen" ->
                buildSimpleGestureTask(segment, "Return Home", ActionType.GLOBAL_HOME)
            lower.contains("whatsapp") -> buildWhatsAppTask(segment)
            lower.contains("instagram") || lower.contains("insta") || lower.contains("reel") || lower.contains("@") -> buildInstagramTask(segment)
            lower.contains("youtube") -> buildYouTubeTask(segment)
            lower.contains("in this app") || lower.contains("on screen") || lower.startsWith("find ") ->
                buildInAppSearchTask(segment)
            lower.contains("browser") || lower.contains("chrome") || lower.startsWith("search for ") || lower.startsWith("search ") || lower.startsWith("google ") ->
                buildBrowserTask(segment)
            lower.startsWith("open ") && lower.contains(" and search ") ->
                buildOpenAndSearchAppTask(segment)
            lower.startsWith("open ") -> buildOpenAppTask(segment)
            else -> null
        }
    }

    private fun buildVirtualTapTask(segment: String): AutonomousTask {
        val target = segment
            .replace(Regex("^(tap|click|press)\\s+(on\\s+)?", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifEmpty { "Button" }
        return AutonomousTask(
            instruction = segment,
            targetApp = "Active Screen",
            targetPackage = null,
            steps = listOf(
                ExecutionStep(
                    title = "Virtual tap '$target'",
                    actionType = ActionType.VIRTUAL_TAP,
                    targetQuery = target
                )
            ),
            status = TaskState.PLANNING,
            requiredPermissions = listOf("Accessibility Service")
        )
    }

    private fun buildSimpleGestureTask(segment: String, title: String, actionType: ActionType): AutonomousTask {
        return AutonomousTask(
            instruction = segment,
            targetApp = "System Navigation",
            targetPackage = null,
            steps = listOf(
                ExecutionStep(
                    title = title,
                    actionType = actionType
                )
            ),
            status = TaskState.PLANNING,
            requiredPermissions = listOf("Accessibility Service")
        )
    }

    private fun buildInAppSearchTask(segment: String): AutonomousTask {
        val query = extractAfterKeywords(segment, listOf("search for ", "search ", "find "))
            .replace(Regex("\\s+(in this app|on screen)$", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifEmpty { segment }
        return AutonomousTask(
            instruction = segment,
            targetApp = "Active App Search",
            targetPackage = null,
            steps = listOf(
                ExecutionStep(
                    title = "Tap search & enter '$query'",
                    actionType = ActionType.IN_APP_SEARCH,
                    targetQuery = query
                )
            ),
            status = TaskState.PLANNING,
            requiredPermissions = listOf("Accessibility Service")
        )
    }

    private fun buildOpenAndSearchAppTask(segment: String): AutonomousTask? {
        val appPart = segment.substringAfter("open ", "").substringBefore(" and search").trim()
        val queryPart = segment.substringAfter(" and search ", "").removePrefix("for ").trim()
        if (appPart.isEmpty() || queryPart.isEmpty()) return buildOpenAppTask(segment)
        val spec = registry.findByKeyword(appPart)
        val installed = appsProvider.findAppByQuery(appPart)
        val targetPkg = spec?.packageName ?: installed?.packageName ?: appPart
        val display = spec?.displayName ?: installed?.appName ?: appPart
        return AutonomousTask(
            instruction = segment,
            targetApp = display,
            targetPackage = targetPkg,
            steps = listOf(
                ExecutionStep(
                    title = "Open $display",
                    actionType = ActionType.LAUNCH_APP,
                    targetQuery = targetPkg
                ),
                ExecutionStep(
                    title = "Virtual-tap Search & search '$queryPart'",
                    actionType = ActionType.IN_APP_SEARCH,
                    targetQuery = queryPart
                ),
                ExecutionStep(
                    title = "Verify $display active",
                    actionType = ActionType.VERIFY_UI_STATE,
                    targetQuery = targetPkg
                )
            ),
            status = TaskState.PLANNING,
            requiredPermissions = listOf("Accessibility Service")
        )
    }

    private fun buildWhatsAppTask(segment: String): AutonomousTask {
        val contact = extractAfterKeywords(segment, listOf("message to ", "message for ", "text ", "to ", "for "))
            .substringBefore(" that ")
            .substringBefore(" saying ")
            .trim()
            .ifEmpty { "Selected Contact" }

        val messageBody = extractAfterKeywords(segment, listOf(" saying ", " that ", " message "))
            .trim()
            .ifEmpty { "Hello" }

        val steps = mutableListOf(
            ExecutionStep(
                title = "Open WhatsApp",
                actionType = ActionType.LAUNCH_APP,
                targetQuery = "com.whatsapp"
            ),
            ExecutionStep(
                title = "Search contact '$contact'",
                actionType = ActionType.ACCESSIBILITY_SEARCH_CONTACT,
                targetQuery = contact
            ),
            ExecutionStep(
                title = "Prepare message preview: \"$messageBody\"",
                actionType = ActionType.ACCESSIBILITY_ENTER_TEXT,
                targetQuery = "Type a message",
                inputText = messageBody
            ),
            ExecutionStep(
                title = "Await explicit user approval before sending",
                actionType = ActionType.CONFIRM_EXTERNAL_ACTION,
                targetQuery = "Send",
                inputText = "Message prepared for $contact: \"$messageBody\". Shall I send it?"
            ),
            ExecutionStep(
                title = "Verify WhatsApp message state",
                actionType = ActionType.VERIFY_UI_STATE,
                targetQuery = "com.whatsapp"
            )
        )

        return AutonomousTask(
            instruction = segment,
            targetApp = "WhatsApp",
            targetPackage = "com.whatsapp",
            steps = steps,
            status = TaskState.PLANNING,
            requiredPermissions = listOf("Accessibility Service"),
            requiresConfirmation = true
        )
    }

    private fun buildInstagramTask(segment: String): AutonomousTask {
        val handleMatch = Regex("@[A-Za-z0-9._]+").find(segment)?.value
        val accountQuery = handleMatch
            ?: extractAfterKeywords(segment, listOf("search for ", "search ", "account ", "profile "))
                .substringBefore(" and ")
                .substringBefore(",")
                .trim()
                .ifEmpty { "@example" }

        val lower = segment.lowercase()
        val wantsReel = lower.contains("reel")
        val commentMatch = Regex("(?:comment|saying)\\s+[\"']?([^\"']+)[\"']?", RegexOption.IGNORE_CASE).find(segment)
        val commentText = commentMatch?.groupValues?.getOrNull(1)?.trim()
        val wantsLike = lower.contains("like")
        val wantsFollow = lower.contains("follow")

        val steps = mutableListOf(
            ExecutionStep(
                title = "Open Instagram",
                actionType = ActionType.LAUNCH_APP,
                targetQuery = "com.instagram.android"
            ),
            ExecutionStep(
                title = "Search Instagram for $accountQuery",
                actionType = ActionType.ACCESSIBILITY_SEARCH_ACCOUNT,
                targetQuery = accountQuery
            )
        )

        if (wantsReel) {
            steps.add(
                ExecutionStep(
                    title = "Locate and open first available reel",
                    actionType = ActionType.ACCESSIBILITY_OPEN_FIRST_REEL,
                    targetQuery = "Reels"
                )
            )
        }

        if (commentText != null) {
            steps.add(
                ExecutionStep(
                    title = "Prepare comment: \"$commentText\"",
                    actionType = ActionType.ACCESSIBILITY_PREPARE_SOCIAL_ACTION,
                    targetQuery = "Comment",
                    inputText = commentText
                )
            )
            steps.add(
                ExecutionStep(
                    title = "Confirm before posting Instagram comment",
                    actionType = ActionType.CONFIRM_EXTERNAL_ACTION,
                    targetQuery = "Post",
                    inputText = "Your comment is ready: \"$commentText\". Would you like me to post it?"
                )
            )
        } else if (wantsLike || wantsFollow) {
            val actionName = if (wantsLike) "Like" else "Follow"
            steps.add(
                ExecutionStep(
                    title = "Confirm before $actionName action",
                    actionType = ActionType.CONFIRM_EXTERNAL_ACTION,
                    targetQuery = actionName,
                    inputText = "Ready to $actionName on $accountQuery. Shall I proceed?"
                )
            )
        }

        steps.add(
            ExecutionStep(
                title = "Verify Instagram profile/screen state",
                actionType = ActionType.VERIFY_UI_STATE,
                targetQuery = "com.instagram.android"
            )
        )

        return AutonomousTask(
            instruction = segment,
            targetApp = "Instagram",
            targetPackage = "com.instagram.android",
            steps = steps,
            status = TaskState.PLANNING,
            requiredPermissions = listOf("Accessibility Service"),
            requiresConfirmation = commentText != null || wantsLike || wantsFollow
        )
    }

    private fun buildYouTubeTask(segment: String): AutonomousTask {
        val query = extractAfterKeywords(segment, listOf("search for ", "search ", "play ", "watch "))
            .trim()
            .ifEmpty { "trending" }
        return AutonomousTask(
            instruction = segment,
            targetApp = "YouTube",
            targetPackage = "com.google.android.youtube",
            steps = listOf(
                ExecutionStep(
                    title = "Open YouTube and search '$query'",
                    actionType = ActionType.OPEN_YOUTUBE_SEARCH,
                    targetQuery = query
                ),
                ExecutionStep(
                    title = "Verify YouTube search screen",
                    actionType = ActionType.VERIFY_UI_STATE,
                    targetQuery = "com.google.android.youtube"
                )
            ),
            status = TaskState.PLANNING
        )
    }

    private fun buildBrowserTask(segment: String): AutonomousTask {
        val query = extractAfterKeywords(segment, listOf("search for ", "search ", "google "))
            .trim()
            .ifEmpty { "latest Android news" }
        return AutonomousTask(
            instruction = segment,
            targetApp = "Browser",
            targetPackage = "com.android.chrome",
            steps = listOf(
                ExecutionStep(
                    title = "Open browser search for '$query'",
                    actionType = ActionType.OPEN_BROWSER_SEARCH,
                    targetQuery = query
                ),
                ExecutionStep(
                    title = "Verify browser active",
                    actionType = ActionType.VERIFY_UI_STATE,
                    targetQuery = "chrome"
                )
            ),
            status = TaskState.PLANNING
        )
    }

    private fun buildOpenAppTask(segment: String): AutonomousTask? {
        val appName = segment.removePrefix("open ").removePrefix("Open ").trim()
        if (appName.isEmpty()) return null
        val spec = registry.findByKeyword(appName)
        val installed = appsProvider.findAppByQuery(appName)
        val targetPkg = spec?.packageName ?: installed?.packageName ?: appName
        val display = spec?.displayName ?: installed?.appName ?: appName
        return AutonomousTask(
            instruction = segment,
            targetApp = display,
            targetPackage = targetPkg,
            steps = listOf(
                ExecutionStep(
                    title = "Open $display",
                    actionType = ActionType.LAUNCH_APP,
                    targetQuery = targetPkg
                ),
                ExecutionStep(
                    title = "Verify $display launched",
                    actionType = ActionType.VERIFY_UI_STATE,
                    targetQuery = targetPkg
                )
            ),
            status = TaskState.PLANNING
        )
    }

    private fun extractAfterKeywords(source: String, keywords: List<String>): String {
        val lower = source.lowercase()
        for (kw in keywords) {
            val idx = lower.indexOf(kw.lowercase())
            if (idx >= 0) {
                return source.substring(idx + kw.length)
            }
        }
        return ""
    }
}

class TaskPlanner(private val parser: TaskParser) {
    fun plan(command: String): ParsedCommandIntent = parser.parse(command)
}
