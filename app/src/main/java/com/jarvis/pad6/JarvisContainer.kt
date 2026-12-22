package com.jarvis.pad6

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.jarvis.pad6.actions.DeviceActionExecutor
import com.jarvis.pad6.ai.AiApiClient
import com.jarvis.pad6.ai.AntigravityTriggerInfo
import com.jarvis.pad6.ai.MultiAiRouter
import com.jarvis.pad6.ai.PortalAuthLauncher
import com.jarvis.pad6.ai.ProviderCallCredential
import com.jarvis.pad6.data.JarvisDatabase
import com.jarvis.pad6.data.SecureVault
import com.jarvis.pad6.data.SettingsStore
import com.jarvis.pad6.model.AgentLogEntry
import com.jarvis.pad6.model.AgentTask
import com.jarvis.pad6.model.AiProvider
import com.jarvis.pad6.model.ChatMessage
import com.jarvis.pad6.model.ConnectionMode
import com.jarvis.pad6.model.MemoryEntry
import com.jarvis.pad6.model.MessageRole
import com.jarvis.pad6.model.OpenTargetPreference
import com.jarvis.pad6.model.ProviderStatusSnapshot
import com.jarvis.pad6.model.TaskScheduleType
import com.jarvis.pad6.model.VoiceState
import com.jarvis.pad6.model.WorkspaceDispatch
import com.jarvis.pad6.model.WorkspaceMode
import com.jarvis.pad6.service.JarvisForegroundService
import com.jarvis.pad6.service.JarvisWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class JarvisContainer(private val appContext: Context) : TextToSpeech.OnInitListener {

    val vault = SecureVault(appContext)
    val database = JarvisDatabase(appContext)
    val settings = SettingsStore(appContext)
    val apiClient = AiApiClient()
    val deviceActions = DeviceActionExecutor(appContext, database)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var ttsReady = false

    private val _messages = MutableStateFlow(database.getMessages())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _memories = MutableStateFlow(database.getMemories())
    val memories: StateFlow<List<MemoryEntry>> = _memories.asStateFlow()

    private val _tasks = MutableStateFlow(database.getTasks())
    val tasks: StateFlow<List<AgentTask>> = _tasks.asStateFlow()

    private val _logs = MutableStateFlow(database.getLogs())
    val logs: StateFlow<List<AgentLogEntry>> = _logs.asStateFlow()

    private val _activeProvider = MutableStateFlow(settings.activeProvider)
    val activeProvider: StateFlow<AiProvider> = _activeProvider.asStateFlow()

    private val _providerStatuses = MutableStateFlow(loadProviderStatuses())
    val providerStatuses: StateFlow<Map<AiProvider, ProviderStatusSnapshot>> = _providerStatuses.asStateFlow()

    private val _voiceState = MutableStateFlow(VoiceState.IDLE)
    val voiceState: StateFlow<VoiceState> = _voiceState.asStateFlow()

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _lastPortalPrompt = MutableStateFlow("")
    val lastPortalPrompt: StateFlow<String> = _lastPortalPrompt.asStateFlow()

    private val _portalTarget = MutableStateFlow(AiProvider.CHATGPT)
    val portalTarget: StateFlow<AiProvider> = _portalTarget.asStateFlow()

    private val _navigateTabEvent = MutableStateFlow<Int?>(null)
    val navigateTabEvent: StateFlow<Int?> = _navigateTabEvent.asStateFlow()

    private val _remoteTriggers = MutableStateFlow<List<AntigravityTriggerInfo>>(emptyList())
    val remoteTriggers: StateFlow<List<AntigravityTriggerInfo>> = _remoteTriggers.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _workspaceMode = MutableStateFlow(
        runCatching { WorkspaceMode.valueOf(settings.workspaceModeName) }.getOrDefault(WorkspaceMode.SINGLE)
    )
    val workspaceMode: StateFlow<WorkspaceMode> = _workspaceMode.asStateFlow()

    private val _workspaceSingleProvider = MutableStateFlow(settings.workspaceSingleProvider)
    val workspaceSingleProvider: StateFlow<AiProvider> = _workspaceSingleProvider.asStateFlow()

    private val _splitLeftProvider = MutableStateFlow(settings.splitLeftProvider)
    val splitLeftProvider: StateFlow<AiProvider> = _splitLeftProvider.asStateFlow()

    private val _splitRightProvider = MutableStateFlow(settings.splitRightProvider)
    val splitRightProvider: StateFlow<AiProvider> = _splitRightProvider.asStateFlow()

    private val _dispatchPromptEvent = MutableStateFlow<WorkspaceDispatch?>(null)
    val dispatchPromptEvent: StateFlow<WorkspaceDispatch?> = _dispatchPromptEvent.asStateFlow()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.getDefault()
            tts?.setSpeechRate(settings.ttsRate)
            tts?.setPitch(settings.ttsPitch)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _voiceState.value = VoiceState.SPEAKING
                }

                override fun onDone(utteranceId: String?) {
                    if (_voiceState.value == VoiceState.SPEAKING) {
                        _voiceState.value = VoiceState.IDLE
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (_voiceState.value == VoiceState.SPEAKING) {
                        _voiceState.value = VoiceState.IDLE
                    }
                }
            })
            ttsReady = true
        }
    }

    fun speak(text: String) {
        if (!ttsReady) return
        val clean = text
            .replace(Regex("""```[\s\S]*?```"""), " Code block omitted. ")
            .replace(Regex("""[*_#`]+"""), "")
            .take(650)
            .trim()
        if (clean.isBlank()) return
        tts?.setSpeechRate(settings.ttsRate)
        tts?.setPitch(settings.ttsPitch)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun stopSpeaking() {
        tts?.stop()
        if (_voiceState.value == VoiceState.SPEAKING) _voiceState.value = VoiceState.IDLE
    }

    fun updateVoiceState(state: VoiceState) {
        _voiceState.value = state
    }

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun consumeTabEvent() {
        _navigateTabEvent.value = null
    }

    fun consumeDispatchEvent() {
        _dispatchPromptEvent.value = null
    }

    fun setWorkspaceMode(mode: WorkspaceMode) {
        _workspaceMode.value = mode
        settings.workspaceModeName = mode.name
        if (mode == WorkspaceMode.COUNCIL_4X) {
            _activeProvider.value = AiProvider.COUNCIL
        }
        database.addLog("WORKSPACE", "Layout switched to ${mode.label}")
        _logs.value = database.getLogs()
    }

    fun setWorkspaceSingleProvider(provider: AiProvider) {
        if (provider !in AiProvider.coreProviders) return
        _workspaceSingleProvider.value = provider
        settings.workspaceSingleProvider = provider
        _workspaceMode.value = WorkspaceMode.SINGLE
        settings.workspaceModeName = WorkspaceMode.SINGLE.name
        setActiveProvider(provider)
    }

    fun setSplitLeftProvider(provider: AiProvider) {
        if (provider !in AiProvider.coreProviders) return
        _splitLeftProvider.value = provider
        settings.splitLeftProvider = provider
    }

    fun setSplitRightProvider(provider: AiProvider) {
        if (provider !in AiProvider.coreProviders) return
        _splitRightProvider.value = provider
        settings.splitRightProvider = provider
    }

    fun currentWorkspaceTargets(): List<AiProvider> = when (_workspaceMode.value) {
        WorkspaceMode.SINGLE -> listOf(_workspaceSingleProvider.value)
        WorkspaceMode.SPLIT_2X -> listOf(_splitLeftProvider.value, _splitRightProvider.value).distinct()
        WorkspaceMode.COUNCIL_4X -> AiProvider.coreProviders
        WorkspaceMode.NATIVE_LOG -> listOf(_workspaceSingleProvider.value)
    }

    fun refreshStateFromDb() {
        _messages.value = database.getMessages()
        _memories.value = database.getMemories()
        _tasks.value = database.getTasks()
        _logs.value = database.getLogs()
        _providerStatuses.value = loadProviderStatuses()
    }

    fun loadProviderStatuses(): Map<AiProvider, ProviderStatusSnapshot> =
        AiProvider.coreProviders.associateWith { p ->
            val installed = PortalAuthLauncher.isNativeAppInstalled(appContext, p)
            val mode = settings.getConnectionMode(p)
            val hasKey = when (p) {
                AiProvider.CHATGPT -> vault.hasSecret(SecureVault.KEY_OPENAI_API) ||
                    vault.hasSecret(SecureVault.KEY_CHATGPT_OAUTH_ACCESS_TOKEN)
                AiProvider.CLAUDE -> vault.hasSecret(SecureVault.KEY_CLAUDE_API)
                AiProvider.GEMINI, AiProvider.ANTIGRAVITY -> vault.hasSecret(SecureVault.KEY_GEMINI_API)
                else -> false
            }
            val fetched = settings.getFetchedModels(p)
            val mergedModels = (p.curatedModels + fetched).distinct()
            ProviderStatusSnapshot(
                provider = p,
                mode = mode,
                selectedModel = settings.getSelectedModel(p),
                openTarget = settings.getOpenTarget(p, installed),
                hasApiKey = hasKey,
                isSignInMarked = settings.isSignInMarked(p),
                isNativeAppInstalled = installed,
                customBaseUrl = settings.customBaseUrl,
                customModels = mergedModels,
                hasChatGptOAuthClient = vault.hasSecret(SecureVault.KEY_CHATGPT_OAUTH_CLIENT_ID)
            )
        }

    fun setActiveProvider(provider: AiProvider, modelOverride: String? = null) {
        settings.activeProvider = provider
        _activeProvider.value = provider
        if (!modelOverride.isNullOrBlank() && provider in AiProvider.coreProviders) {
            settings.setSelectedModel(provider, modelOverride)
        }
        _providerStatuses.value = loadProviderStatuses()
        database.addLog("ROUTER", "Active mode switched to ${provider.displayName}" +
            (modelOverride?.let { " ($it)" } ?: ""))
        _logs.value = database.getLogs()
    }

    fun setProviderModel(provider: AiProvider, modelId: String) {
        settings.setSelectedModel(provider, modelId)
        _providerStatuses.value = loadProviderStatuses()
        database.addLog("MODEL", "${provider.shortName} model set to $modelId")
        _logs.value = database.getLogs()
    }

    fun setProviderMode(provider: AiProvider, mode: ConnectionMode) {
        settings.setConnectionMode(provider, mode)
        _providerStatuses.value = loadProviderStatuses()
    }

    fun setOpenTarget(provider: AiProvider, target: OpenTargetPreference) {
        settings.setOpenTarget(provider, target)
        _providerStatuses.value = loadProviderStatuses()
    }

    fun markProviderSignedIn(provider: AiProvider, signedIn: Boolean) {
        settings.setSignInMarked(provider, signedIn)
        _providerStatuses.value = loadProviderStatuses()
        database.addLog("AUTH", "${provider.shortName} Sign-In Portal marked ${if (signedIn) "connected" else "signed out"}.")
        _logs.value = database.getLogs()
    }

    fun saveApiKey(provider: AiProvider, key: String) {
        when (provider) {
            AiProvider.CHATGPT -> vault.putSecret(SecureVault.KEY_OPENAI_API, key)
            AiProvider.CLAUDE -> vault.putSecret(SecureVault.KEY_CLAUDE_API, key)
            AiProvider.GEMINI, AiProvider.ANTIGRAVITY -> vault.putSecret(SecureVault.KEY_GEMINI_API, key)
            else -> Unit
        }
        if (key.isNotBlank()) {
            settings.setConnectionMode(provider, ConnectionMode.API_KEY_POWER)
            if (provider == AiProvider.GEMINI) {
                settings.setConnectionMode(AiProvider.ANTIGRAVITY, ConnectionMode.API_KEY_POWER)
            }
        }
        _providerStatuses.value = loadProviderStatuses()
        _statusBanner.value = "${provider.shortName} key updated securely (Keystore AES-256)."
    }

    fun saveCustomEndpoint(baseUrl: String, modelId: String, token: String) {
        settings.customBaseUrl = baseUrl
        settings.customModelId = modelId
        vault.putSecret(SecureVault.KEY_CUSTOM_TOKEN, token)
        _providerStatuses.value = loadProviderStatuses()
        _statusBanner.value = "Custom OpenAI-compatible endpoint saved."
    }

    fun saveChatGptOAuthClientId(clientId: String) {
        vault.putSecret(SecureVault.KEY_CHATGPT_OAUTH_CLIENT_ID, clientId)
        _providerStatuses.value = loadProviderStatuses()
    }

    fun startOfficialChatGptOAuth() {
        val clientId = vault.getSecret(SecureVault.KEY_CHATGPT_OAUTH_CLIENT_ID)
        if (clientId.isBlank()) {
            _statusBanner.value = "Enter your own OpenAI oaiapp_ Client ID first, or use the one-tap ChatGPT Sign-In Portal button."
            return
        }
        val (url, verifier, state) = apiClient.createChatGptPkceAuthUrl(clientId)
        vault.putSecret(SecureVault.KEY_CHATGPT_OAUTH_VERIFIER, verifier)
        vault.putSecret(SecureVault.KEY_CHATGPT_OAUTH_STATE, state)
        PortalAuthLauncher.openSignInCustomTab(appContext, url)
    }

    fun handleOAuthRedirect(uri: Uri) {
        if (uri.scheme != "jarvispad6" || uri.host != "oauth") return
        val code = uri.getQueryParameter("code") ?: return
        val state = uri.getQueryParameter("state").orEmpty()
        val expectedState = vault.getSecret(SecureVault.KEY_CHATGPT_OAUTH_STATE)
        val clientId = vault.getSecret(SecureVault.KEY_CHATGPT_OAUTH_CLIENT_ID)
        val verifier = vault.getSecret(SecureVault.KEY_CHATGPT_OAUTH_VERIFIER)
        if (expectedState.isNotBlank() && state != expectedState) {
            _statusBanner.value = "OAuth state mismatch — sign-in aborted safely."
            return
        }
        scope.launch {
            val res = apiClient.exchangeChatGptAuthCode(clientId, code, verifier)
            res.onSuccess { token ->
                vault.putSecret(SecureVault.KEY_CHATGPT_OAUTH_ACCESS_TOKEN, token)
                settings.setConnectionMode(AiProvider.CHATGPT, ConnectionMode.API_KEY_POWER)
                settings.setSignInMarked(AiProvider.CHATGPT, true)
                _providerStatuses.value = loadProviderStatuses()
                _statusBanner.value = "Signed in with ChatGPT OAuth!"
                database.addLog("AUTH", "Completed official Sign in with ChatGPT PKCE flow.")
                _logs.value = database.getLogs()
            }.onFailure {
                _statusBanner.value = "Sign in with ChatGPT failed: ${it.message}"
            }
        }
    }

    fun refreshRemoteModels(provider: AiProvider) {
        val cred = buildCredential(provider)
        if (cred == null) {
            _statusBanner.value = "Add an API key for ${provider.shortName} (or configure Custom Endpoint) to fetch live models."
            return
        }
        scope.launch {
            val result = apiClient.fetchModels(
                provider = provider,
                apiKey = if (cred.mode == ConnectionMode.CUSTOM_ENDPOINT) cred.customToken else cred.apiKey,
                customBaseUrl = cred.customBaseUrl
            )
            result.onSuccess { list ->
                if (list.isNotEmpty()) {
                    settings.setFetchedModels(provider, list)
                    _providerStatuses.value = loadProviderStatuses()
                    _statusBanner.value = "Fetched ${list.size} live models for ${provider.shortName}."
                } else {
                    _statusBanner.value = "No models returned for ${provider.shortName}."
                }
            }.onFailure {
                _statusBanner.value = "Model fetch error: ${it.message}"
            }
        }
    }

    fun buildCredential(provider: AiProvider): ProviderCallCredential? {
        val mode = settings.getConnectionMode(provider)
        if (mode == ConnectionMode.CUSTOM_ENDPOINT) {
            val base = settings.customBaseUrl
            if (base.isBlank()) return null
            return ProviderCallCredential(
                provider = provider,
                mode = ConnectionMode.CUSTOM_ENDPOINT,
                apiKey = "",
                model = settings.customModelId.ifBlank { provider.defaultModel },
                customBaseUrl = base,
                customToken = vault.getSecret(SecureVault.KEY_CUSTOM_TOKEN)
            )
        }
        if (mode != ConnectionMode.API_KEY_POWER) return null
        val key = when (provider) {
            AiProvider.CHATGPT -> vault.getSecret(SecureVault.KEY_OPENAI_API)
            AiProvider.CLAUDE -> vault.getSecret(SecureVault.KEY_CLAUDE_API)
            AiProvider.GEMINI, AiProvider.ANTIGRAVITY -> vault.getSecret(SecureVault.KEY_GEMINI_API)
            else -> ""
        }
        val oauthToken = if (provider == AiProvider.CHATGPT) {
            vault.getSecret(SecureVault.KEY_CHATGPT_OAUTH_ACCESS_TOKEN)
        } else ""
        if (key.isBlank() && oauthToken.isBlank()) return null
        return ProviderCallCredential(
            provider = provider,
            mode = ConnectionMode.API_KEY_POWER,
            apiKey = key,
            model = settings.getSelectedModel(provider),
            oauthAccessToken = oauthToken
        )
    }

    // ---- Main Command & Conversation Pipeline ----

    fun processUserInput(
        rawText: String,
        fromVoice: Boolean = false,
        imageBase64: String? = null,
        imageMimeType: String = "image/jpeg"
    ) {
        val text = rawText.trim()
        if (text.isBlank() && imageBase64.isNullOrBlank()) return

        // Always record the user message
        val userMsg = ChatMessage(
            role = MessageRole.USER,
            content = text.ifBlank { "Analyze the attached image." },
            providerId = _activeProvider.value.id,
            imagePreviewBase64 = imageBase64
        )
        appendMessage(userMsg)
        _lastPortalPrompt.value = userMsg.content

        // 0. Check layout switch commands ("split mode", "split view", "council grid", "2x", "4x")
        val lower = text.lowercase()
        if (lower in setOf("split mode", "split view", "split", "two panes", "2x", "dual mode", "side by side")) {
            setWorkspaceMode(WorkspaceMode.SPLIT_2X)
            _navigateTabEvent.value = 0
            val reply = "Switched to Split 2× (${_splitLeftProvider.value.shortName} + ${_splitRightProvider.value.shortName})."
            _statusBanner.value = reply
            if (fromVoice || settings.autoSpeakReplies) speak(reply)
            return
        }
        if (lower in setOf("council grid", "4x", "four panes", "grid mode", "show all", "show all 4")) {
            setWorkspaceMode(WorkspaceMode.COUNCIL_4X)
            _navigateTabEvent.value = 0
            val reply = "Switched to live Council 4× view inside JARVIS."
            _statusBanner.value = reply
            if (fromVoice || settings.autoSpeakReplies) speak(reply)
            return
        }

        // 1. Check instant spoken/typed model-switch command
        val switchCmd = MultiAiRouter.parseSwitchCommand(text)
        if (switchCmd != null) {
            setActiveProvider(switchCmd.targetProvider, switchCmd.targetModel)
            when (switchCmd.targetProvider) {
                in AiProvider.coreProviders -> {
                    _workspaceSingleProvider.value = switchCmd.targetProvider
                    settings.workspaceSingleProvider = switchCmd.targetProvider
                    _workspaceMode.value = WorkspaceMode.SINGLE
                    settings.workspaceModeName = WorkspaceMode.SINGLE.name
                    _navigateTabEvent.value = 0
                }
                AiProvider.COUNCIL -> {
                    _workspaceMode.value = WorkspaceMode.COUNCIL_4X
                    settings.workspaceModeName = WorkspaceMode.COUNCIL_4X.name
                    _navigateTabEvent.value = 0
                }
                else -> Unit
            }
            val modelNote = switchCmd.targetModel?.let { " ($it)" } ?: ""
            if (switchCmd.trailingPrompt.isNullOrBlank()) {
                val reply = "Switched to ${switchCmd.targetProvider.displayName}$modelNote."
                appendMessage(
                    ChatMessage(
                        role = MessageRole.ASSISTANT,
                        content = reply,
                        providerId = switchCmd.targetProvider.id,
                        model = switchCmd.targetModel ?: "router"
                    )
                )
                _statusBanner.value = reply
                if (fromVoice || settings.autoSpeakReplies) speak(reply)
                return
            } else {
                // Continue executing trailing prompt against the newly selected provider
                executeAiQuery(switchCmd.trailingPrompt, switchCmd.targetProvider, fromVoice, imageBase64, imageMimeType)
                return
            }
        }

        // 2. Check offline Xiaomi Pad 6 device actions
        if (imageBase64.isNullOrBlank()) {
            val actionOutcome = deviceActions.tryExecute(text)
            if (actionOutcome != null) {
                database.addLog(actionOutcome.actionTag, actionOutcome.replyText)
                appendMessage(
                    ChatMessage(
                        role = MessageRole.ASSISTANT,
                        content = actionOutcome.replyText,
                        providerId = "auto",
                        model = "pad6-action"
                    )
                )
                _statusBanner.value = actionOutcome.spokenText
                if (fromVoice || settings.autoSpeakReplies) speak(actionOutcome.spokenText)
                _logs.value = database.getLogs()
                return
            }
        }

        // 3. Route to AI Provider(s)
        val statuses = loadProviderStatuses()
        val chosen = when {
            _workspaceMode.value == WorkspaceMode.COUNCIL_4X -> AiProvider.COUNCIL
            _workspaceMode.value == WorkspaceMode.SPLIT_2X -> _splitLeftProvider.value
            _activeProvider.value == AiProvider.AUTO -> MultiAiRouter.chooseAutoProvider(text, statuses, hasImage = !imageBase64.isNullOrBlank())
            _workspaceMode.value == WorkspaceMode.SINGLE -> _workspaceSingleProvider.value
            else -> _activeProvider.value
        }

        executeAiQuery(userMsg.content, chosen, fromVoice, imageBase64, imageMimeType)
    }

    private fun executeAiQuery(
        prompt: String,
        target: AiProvider,
        fromVoice: Boolean,
        imageBase64: String?,
        imageMimeType: String
    ) {
        val currentMemories = database.getMemories()
        val systemPrompt = MultiAiRouter.buildSystemPrompt(
            userName = settings.userName,
            memories = currentMemories,
            includeMemories = settings.includeMemoriesInPrompts
        )
        val history = MultiAiRouter.recentHistoryForApi(_messages.value.dropLast(1))
        val handoffPrompt = MultiAiRouter.buildPortalHandoffPrompt(
            userPrompt = prompt,
            memories = currentMemories,
            includeMemories = settings.includeMemoriesInPrompts
        )
        _lastPortalPrompt.value = handoffPrompt

        // Split 2x broadcast inside the same app when in live workspace mode without API keys
        if (_workspaceMode.value == WorkspaceMode.SPLIT_2X) {
            val targets = listOf(_splitLeftProvider.value, _splitRightProvider.value).distinct()
            val liveCreds = targets.mapNotNull { buildCredential(it) }
            if (liveCreds.isEmpty()) {
                PortalAuthLauncher.copyToClipboard(appContext, "JARVIS Split Prompt", handoffPrompt)
                _dispatchPromptEvent.value = WorkspaceDispatch(targets = targets, prompt = prompt)
                _navigateTabEvent.value = 0
                database.addLog("BROADCAST", "Sent to ${targets.joinToString(" + ") { it.shortName }} inside JARVIS.")
                _logs.value = database.getLogs()
                if (fromVoice || settings.autoSpeakReplies) {
                    speak("Sent to ${targets.joinToString(" and ") { it.shortName }}.")
                }
                return
            }
        }

        if (target == AiProvider.COUNCIL) {
            val liveCreds = AiProvider.coreProviders.mapNotNull { buildCredential(it) }
            if (liveCreds.isNotEmpty() && _workspaceMode.value == WorkspaceMode.NATIVE_LOG) {
                _isBusy.value = true
                _voiceState.value = VoiceState.THINKING
                scope.launch {
                    val result = apiClient.runCouncil(liveCreds, prompt, systemPrompt, history, imageBase64)
                    _isBusy.value = false
                    _voiceState.value = VoiceState.IDLE
                    val msg = ChatMessage(
                        role = MessageRole.ASSISTANT,
                        content = result.synthesisText,
                        providerId = AiProvider.COUNCIL.id,
                        model = "council-${liveCreds.size}-live",
                        latencyMs = result.totalLatencyMs,
                        councilEntries = result.entries
                    )
                    appendMessage(msg)
                    database.addLog("COUNCIL", "Synthesized ${liveCreds.size} live AI responses in ${result.totalLatencyMs}ms.")
                    _logs.value = database.getLogs()
                    if (fromVoice || settings.autoSpeakReplies) speak(result.synthesisText)
                }
            } else {
                // Zero-API-Key IN-APP Council Broadcast — stays right inside JARVIS!
                PortalAuthLauncher.copyToClipboard(appContext, "JARVIS Council Prompt", handoffPrompt)
                _workspaceMode.value = WorkspaceMode.COUNCIL_4X
                settings.workspaceModeName = WorkspaceMode.COUNCIL_4X.name
                _dispatchPromptEvent.value = WorkspaceDispatch(
                    targets = AiProvider.coreProviders,
                    prompt = prompt
                )
                _navigateTabEvent.value = 0
                database.addLog("COUNCIL", "Broadcasted to all 4 live AI panes inside JARVIS.")
                _logs.value = database.getLogs()
                if (fromVoice || settings.autoSpeakReplies) {
                    speak("Sent to all four AIs inside your Council workspace.")
                }
            }
            return
        }

        val cred = buildCredential(target)
        if (cred != null && _workspaceMode.value == WorkspaceMode.NATIVE_LOG) {
            _isBusy.value = true
            _voiceState.value = VoiceState.THINKING
            scope.launch {
                val res = apiClient.sendSingle(cred, prompt, systemPrompt, history, imageBase64, imageMimeType)
                _isBusy.value = false
                _voiceState.value = VoiceState.IDLE
                appendMessage(
                    ChatMessage(
                        role = MessageRole.ASSISTANT,
                        content = res.text,
                        providerId = target.id,
                        model = res.model,
                        latencyMs = res.latencyMs
                    )
                )
                database.addLog(target.shortName.uppercase(), "Answered in ${res.latencyMs}ms (${res.model}).")
                _logs.value = database.getLogs()
                if (fromVoice || settings.autoSpeakReplies) speak(res.text)
            }
        } else {
            // Zero-API-Key IN-APP Dispatch — switches to the AI right inside JARVIS and fills its input box!
            PortalAuthLauncher.copyToClipboard(appContext, "JARVIS → ${target.shortName}", handoffPrompt)
            _workspaceSingleProvider.value = target
            settings.workspaceSingleProvider = target
            _workspaceMode.value = WorkspaceMode.SINGLE
            settings.workspaceModeName = WorkspaceMode.SINGLE.name
            _dispatchPromptEvent.value = WorkspaceDispatch(
                targets = listOf(target),
                prompt = prompt
            )
            _navigateTabEvent.value = 0
            database.addLog("IN-APP", "Dispatched to ${target.shortName} inside JARVIS.")
            _logs.value = database.getLogs()
            if (fromVoice || settings.autoSpeakReplies) {
                speak("Sending to ${target.shortName}.")
            }
        }
    }

    fun openInPortal(provider: AiProvider, prompt: String? = null) {
        val toSend = (prompt ?: _lastPortalPrompt.value).trim()
        if (provider in AiProvider.coreProviders) {
            _workspaceSingleProvider.value = provider
            settings.workspaceSingleProvider = provider
            _workspaceMode.value = WorkspaceMode.SINGLE
            settings.workspaceModeName = WorkspaceMode.SINGLE.name
            _navigateTabEvent.value = 0
            if (toSend.isNotBlank()) {
                PortalAuthLauncher.copyToClipboard(appContext, "JARVIS → ${provider.shortName}", toSend)
                _dispatchPromptEvent.value = WorkspaceDispatch(targets = listOf(provider), prompt = toSend)
            }
            _statusBanner.value = "Opened ${provider.shortName} inside JARVIS."
        }
    }

    fun setPortalTabProvider(provider: AiProvider) {
        _portalTarget.value = provider
    }

    fun savePortalReply(provider: AiProvider, replyText: String) {
        if (replyText.isBlank()) return
        appendMessage(
            ChatMessage(
                role = MessageRole.ASSISTANT,
                content = replyText.trim(),
                providerId = provider.id,
                model = "portal-paste"
            )
        )
        _statusBanner.value = "Saved ${provider.shortName}'s reply into JARVIS chat."
    }

    fun clearChat() {
        database.clearMessages()
        database.addLog("CHAT", "Conversation cleared.")
        refreshStateFromDb()
    }

    private fun appendMessage(msg: ChatMessage) {
        database.insertMessage(msg)
        _messages.value = database.getMessages()
    }

    // ---- Memory CRUD ----

    fun saveMemory(entry: MemoryEntry) {
        database.upsertMemory(entry)
        database.addLog("MEMORY", "Saved memory: ${entry.title}")
        refreshStateFromDb()
    }

    fun deleteMemory(id: Long) {
        database.deleteMemory(id)
        refreshStateFromDb()
    }

    // ---- Tasks & Antigravity Cloud Triggers ----

    fun saveTask(task: AgentTask) {
        val id = database.upsertTask(task)
        if (task.scheduleType == TaskScheduleType.INTERVAL_MINUTES) {
            if (task.isEnabled) {
                JarvisWorker.schedulePeriodicTask(appContext, id, task.intervalMinutes)
            } else {
                JarvisWorker.cancelTask(appContext, id)
            }
        } else if (task.scheduleType == TaskScheduleType.ANTIGRAVITY_TRIGGER && task.isEnabled) {
            val geminiKey = vault.getSecret(SecureVault.KEY_GEMINI_API)
            if (geminiKey.isNotBlank()) {
                scope.launch {
                    val tz = TimeZone.getDefault().id
                    val model = settings.getSelectedModel(AiProvider.ANTIGRAVITY)
                    val res = apiClient.createAntigravityTrigger(
                        apiKey = geminiKey,
                        displayName = task.name,
                        cronExpression = task.cronExpression,
                        timeZone = tz,
                        prompt = task.prompt,
                        model = model
                    )
                    res.onSuccess { info ->
                        database.upsertTask(task.copy(id = id, remoteTriggerId = info.id, lastResult = "Cloud trigger created (${info.status}). Next: ${info.nextRunTime}"))
                        database.addLog("ANTIGRAVITY", "Created cloud trigger ${info.displayName} (${info.id}).")
                        _statusBanner.value = "Antigravity cloud trigger scheduled!"
                        refreshRemoteTriggers()
                        refreshStateFromDb()
                    }.onFailure {
                        _statusBanner.value = "Trigger error: ${it.message}"
                    }
                }
            } else {
                _statusBanner.value = "Add a Gemini AI Studio API key in Power Mode to schedule Antigravity cloud cron triggers."
            }
        }
        refreshStateFromDb()
    }

    fun runTaskNow(task: AgentTask) {
        JarvisWorker.runTaskNow(appContext, task.id)
        _statusBanner.value = "Running \"${task.name}\" in background..."
    }

    fun deleteTask(task: AgentTask) {
        JarvisWorker.cancelTask(appContext, task.id)
        if (task.remoteTriggerId.isNotBlank()) {
            val geminiKey = vault.getSecret(SecureVault.KEY_GEMINI_API)
            if (geminiKey.isNotBlank()) {
                scope.launch {
                    apiClient.deleteAntigravityTrigger(geminiKey, task.remoteTriggerId)
                    refreshRemoteTriggers()
                }
            }
        }
        database.deleteTask(task.id)
        refreshStateFromDb()
    }

    fun refreshRemoteTriggers() {
        val geminiKey = vault.getSecret(SecureVault.KEY_GEMINI_API)
        if (geminiKey.isBlank()) return
        scope.launch {
            apiClient.listAntigravityTriggers(geminiKey).onSuccess {
                _remoteTriggers.value = it
            }
        }
    }

    // ---- Always-On Service Controls ----

    fun setAlwaysOnEnabled(enabled: Boolean) {
        settings.alwaysOnEnabled = enabled
        val intent = Intent(appContext, JarvisForegroundService::class.java).apply {
            action = if (enabled) JarvisForegroundService.ACTION_START else JarvisForegroundService.ACTION_STOP
        }
        runCatching {
            if (enabled) ContextCompat.startForegroundService(appContext, intent)
            else appContext.stopService(intent)
        }
    }

    fun setContinuousVoice(enabled: Boolean) {
        settings.continuousVoiceEnabled = enabled
        if (settings.alwaysOnEnabled) {
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, JarvisForegroundService::class.java).apply {
                    action = JarvisForegroundService.ACTION_START
                }
            )
        }
    }

    fun setFloatingHudEnabled(enabled: Boolean) {
        settings.floatingHudEnabled = enabled
        val action = if (enabled) JarvisForegroundService.ACTION_SHOW_HUD else JarvisForegroundService.ACTION_HIDE_HUD
        if (enabled && !settings.alwaysOnEnabled) settings.alwaysOnEnabled = true
        runCatching {
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, JarvisForegroundService::class.java).apply { this.action = action }
            )
        }
    }

    fun triggerVoiceListenNow() {
        if (!_isServiceRunning.value) {
            setAlwaysOnEnabled(true)
        }
        runCatching {
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, JarvisForegroundService::class.java).apply {
                    action = JarvisForegroundService.ACTION_LISTEN_ONCE
                }
            )
        }
    }
}
