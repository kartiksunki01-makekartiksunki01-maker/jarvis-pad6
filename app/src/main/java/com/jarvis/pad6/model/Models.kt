package com.jarvis.pad6.model

import androidx.compose.ui.graphics.Color

enum class AiProvider(
    val id: String,
    val displayName: String,
    val shortName: String,
    val tagline: String,
    val accentHex: Long,
    val webUrl: String,
    val apiSignupUrl: String,
    val androidPackage: String?,
    val defaultModel: String,
    val curatedModels: List<String>,
    val supportsEmbeddedLogin: Boolean
) {
    AUTO(
        id = "auto",
        displayName = "JARVIS Auto Router",
        shortName = "Auto",
        tagline = "Picks the smartest connected AI for every prompt",
        accentHex = 0xFF00E5FF,
        webUrl = "",
        apiSignupUrl = "",
        androidPackage = null,
        defaultModel = "auto-router",
        curatedModels = listOf("auto-router"),
        supportsEmbeddedLogin = false
    ),
    CHATGPT(
        id = "chatgpt",
        displayName = "ChatGPT (OpenAI)",
        shortName = "ChatGPT",
        tagline = "Reasoning, daily chat, coding & vision",
        accentHex = 0xFF10A37F,
        webUrl = "https://chatgpt.com",
        apiSignupUrl = "https://platform.openai.com/api-keys",
        androidPackage = "com.openai.chatgpt",
        defaultModel = "gpt-6.2-sol",
        curatedModels = listOf(
            "gpt-6.2-sol",
            "gpt-6.3-astra",
            "gpt-6.1-terra",
            "gpt-6-luna"
        ),
        supportsEmbeddedLogin = true
    ),
    CLAUDE(
        id = "claude",
        displayName = "Claude Pro (Anthropic)",
        shortName = "Claude",
        tagline = "Nuanced writing, deep analysis & architecture",
        accentHex = 0xFFD97757,
        webUrl = "https://claude.ai",
        apiSignupUrl = "https://console.anthropic.com/settings/keys",
        androidPackage = "com.anthropic.claude",
        defaultModel = "claude-sonnet-5-6",
        curatedModels = listOf(
            "claude-sonnet-5-6",
            "claude-opus-5-6",
            "claude-haiku-5-5",
            "claude-fable-5-2"
        ),
        supportsEmbeddedLogin = true
    ),
    GEMINI(
        id = "gemini",
        displayName = "Google Gemini",
        shortName = "Gemini",
        tagline = "Fast multimodal, live info & free API tier",
        accentHex = 0xFF4C8BF5,
        webUrl = "https://gemini.google.com",
        apiSignupUrl = "https://aistudio.google.com/apikey",
        androidPackage = "com.google.android.apps.bard",
        defaultModel = "gemini-4-hydrogen",
        curatedModels = listOf(
            "gemini-4-hydrogen",
            "gemini-4-neon",
            "gemini-4-carbon",
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite"
        ),
        supportsEmbeddedLogin = false // Google OAuth blocks generic embedded WebViews; use Custom Tab / App
    ),
    ANTIGRAVITY(
        id = "antigravity",
        displayName = "Google Antigravity",
        shortName = "Antigravity",
        tagline = "Autonomous coding sandbox, web research & cron triggers",
        accentHex = 0xFF9D7BFF,
        webUrl = "https://aistudio.google.com",
        apiSignupUrl = "https://aistudio.google.com/apikey",
        androidPackage = null,
        defaultModel = "gemini-4-hydrogen",
        curatedModels = listOf(
            "gemini-4-hydrogen",
            "gemini-4-neon",
            "gemini-4-carbon",
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite"
        ),
        supportsEmbeddedLogin = false
    ),
    COUNCIL(
        id = "council",
        displayName = "All-AI Council",
        shortName = "Council",
        tagline = "Consult ChatGPT, Claude, Gemini & Antigravity together",
        accentHex = 0xFFF5B041,
        webUrl = "",
        apiSignupUrl = "",
        androidPackage = null,
        defaultModel = "council-synth",
        curatedModels = listOf("council-synth"),
        supportsEmbeddedLogin = false
    );

    val accentColor: Color get() = Color(accentHex)

    companion object {
        val coreProviders = listOf(CHATGPT, CLAUDE, GEMINI, ANTIGRAVITY)
        val selectableModes = listOf(AUTO, CHATGPT, CLAUDE, GEMINI, ANTIGRAVITY, COUNCIL)

        fun fromId(id: String?): AiProvider =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
    }
}

enum class ConnectionMode(val label: String) {
    SIGN_IN_PORTAL("Sign-In Portal (No API Key)"),
    API_KEY_POWER("API Key (Direct Live)"),
    CUSTOM_ENDPOINT("Custom Endpoint (OpenRouter / Ollama)")
}

enum class OpenTargetPreference(val label: String) {
    NATIVE_APP("Official App"),
    CUSTOM_TAB("Chrome Tab (Safe Sign-In)"),
    IN_APP_PORTAL("In-App Split Portal")
}

enum class WorkspaceMode(val label: String) {
    SINGLE("Single"),
    SPLIT_2X("Split 2×"),
    COUNCIL_4X("Council 4×"),
    NATIVE_LOG("JARVIS Log")
}

data class WorkspaceDispatch(
    val id: Long = System.currentTimeMillis(),
    val targets: List<AiProvider>,
    val prompt: String
)

enum class VoiceState(val label: String) {
    IDLE("STANDBY"),
    LISTENING("LISTENING"),
    THINKING("REASONING"),
    SPEAKING("SPEAKING"),
    ERROR("VOICE PAUSED")
}

enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM
}

data class CouncilEntry(
    val providerId: String,
    val model: String,
    val content: String,
    val latencyMs: Long,
    val isError: Boolean = false
)

data class ChatMessage(
    val id: Long = 0L,
    val role: MessageRole,
    val content: String,
    val providerId: String,
    val model: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val latencyMs: Long = 0L,
    val isPortalHandoff: Boolean = false,
    val handoffPrompt: String = "",
    val councilEntries: List<CouncilEntry> = emptyList(),
    val imagePreviewBase64: String? = null
)

data class MemoryEntry(
    val id: Long = 0L,
    val title: String,
    val content: String,
    val category: String = "Note",
    val isPinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

enum class TaskScheduleType(val label: String) {
    INTERVAL_MINUTES("Repeat Interval"),
    ANTIGRAVITY_TRIGGER("Antigravity Cloud Cron")
}

data class AgentTask(
    val id: Long = 0L,
    val name: String,
    val prompt: String,
    val providerId: String,
    val scheduleType: TaskScheduleType = TaskScheduleType.INTERVAL_MINUTES,
    val intervalMinutes: Int = 60,
    val cronExpression: String = "0 9 * * *",
    val isEnabled: Boolean = true,
    val lastRunAt: Long = 0L,
    val lastResult: String = "",
    val remoteTriggerId: String = ""
)

data class AgentLogEntry(
    val id: Long = 0L,
    val source: String,
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class ProviderStatusSnapshot(
    val provider: AiProvider,
    val mode: ConnectionMode,
    val selectedModel: String,
    val openTarget: OpenTargetPreference,
    val hasApiKey: Boolean,
    val isSignInMarked: Boolean,
    val isNativeAppInstalled: Boolean,
    val customBaseUrl: String,
    val customModels: List<String>,
    val hasChatGptOAuthClient: Boolean = false
) {
    val canCallLiveApi: Boolean
        get() = when (mode) {
            ConnectionMode.API_KEY_POWER -> hasApiKey
            ConnectionMode.CUSTOM_ENDPOINT -> customBaseUrl.isNotBlank()
            ConnectionMode.SIGN_IN_PORTAL -> false
        }

    val statusBadge: String
        get() = when {
            canCallLiveApi && mode == ConnectionMode.CUSTOM_ENDPOINT -> "Custom Endpoint Live"
            canCallLiveApi -> "API Live"
            isSignInMarked -> "Signed In (Portal)"
            isNativeAppInstalled -> "App Installed"
            else -> "Ready to Sign In"
        }
}
