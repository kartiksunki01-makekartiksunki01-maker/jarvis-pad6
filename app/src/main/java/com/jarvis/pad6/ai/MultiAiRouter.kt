package com.jarvis.pad6.ai

import com.jarvis.pad6.model.AiProvider
import com.jarvis.pad6.model.ChatMessage
import com.jarvis.pad6.model.MemoryEntry
import com.jarvis.pad6.model.ProviderStatusSnapshot

data class SwitchCommand(
    val targetProvider: AiProvider,
    val targetModel: String? = null,
    val trailingPrompt: String? = null
)

object MultiAiRouter {

    private val switchVerbRegex = Regex(
        """^(?:hey\s+jarvis[,:\s]*)?(?:please\s+)?(?:switch|change|set|swap|use|ask|talk\s+to|route\s+to)(?:\s+(?:model|ai|assistant|provider))?(?:\s+to)?\s+(.+)$""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Parses spoken or typed model-switching commands like:
     * - "switch to Claude"
     * - "use Claude Opus"
     * - "change model to gpt-6.3-astra"
     * - "ask Gemini Neon what the weather is"
     * - "switch to Antigravity Carbon"
     * - "council mode"
     * - "auto mode"
     */
    fun parseSwitchCommand(rawInput: String): SwitchCommand? {
        val text = rawInput.trim()
        if (text.isEmpty()) return null
        val lower = text.lowercase()

        // Shorthand exact phrases
        if (lower in setOf("council", "council mode", "all ai", "all four", "all ais", "ask all", "ask everyone")) {
            return SwitchCommand(AiProvider.COUNCIL)
        }
        if (lower in setOf("auto", "auto mode", "router", "auto router", "jarvis auto")) {
            return SwitchCommand(AiProvider.AUTO)
        }

        val match = switchVerbRegex.matchEntire(text) ?: return null
        val isAskVerb = lower.contains(Regex("""\bask\s+"""))
        val tail = match.groupValues[1].trim()
        val tailLower = tail.lowercase()

        val (provider, matchedPrefixLength) = matchProvider(tailLower) ?: return null
        val remainder = tail.substring(matchedPrefixLength).trim().trimStart(':', ',', '-', ' ')

        // Check if remainder starts with a model alias or explicit model ID
        val (model, afterModel) = extractModel(provider, remainder)

        val trailingPrompt = when {
            afterModel.isNotBlank() && (isAskVerb || afterModel.split(" ").size >= 2) -> afterModel
            else -> null
        }

        return SwitchCommand(
            targetProvider = provider,
            targetModel = model,
            trailingPrompt = trailingPrompt
        )
    }

    private fun matchProvider(lower: String): Pair<AiProvider, Int>? {
        // First, match explicit hyphenated model IDs directly (e.g. "gpt-6.3-astra", "claude-opus-5-6")
        for (provider in AiProvider.coreProviders) {
            for (modelId in provider.curatedModels) {
                val ml = modelId.lowercase()
                if (lower == ml || lower.startsWith("$ml ") || lower.startsWith("$ml:") || lower.startsWith("$ml,")) {
                    return provider to 0 // preserve full model ID for extractModel
                }
            }
        }
        val candidates = listOf(
            "anti-gravity" to AiProvider.ANTIGRAVITY,
            "antigravity" to AiProvider.ANTIGRAVITY,
            "gravity" to AiProvider.ANTIGRAVITY,
            "chat gpt" to AiProvider.CHATGPT,
            "chatgpt" to AiProvider.CHATGPT,
            "openai" to AiProvider.CHATGPT,
            "gpt" to AiProvider.CHATGPT,
            "claude pro" to AiProvider.CLAUDE,
            "claude" to AiProvider.CLAUDE,
            "anthropic" to AiProvider.CLAUDE,
            "google gemini" to AiProvider.GEMINI,
            "gemini" to AiProvider.GEMINI,
            "all ai council" to AiProvider.COUNCIL,
            "council mode" to AiProvider.COUNCIL,
            "council" to AiProvider.COUNCIL,
            "all four" to AiProvider.COUNCIL,
            "all ais" to AiProvider.COUNCIL,
            "auto mode" to AiProvider.AUTO,
            "auto router" to AiProvider.AUTO,
            "auto" to AiProvider.AUTO
        )
        for ((token, provider) in candidates) {
            if (lower == token || lower.startsWith("$token ") || lower.startsWith("$token:") || lower.startsWith("$token,")) {
                return provider to token.length
            }
        }
        // Check direct model aliases without naming the provider
        val modelShortcuts = listOf(
            "opus" to AiProvider.CLAUDE,
            "sonnet" to AiProvider.CLAUDE,
            "haiku" to AiProvider.CLAUDE,
            "fable" to AiProvider.CLAUDE,
            "astra" to AiProvider.CHATGPT,
            "sol" to AiProvider.CHATGPT,
            "terra" to AiProvider.CHATGPT,
            "luna" to AiProvider.CHATGPT,
            "hydrogen" to AiProvider.GEMINI,
            "neon" to AiProvider.GEMINI,
            "carbon" to AiProvider.GEMINI
        )
        for ((alias, provider) in modelShortcuts) {
            if (lower == alias || lower.startsWith("$alias ")) {
                return provider to 0 // leave alias for extractModel
            }
        }
        return null
    }

    private fun extractModel(provider: AiProvider, remainder: String): Pair<String?, String> {
        if (remainder.isBlank()) return null to ""
        val lower = remainder.lowercase()

        // Direct curated model ID match
        for (modelId in provider.curatedModels) {
            if (lower == modelId.lowercase() || lower.startsWith("${modelId.lowercase()} ")) {
                return modelId to remainder.substring(modelId.length).trim()
            }
        }

        // Friendly spoken aliases
        val aliases: List<Pair<String, String>> = when (provider) {
            AiProvider.CHATGPT -> listOf(
                "6.3 astra" to "gpt-6.3-astra",
                "astra" to "gpt-6.3-astra",
                "6.2 sol" to "gpt-6.2-sol",
                "sol" to "gpt-6.2-sol",
                "6.1 terra" to "gpt-6.1-terra",
                "terra" to "gpt-6.1-terra",
                "6 luna" to "gpt-6-luna",
                "luna" to "gpt-6-luna"
            )
            AiProvider.CLAUDE -> listOf(
                "fable 5.2" to "claude-fable-5-2",
                "fable" to "claude-fable-5-2",
                "opus 5.6" to "claude-opus-5-6",
                "opus" to "claude-opus-5-6",
                "sonnet 5.6" to "claude-sonnet-5-6",
                "sonnet" to "claude-sonnet-5-6",
                "haiku 5.5" to "claude-haiku-5-5",
                "haiku" to "claude-haiku-5-5"
            )
            AiProvider.GEMINI, AiProvider.ANTIGRAVITY -> listOf(
                "hydrogen" to "gemini-4-hydrogen",
                "neon" to "gemini-4-neon",
                "carbon" to "gemini-4-carbon",
                "3.8 flash" to "gemini-3.8-flash",
                "flash lite" to "gemini-3.5-flash-lite",
                "flash" to "gemini-3.8-flash"
            )
            else -> emptyList()
        }

        for ((alias, modelId) in aliases) {
            if (lower == alias || lower.startsWith("$alias ") || lower.startsWith("$alias:") || lower.startsWith("$alias,")) {
                return modelId to remainder.substring(alias.length).trim().trimStart(':', ',', ' ')
            }
        }
        return null to remainder
    }

    /**
     * Chooses the best AI provider when active mode is AUTO.
     * Prefers live API providers when configured; otherwise picks the best provider for Portal handoff.
     */
    fun chooseAutoProvider(
        prompt: String,
        statuses: Map<AiProvider, ProviderStatusSnapshot>,
        hasImage: Boolean
    ): AiProvider {
        val lower = prompt.lowercase()

        // Explicit council triggers
        if (lower.contains("council") || lower.contains("ask all") || lower.contains("compare all") ||
            lower.contains("debate between") || lower.contains("all 4 ai") || lower.contains("all four ai")
        ) {
            return AiProvider.COUNCIL
        }

        val preferredOrder: List<AiProvider> = when {
            lower.containsAny(
                "sandbox", "autonomous", "run code", "browse web", "cron", "trigger",
                "repository", "github", "agent task", "build an app", "deploy"
            ) -> listOf(AiProvider.ANTIGRAVITY, AiProvider.CLAUDE, AiProvider.CHATGPT, AiProvider.GEMINI)

            lower.containsAny(
                "code", "debug", "refactor", "architecture", "essay", "write a", "review",
                "analyze", "legal", "contract", "nuance", "strategy"
            ) -> listOf(AiProvider.CLAUDE, AiProvider.ANTIGRAVITY, AiProvider.CHATGPT, AiProvider.GEMINI)

            hasImage || lower.containsAny(
                "screenshot", "image", "photo", "chart", "latest", "today", "news",
                "search", "summarize", "quick", "translate", "map"
            ) -> listOf(AiProvider.GEMINI, AiProvider.CHATGPT, AiProvider.CLAUDE, AiProvider.ANTIGRAVITY)

            else -> listOf(AiProvider.CHATGPT, AiProvider.GEMINI, AiProvider.CLAUDE, AiProvider.ANTIGRAVITY)
        }

        // First preference: a provider with live API access configured
        val liveMatch = preferredOrder.firstOrNull { statuses[it]?.canCallLiveApi == true }
        if (liveMatch != null) return liveMatch

        // Second preference: a provider explicitly marked signed-in in portal mode
        val signedMatch = preferredOrder.firstOrNull { statuses[it]?.isSignInMarked == true }
        if (signedMatch != null) return signedMatch

        // Third preference: installed native app
        val installedMatch = preferredOrder.firstOrNull { statuses[it]?.isNativeAppInstalled == true }
        if (installedMatch != null) return installedMatch

        return preferredOrder.first()
    }

    fun buildSystemPrompt(
        userName: String,
        memories: List<MemoryEntry>,
        includeMemories: Boolean
    ): String {
        val sb = StringBuilder()
        sb.append(
            "You are JARVIS, an always-on personal AI assistant running on $userName's Android Xiaomi Pad 6 tablet. " +
                "Be concise, intelligent, well-structured, and ready for spoken TTS playback when answers are short. " +
                "Coordinate clearly across ChatGPT, Claude, Gemini, and Antigravity."
        )
        if (includeMemories && memories.isNotEmpty()) {
            val selected = memories.sortedByDescending { it.isPinned }.take(12)
            sb.append("\n\nPersistent user memories:\n")
            selected.forEach { m ->
                val pin = if (m.isPinned) "[PINNED] " else ""
                sb.append("- $pin${m.title}: ${m.content}\n")
            }
        }
        return sb.toString()
    }

    fun buildPortalHandoffPrompt(
        userPrompt: String,
        memories: List<MemoryEntry>,
        includeMemories: Boolean
    ): String {
        val pinned = memories.filter { it.isPinned }.take(6)
        if (!includeMemories || pinned.isEmpty()) return userPrompt.trim()
        val context = pinned.joinToString("; ") { "${it.title}: ${it.content}" }
        return buildString {
            append("[JARVIS Context — $context]\n\n")
            append(userPrompt.trim())
        }
    }

    fun recentHistoryForApi(messages: List<ChatMessage>, maxTurns: Int = 10): List<ChatMessage> =
        messages
            .filter { !it.isPortalHandoff && it.content.isNotBlank() }
            .takeLast(maxTurns)

    private fun String.containsAny(vararg keywords: String): Boolean =
        keywords.any { this.contains(it, ignoreCase = true) }
}
