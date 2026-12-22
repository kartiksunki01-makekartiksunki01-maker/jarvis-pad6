package com.jarvis.pad6.ai

import android.net.Uri
import android.util.Base64
import com.jarvis.pad6.model.AiProvider
import com.jarvis.pad6.model.ChatMessage
import com.jarvis.pad6.model.ConnectionMode
import com.jarvis.pad6.model.CouncilEntry
import com.jarvis.pad6.model.MessageRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class AiApiResult(
    val provider: AiProvider,
    val model: String,
    val text: String,
    val latencyMs: Long,
    val isError: Boolean = false
)

data class AntigravityTriggerInfo(
    val id: String,
    val displayName: String,
    val schedule: String,
    val status: String,
    val nextRunTime: String
)

data class CouncilApiResult(
    val entries: List<CouncilEntry>,
    val synthesisText: String,
    val synthesisProvider: AiProvider?,
    val totalLatencyMs: Long
)

data class ProviderCallCredential(
    val provider: AiProvider,
    val mode: ConnectionMode,
    val apiKey: String,
    val model: String,
    val customBaseUrl: String = "",
    val customToken: String = "",
    val oauthAccessToken: String = ""
)

class AiApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun sendSingle(
        cred: ProviderCallCredential,
        prompt: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        imageBase64: String? = null,
        imageMimeType: String = "image/jpeg"
    ): AiApiResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        try {
            val text = when {
                cred.mode == ConnectionMode.CUSTOM_ENDPOINT -> {
                    callOpenAiCompatible(
                        baseUrl = cred.customBaseUrl.ifBlank { "https://openrouter.ai/api/v1" },
                        apiKey = cred.customToken.ifBlank { cred.apiKey },
                        model = cred.model,
                        prompt = prompt,
                        systemPrompt = systemPrompt,
                        history = history,
                        imageBase64 = imageBase64,
                        imageMimeType = imageMimeType
                    )
                }

                cred.provider == AiProvider.CHATGPT -> {
                    val token = cred.apiKey.ifBlank { cred.oauthAccessToken }
                    require(token.isNotBlank()) { "ChatGPT API key or Sign-in-with-ChatGPT token is missing." }
                    callOpenAiCompatible(
                        baseUrl = "https://api.openai.com/v1",
                        apiKey = token,
                        model = cred.model,
                        prompt = prompt,
                        systemPrompt = systemPrompt,
                        history = history,
                        imageBase64 = imageBase64,
                        imageMimeType = imageMimeType
                    )
                }

                cred.provider == AiProvider.CLAUDE -> {
                    require(cred.apiKey.isNotBlank()) { "Anthropic API key is missing." }
                    callAnthropic(
                        apiKey = cred.apiKey,
                        model = cred.model,
                        prompt = prompt,
                        systemPrompt = systemPrompt,
                        history = history,
                        imageBase64 = imageBase64,
                        imageMimeType = imageMimeType
                    )
                }

                cred.provider == AiProvider.GEMINI -> {
                    require(cred.apiKey.isNotBlank()) { "Gemini API key is missing." }
                    callGemini(
                        apiKey = cred.apiKey,
                        model = cred.model,
                        prompt = prompt,
                        systemPrompt = systemPrompt,
                        history = history,
                        imageBase64 = imageBase64,
                        imageMimeType = imageMimeType
                    )
                }

                cred.provider == AiProvider.ANTIGRAVITY -> {
                    require(cred.apiKey.isNotBlank()) { "Gemini AI Studio API key is required for the managed Antigravity agent." }
                    callAntigravityAgent(
                        apiKey = cred.apiKey,
                        model = cred.model,
                        prompt = if (systemPrompt.isNotBlank()) "$systemPrompt\n\nTask:\n$prompt" else prompt,
                        imageBase64 = imageBase64,
                        imageMimeType = imageMimeType
                    )
                }

                else -> "Unsupported provider: ${cred.provider.displayName}"
            }
            AiApiResult(
                provider = cred.provider,
                model = cred.model,
                text = text.ifBlank { "(Empty response returned by ${cred.provider.shortName}.)" },
                latencyMs = System.currentTimeMillis() - started
            )
        } catch (e: Exception) {
            AiApiResult(
                provider = cred.provider,
                model = cred.model,
                text = "${cred.provider.shortName} error: ${e.message ?: "Request failed"}",
                latencyMs = System.currentTimeMillis() - started,
                isError = true
            )
        }
    }

    suspend fun runCouncil(
        credentials: List<ProviderCallCredential>,
        prompt: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        imageBase64: String? = null
    ): CouncilApiResult = coroutineScope {
        val started = System.currentTimeMillis()
        val deferred = credentials.map { cred ->
            async(Dispatchers.IO) {
                val res = sendSingle(cred, prompt, systemPrompt, history, imageBase64)
                CouncilEntry(
                    providerId = res.provider.id,
                    model = res.model,
                    content = res.text,
                    latencyMs = res.latencyMs,
                    isError = res.isError
                )
            }
        }
        val entries = deferred.awaitAll()
        val successes = entries.filter { !it.isError }

        if (successes.size >= 2) {
            // Synthesize a unified JARVIS verdict using the strongest live model available
            val preferredSynthOrder = listOf(AiProvider.CLAUDE, AiProvider.GEMINI, AiProvider.CHATGPT, AiProvider.ANTIGRAVITY)
            val synthCred = preferredSynthOrder.firstNotNullOfOrNull { p ->
                credentials.firstOrNull { it.provider == p && successes.any { s -> s.providerId == p.id } }
            }
            if (synthCred != null) {
                val dossier = successes.joinToString("\n\n") { entry ->
                    "### ${AiProvider.fromId(entry.providerId).displayName} (${entry.model}):\n${entry.content}"
                }
                val synthPrompt = "You are JARVIS synthesizing the All-AI Council. " +
                    "The user asked:\n\"$prompt\"\n\n" +
                    "Responses from the connected AIs:\n$dossier\n\n" +
                    "Produce ONE sharp, unified JARVIS answer highlighting consensus, the best concrete recommendation, and any important disagreement."
                val synthResult = sendSingle(
                    cred = synthCred,
                    prompt = synthPrompt,
                    systemPrompt = "You are JARVIS synthesizing multiple AI perspectives cleanly for a Xiaomi Pad 6 tablet.",
                    history = emptyList()
                )
                return@coroutineScope CouncilApiResult(
                    entries = entries,
                    synthesisText = synthResult.text,
                    synthesisProvider = synthCred.provider,
                    totalLatencyMs = System.currentTimeMillis() - started
                )
            }
        }

        val fallbackText = if (successes.size == 1) {
            "Council ran with ${successes.size} live API (${AiProvider.fromId(successes.first().providerId).shortName}).\n\n${successes.first().content}"
        } else {
            "No live Council responses succeeded. Check your API keys in Connections or use the Sign-In Portal handoff cards below."
        }
        CouncilApiResult(
            entries = entries,
            synthesisText = fallbackText,
            synthesisProvider = successes.firstOrNull()?.let { AiProvider.fromId(it.providerId) },
            totalLatencyMs = System.currentTimeMillis() - started
        )
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        model: String,
        prompt: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        imageBase64: String?,
        imageMimeType: String
    ): String {
        val url = "${baseUrl.trimEnd('/')}/chat/completions"
        val messages = JSONArray()
        if (systemPrompt.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }
        history.forEach { msg ->
            val role = when (msg.role) {
                MessageRole.USER -> "user"
                MessageRole.ASSISTANT -> "assistant"
                MessageRole.SYSTEM -> "system"
            }
            messages.put(JSONObject().put("role", role).put("content", msg.content))
        }

        val userMsg = JSONObject().put("role", "user")
        if (!imageBase64.isNullOrBlank()) {
            val parts = JSONArray()
                .put(JSONObject().put("type", "text").put("text", prompt))
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", "data:$imageMimeType;base64,$imageBase64"))
                )
            userMsg.put("content", parts)
        } else {
            userMsg.put("content", prompt)
        }
        messages.put(userMsg)

        val bodyJson = JSONObject()
            .put("model", model)
            .put("messages", messages)

        val reqBuilder = Request.Builder()
            .url(url)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(jsonMedia))

        if (apiKey.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer $apiKey")
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException(extractError(resp.code, raw))
            val obj = JSONObject(raw)
            val choice = obj.optJSONArray("choices")?.optJSONObject(0)
            val content = choice?.optJSONObject("message")?.opt("content")
            return when (content) {
                is String -> content
                is JSONArray -> buildString {
                    for (i in 0 until content.length()) {
                        append(content.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }
                else -> obj.optString("output_text", "")
            }
        }
    }

    private fun callAnthropic(
        apiKey: String,
        model: String,
        prompt: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        imageBase64: String?,
        imageMimeType: String
    ): String {
        val messages = JSONArray()
        history.forEach { msg ->
            if (msg.role == MessageRole.USER || msg.role == MessageRole.ASSISTANT) {
                messages.put(
                    JSONObject()
                        .put("role", if (msg.role == MessageRole.USER) "user" else "assistant")
                        .put("content", msg.content)
                )
            }
        }

        val userContent: Any = if (!imageBase64.isNullOrBlank()) {
            JSONArray()
                .put(
                    JSONObject()
                        .put("type", "image")
                        .put(
                            "source",
                            JSONObject()
                                .put("type", "base64")
                                .put("media_type", imageMimeType)
                                .put("data", imageBase64)
                        )
                )
                .put(JSONObject().put("type", "text").put("text", prompt))
        } else {
            prompt
        }
        messages.put(JSONObject().put("role", "user").put("content", userContent))

        val bodyJson = JSONObject()
            .put("model", model)
            .put("max_tokens", 4096)
            .put("messages", messages)
        if (systemPrompt.isNotBlank()) {
            bodyJson.put("system", systemPrompt)
        }

        val request = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException(extractError(resp.code, raw))
            val obj = JSONObject(raw)
            val contentArr = obj.optJSONArray("content") ?: return ""
            return buildString {
                for (i in 0 until contentArr.length()) {
                    val block = contentArr.optJSONObject(i)
                    if (block?.optString("type") == "text") {
                        append(block.optString("text"))
                    }
                }
            }
        }
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        prompt: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        imageBase64: String?,
        imageMimeType: String
    ): String {
        val contents = JSONArray()
        history.forEach { msg ->
            if (msg.role == MessageRole.USER || msg.role == MessageRole.ASSISTANT) {
                contents.put(
                    JSONObject()
                        .put("role", if (msg.role == MessageRole.USER) "user" else "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
                )
            }
        }

        val userParts = JSONArray().put(JSONObject().put("text", prompt))
        if (!imageBase64.isNullOrBlank()) {
            userParts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", imageMimeType)
                        .put("data", imageBase64)
                )
            )
        }
        contents.put(JSONObject().put("role", "user").put("parts", userParts))

        val bodyJson = JSONObject().put("contents", contents)
        if (systemPrompt.isNotBlank()) {
            bodyJson.put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/${Uri.encode(model)}:generateContent"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException(extractError(resp.code, raw))
            val obj = JSONObject(raw)
            val parts = obj.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts") ?: return ""
            return buildString {
                for (i in 0 until parts.length()) {
                    append(parts.optJSONObject(i)?.optString("text").orEmpty())
                }
            }
        }
    }

    /**
     * Calls the managed Google Antigravity Agent via the Gemini Interactions API (v1beta).
     * Starts with background=true and polls until completion or timeout.
     */
    private suspend fun callAntigravityAgent(
        apiKey: String,
        model: String,
        prompt: String,
        imageBase64: String?,
        imageMimeType: String
    ): String {
        val inputValue: Any = if (!imageBase64.isNullOrBlank()) {
            JSONArray()
                .put(JSONObject().put("type", "text").put("text", prompt))
                .put(
                    JSONObject()
                        .put("type", "image")
                        .put("data", imageBase64)
                        .put("mime_type", imageMimeType)
                )
        } else {
            prompt
        }

        val bodyJson = JSONObject()
            .put("agent", ANTIGRAVITY_AGENT_ID)
            .put("input", inputValue)
            .put("environment", "remote")
            .put("background", true)
            .put(
                "agent_config",
                JSONObject()
                    .put("type", "antigravity")
                    .put("model", model.ifBlank { "gemini-4-hydrogen" })
            )

        val createReq = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/interactions")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(jsonMedia))
            .build()

        var obj = client.newCall(createReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException(extractError(resp.code, raw))
            JSONObject(raw)
        }

        val interactionId = obj.optString("id")
        var status = obj.optString("status")
        var attempts = 0
        while ((status == "in_progress" || status == "queued" || status == "running") &&
            interactionId.isNotBlank() && attempts < 30
        ) {
            delay(3000)
            attempts++
            val pollReq = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/interactions/${Uri.encode(interactionId)}")
                .addHeader("x-goog-api-key", apiKey)
                .get()
                .build()
            obj = client.newCall(pollReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException(extractError(resp.code, raw))
                JSONObject(raw)
            }
            status = obj.optString("status")
        }

        val outputText = obj.optString("output_text")
        if (outputText.isNotBlank()) return outputText

        val outputs = obj.optJSONArray("outputs")
        if (outputs != null) {
            val joined = buildString {
                for (i in 0 until outputs.length()) {
                    val item = outputs.optJSONObject(i)
                    val txt = item?.optString("text").orEmpty()
                    if (txt.isNotBlank()) append(txt).append("\n")
                }
            }.trim()
            if (joined.isNotBlank()) return joined
        }

        return if (status == "in_progress" || status == "running") {
            "Antigravity agent task is still running in its cloud sandbox (ID: $interactionId). Check back shortly."
        } else {
            "Antigravity finished with status: ${status.ifBlank { "unknown" }} (ID: $interactionId)."
        }
    }

    // ---- Antigravity Remote Cron Triggers ----

    suspend fun createAntigravityTrigger(
        apiKey: String,
        displayName: String,
        cronExpression: String,
        timeZone: String,
        prompt: String,
        model: String
    ): Result<AntigravityTriggerInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val bodyJson = JSONObject()
                .put("schedule", cronExpression.trim())
                .put("time_zone", timeZone.ifBlank { "UTC" })
                .put("display_name", displayName.trim())
                .put(
                    "interaction",
                    JSONObject()
                        .put("agent", ANTIGRAVITY_AGENT_ID)
                        .put("input", prompt.trim())
                        .put("environment", "remote")
                        .put(
                            "agent_config",
                            JSONObject()
                                .put("type", "antigravity")
                                .put("model", model.ifBlank { "gemini-4-hydrogen" })
                        )
                )
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/triggers")
                .addHeader("x-goog-api-key", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException(extractError(resp.code, raw))
                val o = JSONObject(raw)
                AntigravityTriggerInfo(
                    id = o.optString("id"),
                    displayName = o.optString("display_name", displayName),
                    schedule = o.optString("schedule", cronExpression),
                    status = o.optString("status", "active"),
                    nextRunTime = o.optString("next_run_time", "")
                )
            }
        }
    }

    suspend fun listAntigravityTriggers(apiKey: String): Result<List<AntigravityTriggerInfo>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/triggers")
                    .addHeader("x-goog-api-key", apiKey)
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IllegalStateException(extractError(resp.code, raw))
                    val arr = JSONObject(raw).optJSONArray("triggers") ?: JSONArray()
                    buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            add(
                                AntigravityTriggerInfo(
                                    id = o.optString("id"),
                                    displayName = o.optString("display_name", "Trigger"),
                                    schedule = o.optString("schedule"),
                                    status = o.optString("status", "active"),
                                    nextRunTime = o.optString("next_run_time", "")
                                )
                            )
                        }
                    }
                }
            }
        }

    suspend fun deleteAntigravityTrigger(apiKey: String, triggerId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/triggers/${Uri.encode(triggerId)}")
                    .addHeader("x-goog-api-key", apiKey)
                    .delete()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException(extractError(resp.code, resp.body?.string().orEmpty()))
                    }
                }
            }
        }

    // ---- Live Model Discovery ----

    suspend fun fetchModels(
        provider: AiProvider,
        apiKey: String,
        customBaseUrl: String = ""
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = when (provider) {
                AiProvider.CHATGPT -> Request.Builder()
                    .url("https://api.openai.com/v1/models")
                    .addHeader("Authorization", "Bearer $apiKey")
                    .get().build()

                AiProvider.CLAUDE -> Request.Builder()
                    .url("https://api.anthropic.com/v1/models")
                    .addHeader("x-api-key", apiKey)
                    .addHeader("anthropic-version", "2023-06-01")
                    .get().build()

                AiProvider.GEMINI, AiProvider.ANTIGRAVITY -> Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models")
                    .addHeader("x-goog-api-key", apiKey)
                    .get().build()

                else -> {
                    val base = customBaseUrl.trimEnd('/')
                    Request.Builder()
                        .url("$base/models")
                        .apply { if (apiKey.isNotBlank()) addHeader("Authorization", "Bearer $apiKey") }
                        .get().build()
                }
            }
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException(extractError(resp.code, raw))
                val obj = JSONObject(raw)
                val list = mutableListOf<String>()
                if (provider == AiProvider.GEMINI || provider == AiProvider.ANTIGRAVITY) {
                    val arr = obj.optJSONArray("models") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val name = arr.optJSONObject(i)?.optString("name").orEmpty()
                            .removePrefix("models/")
                        if (name.contains("gemini", ignoreCase = true) && !name.contains("embedding", ignoreCase = true)) {
                            list += name
                        }
                    }
                } else {
                    val arr = obj.optJSONArray("data") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val id = arr.optJSONObject(i)?.optString("id").orEmpty()
                        if (id.isNotBlank()) list += id
                    }
                }
                list.distinct().sorted().take(60)
            }
        }
    }

    // ---- Optional Official Sign in with ChatGPT PKCE Helpers (user-supplied client ID only) ----

    fun createChatGptPkceAuthUrl(clientId: String): Triple<String, String, String> {
        val verifierBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val verifier = Base64.encodeToString(verifierBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val challengeBytes = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(challengeBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val stateBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val state = Base64.encodeToString(stateBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

        val uri = Uri.parse("https://auth.openai.com/oauth/authorize").buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", clientId.trim())
            .appendQueryParameter("redirect_uri", CHATGPT_REDIRECT_URI)
            .appendQueryParameter("scope", "openid profile email chatgpt.tokens.use")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .build()
        return Triple(uri.toString(), verifier, state)
    }

    suspend fun exchangeChatGptAuthCode(
        clientId: String,
        code: String,
        verifier: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val form = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("client_id", clientId.trim())
                .add("code", code)
                .add("redirect_uri", CHATGPT_REDIRECT_URI)
                .add("code_verifier", verifier)
                .build()
            val req = Request.Builder()
                .url("https://auth.openai.com/oauth/token")
                .post(form)
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException(extractError(resp.code, raw))
                JSONObject(raw).optString("access_token").also {
                    if (it.isBlank()) throw IllegalStateException("Token response did not contain access_token.")
                }
            }
        }
    }

    private fun extractError(code: Int, raw: String): String {
        val parsed = runCatching {
            val o = JSONObject(raw)
            o.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: o.optString("message").takeIf { it.isNotBlank() }
                ?: o.optString("error").takeIf { it.isNotBlank() }
        }.getOrNull()
        return "HTTP $code: ${parsed ?: raw.take(220).ifBlank { "Unknown error" }}"
    }

    companion object {
        const val ANTIGRAVITY_AGENT_ID = "antigravity-preview-09-2026"
        const val CHATGPT_REDIRECT_URI = "jarvispad6://oauth/openai"
    }
}
