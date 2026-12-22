package com.jarvis.pad6.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.pad6.JarvisContainer
import com.jarvis.pad6.ai.PortalAuthLauncher
import com.jarvis.pad6.model.AiProvider
import com.jarvis.pad6.model.ConnectionMode
import com.jarvis.pad6.model.OpenTargetPreference
import com.jarvis.pad6.ui.theme.JarvisColors

@Composable
fun ConnectionsScreen(
    container: JarvisContainer,
    onRequestPermissions: () -> Unit,
    onRequestOverlayPermission: () -> Unit
) {
    val context = LocalContext.current
    val statuses by container.providerStatuses.collectAsState()

    var expandPowerMode by remember { mutableStateOf(false) }
    var openAiKeyInput by remember { mutableStateOf("") }
    var claudeKeyInput by remember { mutableStateOf("") }
    var geminiKeyInput by remember { mutableStateOf("") }
    var customBaseUrl by remember { mutableStateOf(container.settings.customBaseUrl) }
    var customModelId by remember { mutableStateOf(container.settings.customModelId) }
    var customToken by remember { mutableStateOf("") }
    var chatGptClientId by remember { mutableStateOf("") }

    var userName by remember { mutableStateOf(container.settings.userName) }
    var wakePhrase by remember { mutableStateOf(container.settings.wakePhrase) }
    var autoSpeak by remember { mutableStateOf(container.settings.autoSpeakReplies) }
    var includeMem by remember { mutableStateOf(container.settings.includeMemoriesInPrompts) }
    var ttsRate by remember { mutableFloatStateOf(container.settings.ttsRate) }
    var ttsPitch by remember { mutableFloatStateOf(container.settings.ttsPitch) }

    var lockedInRecents by remember { mutableStateOf(container.settings.hyperOsLockedInRecents) }
    var noRestrictions by remember { mutableStateOf(container.settings.hyperOsNoRestrictions) }
    var autostartOk by remember { mutableStateOf(container.settings.hyperOsAutostartEnabled) }

    val pm = remember { context.getSystemService(PowerManager::class.java) }
    val ignoringBattery = pm?.isIgnoringBatteryOptimizations(context.packageName) == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. One-Tap Sign-In Connections (NO API KEY NEEDED!)
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = JarvisColors.Surface),
            border = BorderStroke(1.dp, JarvisColors.BorderGlow)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "SIGN IN WITH YOUR AI ACCOUNTS (NO API KEY NEEDED)",
                    color = JarvisColors.Cyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    letterSpacing = 1.sp
                )
                Text(
                    "Tap Sign In below to authenticate safely via official Chrome Custom Tabs or installed Android apps. Zero API keys required to start!",
                    color = JarvisColors.TextSecondary,
                    fontSize = 12.sp
                )

                AiProvider.coreProviders.forEach { provider ->
                    val st = statuses[provider]
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = JarvisColors.SurfaceElevated,
                        border = BorderStroke(1.dp, provider.accentColor.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(provider.displayName, color = provider.accentColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        "${st?.statusBadge ?: "Ready"} • Model: ${st?.selectedModel ?: provider.defaultModel}",
                                        color = JarvisColors.TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                if (st?.isSignInMarked == true || st?.canCallLiveApi == true) {
                                    Icon(Icons.Rounded.CheckCircle, null, tint = JarvisColors.Emerald, modifier = Modifier.size(20.dp))
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        container.markProviderSignedIn(provider, true)
                                        container.openInPortal(provider)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = provider.accentColor),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Icon(Icons.Rounded.Login, null, modifier = Modifier.size(15.dp), tint = Color.White)
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        when (provider) {
                                            AiProvider.GEMINI -> "Open & Sign in (Gemini)"
                                            AiProvider.CLAUDE -> "Sign in with Claude Pro"
                                            AiProvider.CHATGPT -> "Sign in with ChatGPT"
                                            AiProvider.ANTIGRAVITY -> "Open & Sign in (Antigravity)"
                                            else -> "Sign In"
                                        },
                                        color = Color.White,
                                        fontSize = 12.sp
                                    )
                                }
                                if (!provider.supportsEmbeddedLogin) {
                                    OutlinedButton(
                                        onClick = {
                                            PortalAuthLauncher.openSignInOverlaySheet(context, provider.webUrl)
                                            container.markProviderSignedIn(provider, true)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("Google Sheet", fontSize = 11.sp)
                                    }
                                }
                                if (st?.isSignInMarked == true) {
                                    OutlinedButton(
                                        onClick = { container.markProviderSignedIn(provider, false) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("Reset", fontSize = 11.sp)
                                    }
                                }
                            }

                            // Preferred launch target for Portal handoff
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val targets = if (provider.supportsEmbeddedLogin) {
                                    OpenTargetPreference.entries
                                } else {
                                    listOf(OpenTargetPreference.CUSTOM_TAB, OpenTargetPreference.NATIVE_APP)
                                        .filter { it != OpenTargetPreference.NATIVE_APP || st?.isNativeAppInstalled == true }
                                }
                                targets.forEach { t ->
                                    FilterChip(
                                        selected = st?.openTarget == t,
                                        onClick = { container.setOpenTarget(provider, t) },
                                        label = { Text(t.label, fontSize = 10.sp) }
                                    )
                                }
                            }

                            // Per-provider quick model switcher
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val models = st?.customModels?.take(4) ?: provider.curatedModels.take(4)
                                models.forEach { m ->
                                    FilterChip(
                                        selected = st?.selectedModel == m,
                                        onClick = { container.setProviderModel(provider, m) },
                                        label = { Text(m, fontSize = 10.sp) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Account Safety & TOS Transparency Notice
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0E2235),
                    border = BorderStroke(1.dp, JarvisColors.Blue.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Rounded.Security, null, tint = JarvisColors.CyanSoft, modifier = Modifier.size(18.dp))
                        Text(
                            "Account Safety Guarantee: JARVIS never scrapes cookies, spoofs client IDs, or routes consumer ChatGPT / Claude Pro / Google AI Pro OAuth tokens through unofficial proxies (which can get accounts suspended). Sign-In buttons use official Chrome Custom Tabs & apps. For fully automated background 4-AI Council synthesis & cron agents, use optional Power Mode below.",
                            color = JarvisColors.TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        // 2. Expandable Power Mode (Optional API Keys, Free Tier Links, Custom Endpoints, PKCE OAuth)
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = JarvisColors.Surface),
            border = BorderStroke(1.dp, JarvisColors.Border)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { expandPowerMode = !expandPowerMode },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Key, null, tint = JarvisColors.Gold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Power Mode (Optional API Keys & Live Council)", color = JarvisColors.Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Encrypted on-device with Android Keystore AES-256-GCM", color = JarvisColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                    Icon(if (expandPowerMode) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = JarvisColors.TextSecondary)
                }

                if (expandPowerMode) {
                    ApiKeyRow(
                        label = "Gemini & Antigravity API Key (Free tier + Pro/Ultra credits)",
                        hasKey = statuses[AiProvider.GEMINI]?.hasApiKey == true,
                        value = geminiKeyInput,
                        onValueChange = { geminiKeyInput = it },
                        onSave = { container.saveApiKey(AiProvider.GEMINI, geminiKeyInput); geminiKeyInput = "" },
                        onFetchModels = { container.refreshRemoteModels(AiProvider.GEMINI) },
                        onGetKey = { PortalAuthLauncher.openSignInCustomTab(context, AiProvider.GEMINI.apiSignupUrl) }
                    )
                    ApiKeyRow(
                        label = "OpenAI ChatGPT API Key",
                        hasKey = statuses[AiProvider.CHATGPT]?.hasApiKey == true,
                        value = openAiKeyInput,
                        onValueChange = { openAiKeyInput = it },
                        onSave = { container.saveApiKey(AiProvider.CHATGPT, openAiKeyInput); openAiKeyInput = "" },
                        onFetchModels = { container.refreshRemoteModels(AiProvider.CHATGPT) },
                        onGetKey = { PortalAuthLauncher.openSignInCustomTab(context, AiProvider.CHATGPT.apiSignupUrl) }
                    )
                    ApiKeyRow(
                        label = "Anthropic Claude API Key",
                        hasKey = statuses[AiProvider.CLAUDE]?.hasApiKey == true,
                        value = claudeKeyInput,
                        onValueChange = { claudeKeyInput = it },
                        onSave = { container.saveApiKey(AiProvider.CLAUDE, claudeKeyInput); claudeKeyInput = "" },
                        onFetchModels = { container.refreshRemoteModels(AiProvider.CLAUDE) },
                        onGetKey = { PortalAuthLauncher.openSignInCustomTab(context, AiProvider.CLAUDE.apiSignupUrl) }
                    )

                    // Optional official Sign in with ChatGPT PKCE (user-supplied oaiapp_ client ID)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = JarvisColors.SurfaceElevated
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Optional: Official Sign in with ChatGPT PKCE", color = JarvisColors.Emerald, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("If you hold an OpenAI oaiapp_ Client ID, enter it below for OAuth redirect (jarvispad6://oauth/openai).", color = JarvisColors.TextMuted, fontSize = 10.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = chatGptClientId,
                                    onValueChange = { chatGptClientId = it },
                                    placeholder = { Text("oaiapp_...") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        if (chatGptClientId.isNotBlank()) container.saveChatGptOAuthClientId(chatGptClientId)
                                        container.startOfficialChatGptOAuth()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Emerald)
                                ) {
                                    Text("Authorize", fontSize = 11.sp, color = Color.White)
                                }
                            }
                        }
                    }

                    // Custom OpenAI-Compatible Endpoint (OpenRouter, Ollama, LM Studio)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = JarvisColors.SurfaceElevated
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Custom Endpoint (OpenRouter / Local Ollama / LM Studio)", color = JarvisColors.CyanSoft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            OutlinedTextField(value = customBaseUrl, onValueChange = { customBaseUrl = it }, label = { Text("Base URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = customModelId, onValueChange = { customModelId = it }, label = { Text("Model ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(
                                value = customToken,
                                onValueChange = { customToken = it },
                                label = { Text("Bearer Token (optional for local Ollama)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    container.saveCustomEndpoint(customBaseUrl, customModelId, customToken)
                                    customToken = ""
                                }) { Text("Save Endpoint", fontSize = 12.sp) }
                                OutlinedButton(onClick = {
                                    container.setProviderMode(AiProvider.CHATGPT, ConnectionMode.CUSTOM_ENDPOINT)
                                }) { Text("Use for ChatGPT", fontSize = 11.sp) }
                            }
                        }
                    }
                }
            }
        }

        // 3. Xiaomi Pad 6 HyperOS Keep-Alive Wizard
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = JarvisColors.Surface),
            border = BorderStroke(1.dp, JarvisColors.Border)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "XIAOMI PAD 6 • HYPEROS KEEP-ALIVE WIZARD",
                    color = JarvisColors.Cyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    letterSpacing = 1.sp
                )
                Text(
                    "HyperOS aggressively closes background assistants. Complete these steps once so JARVIS stays truly always-on:",
                    color = JarvisColors.TextSecondary,
                    fontSize = 12.sp
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onRequestPermissions, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Mic, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Mic & Notif", fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onRequestOverlayPermission, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Layers, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Overlay HUD", fontSize = 11.sp)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.BatterySaver, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (ignoringBattery) "Battery Unlim ✓" else "Unlimit Battery", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { container.deviceActions.openAutostartSettings() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("HyperOS Autostart", fontSize = 11.sp)
                    }
                }

                ChecklistRow("1. Enable Autostart in HyperOS Security → Permissions", autostartOk) {
                    autostartOk = it; container.settings.hyperOsAutostartEnabled = it
                }
                ChecklistRow("2. Set App Battery Saver → No restrictions", noRestrictions) {
                    noRestrictions = it; container.settings.hyperOsNoRestrictions = it
                    if (it) container.deviceActions.openHyperOsBatterySettings()
                }
                ChecklistRow("3. Lock JARVIS in Recents (long-press card → Padlock icon)", lockedInRecents) {
                    lockedInRecents = it; container.settings.hyperOsLockedInRecents = it
                }
            }
        }

        // 4. Voice, TTS & Persona Settings
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = JarvisColors.Surface),
            border = BorderStroke(1.dp, JarvisColors.Border)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("VOICE, TTS & PERSONA", color = JarvisColors.CyanSoft, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.sp)
                OutlinedTextField(
                    value = userName,
                    onValueChange = { userName = it; container.settings.userName = it },
                    label = { Text("Your Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = wakePhrase,
                    onValueChange = { wakePhrase = it; container.settings.wakePhrase = it },
                    label = { Text("Wake Phrase") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Speak replies aloud automatically", color = JarvisColors.TextPrimary, fontSize = 13.sp)
                    Switch(checked = autoSpeak, onCheckedChange = { autoSpeak = it; container.settings.autoSpeakReplies = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Attach pinned memories to prompts", color = JarvisColors.TextPrimary, fontSize = 13.sp)
                    Switch(checked = includeMem, onCheckedChange = { includeMem = it; container.settings.includeMemoriesInPrompts = it })
                }
                Text("Speech Rate: ${"%.2f".format(ttsRate)}x", color = JarvisColors.TextSecondary, fontSize = 12.sp)
                Slider(value = ttsRate, onValueChange = { ttsRate = it; container.settings.ttsRate = it }, valueRange = 0.7f..1.6f)
                Text("Speech Pitch: ${"%.2f".format(ttsPitch)}", color = JarvisColors.TextSecondary, fontSize = 12.sp)
                Slider(value = ttsPitch, onValueChange = { ttsPitch = it; container.settings.ttsPitch = it }, valueRange = 0.7f..1.3f)
                Button(
                    onClick = { container.speak("Hello $userName. JARVIS systems are online and standing by on your Xiaomi Pad 6.") },
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Cyan)
                ) {
                    Icon(Icons.Rounded.VolumeUp, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Test JARVIS Voice")
                }
            }
        }
    }
}

@Composable
private fun ApiKeyRow(
    label: String,
    hasKey: Boolean,
    value: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onFetchModels: () -> Unit,
    onGetKey: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = JarvisColors.SurfaceElevated
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, color = JarvisColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text(
                    if (hasKey) "SAVED ✓" else "NOT SET",
                    color = if (hasKey) JarvisColors.Emerald else JarvisColors.TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text(if (hasKey) "Enter new key to replace..." else "Paste optional API key...") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = onSave, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)) {
                    Text("Save", fontSize = 11.sp)
                }
                OutlinedButton(onClick = onFetchModels, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Fetch Models", fontSize = 11.sp)
                }
                OutlinedButton(onClick = onGetKey, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)) {
                    Text("Get Key / Credits", fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun ChecklistRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, color = JarvisColors.TextSecondary, fontSize = 12.sp)
    }
}
