package com.jarvis.pad6.data

import android.content.Context
import com.jarvis.pad6.model.AiProvider
import com.jarvis.pad6.model.ConnectionMode
import com.jarvis.pad6.model.OpenTargetPreference
import org.json.JSONArray

class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("jarvis_settings", Context.MODE_PRIVATE)

    var activeProvider: AiProvider
        get() = AiProvider.fromId(prefs.getString("active_provider", AiProvider.AUTO.id))
        set(value) {
            prefs.edit().putString("active_provider", value.id).apply()
        }

    var workspaceModeName: String
        get() = prefs.getString("workspace_mode", "SINGLE") ?: "SINGLE"
        set(value) = prefs.edit().putString("workspace_mode", value).apply()

    var workspaceSingleProvider: AiProvider
        get() = AiProvider.fromId(prefs.getString("ws_single", AiProvider.CHATGPT.id))
            .takeIf { it in AiProvider.coreProviders } ?: AiProvider.CHATGPT
        set(value) = prefs.edit().putString("ws_single", value.id).apply()

    var splitLeftProvider: AiProvider
        get() = AiProvider.fromId(prefs.getString("ws_split_left", AiProvider.CHATGPT.id))
            .takeIf { it in AiProvider.coreProviders } ?: AiProvider.CHATGPT
        set(value) = prefs.edit().putString("ws_split_left", value.id).apply()

    var splitRightProvider: AiProvider
        get() = AiProvider.fromId(prefs.getString("ws_split_right", AiProvider.CLAUDE.id))
            .takeIf { it in AiProvider.coreProviders } ?: AiProvider.CLAUDE
        set(value) = prefs.edit().putString("ws_split_right", value.id).apply()

    var userName: String
        get() = prefs.getString("user_name", "Commander") ?: "Commander"
        set(value) = prefs.edit().putString("user_name", value.trim().ifBlank { "Commander" }).apply()

    var wakePhrase: String
        get() = prefs.getString("wake_phrase", "hey jarvis") ?: "hey jarvis"
        set(value) = prefs.edit().putString("wake_phrase", value.trim().lowercase().ifBlank { "hey jarvis" }).apply()

    var alwaysOnEnabled: Boolean
        get() = prefs.getBoolean("always_on_enabled", false)
        set(value) = prefs.edit().putBoolean("always_on_enabled", value).apply()

    var continuousVoiceEnabled: Boolean
        get() = prefs.getBoolean("continuous_voice_enabled", false)
        set(value) = prefs.edit().putBoolean("continuous_voice_enabled", value).apply()

    var floatingHudEnabled: Boolean
        get() = prefs.getBoolean("floating_hud_enabled", false)
        set(value) = prefs.edit().putBoolean("floating_hud_enabled", value).apply()

    var startOnBoot: Boolean
        get() = prefs.getBoolean("start_on_boot", true)
        set(value) = prefs.edit().putBoolean("start_on_boot", value).apply()

    var autoSpeakReplies: Boolean
        get() = prefs.getBoolean("auto_speak_replies", true)
        set(value) = prefs.edit().putBoolean("auto_speak_replies", value).apply()

    var ttsRate: Float
        get() = prefs.getFloat("tts_rate", 1.05f)
        set(value) = prefs.edit().putFloat("tts_rate", value.coerceIn(0.6f, 1.8f)).apply()

    var ttsPitch: Float
        get() = prefs.getFloat("tts_pitch", 0.96f)
        set(value) = prefs.edit().putFloat("tts_pitch", value.coerceIn(0.6f, 1.5f)).apply()

    var includeMemoriesInPrompts: Boolean
        get() = prefs.getBoolean("include_memories", true)
        set(value) = prefs.edit().putBoolean("include_memories", value).apply()

    var customBaseUrl: String
        get() = prefs.getString("custom_base_url", "https://openrouter.ai/api/v1") ?: "https://openrouter.ai/api/v1"
        set(value) = prefs.edit().putString("custom_base_url", value.trim().trimEnd('/')).apply()

    var customModelId: String
        get() = prefs.getString("custom_model_id", "openai/gpt-6.2-sol") ?: "openai/gpt-6.2-sol"
        set(value) = prefs.edit().putString("custom_model_id", value.trim()).apply()

    var hyperOsLockedInRecents: Boolean
        get() = prefs.getBoolean("hyperos_locked_recents", false)
        set(value) = prefs.edit().putBoolean("hyperos_locked_recents", value).apply()

    var hyperOsNoRestrictions: Boolean
        get() = prefs.getBoolean("hyperos_no_restrictions", false)
        set(value) = prefs.edit().putBoolean("hyperos_no_restrictions", value).apply()

    var hyperOsAutostartEnabled: Boolean
        get() = prefs.getBoolean("hyperos_autostart", false)
        set(value) = prefs.edit().putBoolean("hyperos_autostart", value).apply()

    fun getConnectionMode(provider: AiProvider): ConnectionMode {
        val raw = prefs.getString("mode_${provider.id}", ConnectionMode.SIGN_IN_PORTAL.name)
        return runCatching { ConnectionMode.valueOf(raw ?: ConnectionMode.SIGN_IN_PORTAL.name) }
            .getOrDefault(ConnectionMode.SIGN_IN_PORTAL)
    }

    fun setConnectionMode(provider: AiProvider, mode: ConnectionMode) {
        prefs.edit().putString("mode_${provider.id}", mode.name).apply()
    }

    fun getSelectedModel(provider: AiProvider): String =
        prefs.getString("model_${provider.id}", provider.defaultModel) ?: provider.defaultModel

    fun setSelectedModel(provider: AiProvider, model: String) {
        val cleaned = model.trim()
        if (cleaned.isNotEmpty()) {
            prefs.edit().putString("model_${provider.id}", cleaned).apply()
        }
    }

    fun getOpenTarget(provider: AiProvider, hasNativeApp: Boolean): OpenTargetPreference {
        val fallback = when {
            !provider.supportsEmbeddedLogin -> OpenTargetPreference.CUSTOM_TAB
            hasNativeApp -> OpenTargetPreference.NATIVE_APP
            else -> OpenTargetPreference.CUSTOM_TAB
        }
        val raw = prefs.getString("target_${provider.id}", fallback.name)
        return runCatching { OpenTargetPreference.valueOf(raw ?: fallback.name) }
            .getOrDefault(fallback)
    }

    fun setOpenTarget(provider: AiProvider, target: OpenTargetPreference) {
        prefs.edit().putString("target_${provider.id}", target.name).apply()
    }

    fun isSignInMarked(provider: AiProvider): Boolean =
        prefs.getBoolean("signed_in_${provider.id}", false)

    fun setSignInMarked(provider: AiProvider, signedIn: Boolean) {
        prefs.edit().putBoolean("signed_in_${provider.id}", signedIn).apply()
    }

    fun getFetchedModels(provider: AiProvider): List<String> {
        val raw = prefs.getString("models_cache_${provider.id}", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) add(arr.getString(i))
            }
        }.getOrDefault(emptyList())
    }

    fun setFetchedModels(provider: AiProvider, models: List<String>) {
        val arr = JSONArray()
        models.distinct().take(60).forEach { arr.put(it) }
        prefs.edit().putString("models_cache_${provider.id}", arr.toString()).apply()
    }
}
