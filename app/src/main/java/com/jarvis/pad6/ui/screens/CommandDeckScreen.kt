package com.jarvis.pad6.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.pad6.JarvisContainer
import com.jarvis.pad6.ai.PortalAuthLauncher
import com.jarvis.pad6.model.AiProvider
import com.jarvis.pad6.model.ChatMessage
import com.jarvis.pad6.model.MessageRole
import com.jarvis.pad6.model.ProviderStatusSnapshot
import com.jarvis.pad6.model.VoiceState
import com.jarvis.pad6.ui.components.ArcReactorOrb
import com.jarvis.pad6.ui.theme.JarvisColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CommandDeckScreen(
    container: JarvisContainer,
    onPickImage: () -> Unit,
    onRequestMicAndListen: () -> Unit,
    onNavigateToConnections: () -> Unit
) {
    val messages by container.messages.collectAsState()
    val activeProvider by container.activeProvider.collectAsState()
    val statuses by container.providerStatuses.collectAsState()
    val voiceState by container.voiceState.collectAsState()
    val isBusy by container.isBusy.collectAsState()
    val isServiceRunning by container.isServiceRunning.collectAsState()

    var inputText by remember { mutableStateOf("") }
    var showPasteBackDialogFor by remember { mutableStateOf<AiProvider?>(null) }
    var pasteBackText by remember { mutableStateOf("") }
    val context = LocalContext.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideTablet = maxWidth >= 760.dp

        if (isWideTablet) {
            Row(modifier = Modifier.fillMaxSize().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                // Left Telemetry & Arc Reactor Column (ideal for Xiaomi Pad 6 11" landscape)
                Surface(
                    modifier = Modifier.width(308.dp).fillMaxHeight(),
                    shape = RoundedCornerShape(22.dp),
                    color = JarvisColors.Surface,
                    border = BorderStroke(1.dp, JarvisColors.Border)
                ) {
                    TelemetrySidebar(
                        activeProvider = activeProvider,
                        statuses = statuses,
                        voiceState = voiceState,
                        isServiceRunning = isServiceRunning,
                        onSelectProvider = { container.setActiveProvider(it) },
                        onSelectModel = { p, m -> container.setProviderModel(p, m) },
                        onMicTap = onRequestMicAndListen,
                        onStopSpeak = { container.stopSpeaking() },
                        onQuickPrompt = { container.processUserInput(it) },
                        onOpenConnections = onNavigateToConnections
                    )
                }

                // Right Command Chat Stream
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    ChatPane(
                        messages = messages,
                        activeProvider = activeProvider,
                        statuses = statuses,
                        isBusy = isBusy,
                        inputText = inputText,
                        onInputChange = { inputText = it },
                        onSend = {
                            if (inputText.isNotBlank()) {
                                container.processUserInput(inputText)
                                inputText = ""
                            }
                        },
                        onMicTap = onRequestMicAndListen,
                        onPickImage = onPickImage,
                        onPasteClipboard = {
                            val clip = PortalAuthLauncher.readClipboard(context)
                            if (clip.isNotBlank()) inputText = if (inputText.isBlank()) clip else "$inputText\n$clip"
                        },
                        onSpeak = { container.speak(it) },
                        onCopy = { PortalAuthLauncher.copyToClipboard(context, "JARVIS", it) },
                        onOpenPortal = { p, prompt -> container.openInPortal(p, prompt) },
                        onOpenPasteBack = { p ->
                            pasteBackText = PortalAuthLauncher.readClipboard(context)
                            showPasteBackDialogFor = p
                        },
                        onSelectProvider = { container.setActiveProvider(it) },
                        onClearChat = { container.clearChat() },
                        showCompactHeader = false
                    )
                }
            }
        } else {
            // Compact portrait / split-screen / floating window mode
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp)) {
                ChatPane(
                    messages = messages,
                    activeProvider = activeProvider,
                    statuses = statuses,
                    isBusy = isBusy,
                    inputText = inputText,
                    onInputChange = { inputText = it },
                    onSend = {
                        if (inputText.isNotBlank()) {
                            container.processUserInput(inputText)
                            inputText = ""
                        }
                    },
                    onMicTap = onRequestMicAndListen,
                    onPickImage = onPickImage,
                    onPasteClipboard = {
                        val clip = PortalAuthLauncher.readClipboard(context)
                        if (clip.isNotBlank()) inputText = if (inputText.isBlank()) clip else "$inputText\n$clip"
                    },
                    onSpeak = { container.speak(it) },
                    onCopy = { PortalAuthLauncher.copyToClipboard(context, "JARVIS", it) },
                    onOpenPortal = { p, prompt -> container.openInPortal(p, prompt) },
                    onOpenPasteBack = { p ->
                        pasteBackText = PortalAuthLauncher.readClipboard(context)
                        showPasteBackDialogFor = p
                    },
                    onSelectProvider = { container.setActiveProvider(it) },
                    onClearChat = { container.clearChat() },
                    showCompactHeader = true,
                    voiceState = voiceState
                )
            }
        }
    }

    showPasteBackDialogFor?.let { provider ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showPasteBackDialogFor = null },
            containerColor = JarvisColors.SurfaceElevated,
            title = {
                Text("Save ${provider.shortName} Reply", color = JarvisColors.TextPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste the response you copied from ${provider.displayName} to keep it in JARVIS history and speak it aloud:",
                        color = JarvisColors.TextSecondary,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = pasteBackText,
                        onValueChange = { pasteBackText = it },
                        modifier = Modifier.fillMaxWidth().height(140.dp),
                        placeholder = { Text("Paste AI response here...") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        container.savePortalReply(provider, pasteBackText)
                        showPasteBackDialogFor = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = provider.accentColor)
                ) {
                    Text("Save Reply", color = Color.White)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showPasteBackDialogFor = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun TelemetrySidebar(
    activeProvider: AiProvider,
    statuses: Map<AiProvider, ProviderStatusSnapshot>,
    voiceState: VoiceState,
    isServiceRunning: Boolean,
    onSelectProvider: (AiProvider) -> Unit,
    onSelectModel: (AiProvider, String) -> Unit,
    onMicTap: () -> Unit,
    onStopSpeak: () -> Unit,
    onQuickPrompt: (String) -> Unit,
    onOpenConnections: () -> Unit
) {
    var modelMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "JARVIS PAD 6",
                    color = JarvisColors.Cyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 1.6.sp
                )
                Text(
                    if (isServiceRunning) "ALWAYS-ON ACTIVE" else "READY • TAP TO WAKE",
                    color = if (isServiceRunning) JarvisColors.Emerald else JarvisColors.TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
            }
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (isServiceRunning) JarvisColors.Emerald else JarvisColors.TextMuted)
            )
        }

        Spacer(Modifier.height(10.dp))

        ArcReactorOrb(
            voiceState = voiceState,
            activeProvider = activeProvider,
            size = 158.dp,
            onClick = if (voiceState == VoiceState.SPEAKING) onStopSpeak else onMicTap
        )

        Text(
            voiceState.label,
            color = if (voiceState == VoiceState.IDLE) activeProvider.accentColor else JarvisColors.Cyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp
        )

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onMicTap,
                colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Cyan),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.Mic, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Speak", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            if (voiceState == VoiceState.SPEAKING) {
                OutlinedButton(
                    onClick = onStopSpeak,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Mute", fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Active AI & Model Switcher Dropdown
        val snapshot = statuses[activeProvider]
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                "ACTIVE BRAIN & MODEL",
                color = JarvisColors.TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(6.dp))
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { modelMenuExpanded = true },
                    shape = RoundedCornerShape(14.dp),
                    color = JarvisColors.SurfaceElevated,
                    border = BorderStroke(1.dp, activeProvider.accentColor.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                activeProvider.displayName,
                                color = activeProvider.accentColor,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                snapshot?.selectedModel ?: activeProvider.defaultModel,
                                color = JarvisColors.TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(Icons.Rounded.ExpandMore, null, tint = JarvisColors.TextSecondary)
                    }
                }
                DropdownMenu(
                    expanded = modelMenuExpanded,
                    onDismissRequest = { modelMenuExpanded = false },
                    modifier = Modifier.background(JarvisColors.SurfaceElevated)
                ) {
                    DropdownMenuItem(
                        text = { Text("JARVIS Auto Router", color = JarvisColors.Cyan) },
                        onClick = { onSelectProvider(AiProvider.AUTO); modelMenuExpanded = false }
                    )
                    DropdownMenuItem(
                        text = { Text("All-AI Council (All 4)", color = JarvisColors.Gold) },
                        onClick = { onSelectProvider(AiProvider.COUNCIL); modelMenuExpanded = false }
                    )
                    AiProvider.coreProviders.forEach { p ->
                        val models = statuses[p]?.customModels?.ifEmpty { p.curatedModels } ?: p.curatedModels
                        models.take(4).forEach { m ->
                            DropdownMenuItem(
                                text = {
                                    Text("${p.shortName} • $m", color = p.accentColor, fontSize = 12.sp)
                                },
                                onClick = {
                                    onSelectProvider(p)
                                    onSelectModel(p, m)
                                    modelMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // 4 Connected AI Live Status Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "CONNECTED AI ARRAY",
                color = JarvisColors.TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Text(
                "Manage",
                color = JarvisColors.Cyan,
                fontSize = 11.sp,
                modifier = Modifier.clickable { onOpenConnections() }
            )
        }
        Spacer(Modifier.height(6.dp))
        AiProvider.coreProviders.forEach { p ->
            val st = statuses[p]
            val selected = activeProvider == p
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clickable { onSelectProvider(p) },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) p.accentColor.copy(alpha = 0.14f) else JarvisColors.SurfaceElevated,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) p.accentColor else JarvisColors.Border
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(8.dp).clip(CircleShape).background(p.accentColor)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(p.shortName, color = JarvisColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text(
                            st?.statusBadge ?: "Ready to Sign In",
                            color = if (st?.canCallLiveApi == true) JarvisColors.Emerald else JarvisColors.TextMuted,
                            fontSize = 10.sp
                        )
                    }
                    Text(
                        if (st?.canCallLiveApi == true) "LIVE" else "PORTAL",
                        color = if (st?.canCallLiveApi == true) JarvisColors.Emerald else JarvisColors.CyanSoft,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Text(
            "QUICK COMMANDS",
            color = JarvisColors.TextMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        listOf(
            "Device status",
            "Switch to Claude",
            "Switch to ChatGPT",
            "Council mode",
            "Set a 5 minute timer"
        ).forEach { cmd ->
            AssistChip(
                onClick = { onQuickPrompt(cmd) },
                label = { Text(cmd, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = JarvisColors.SurfaceElevated,
                    labelColor = JarvisColors.TextSecondary
                ),
                border = BorderStroke(1.dp, JarvisColors.Border)
            )
        }
    }
}

@Composable
private fun ChatPane(
    messages: List<ChatMessage>,
    activeProvider: AiProvider,
    statuses: Map<AiProvider, ProviderStatusSnapshot>,
    isBusy: Boolean,
    inputText: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onMicTap: () -> Unit,
    onPickImage: () -> Unit,
    onPasteClipboard: () -> Unit,
    onSpeak: (String) -> Unit,
    onCopy: (String) -> Unit,
    onOpenPortal: (AiProvider, String?) -> Unit,
    onOpenPasteBack: (AiProvider) -> Unit,
    onSelectProvider: (AiProvider) -> Unit,
    onClearChat: () -> Unit,
    showCompactHeader: Boolean,
    voiceState: VoiceState = VoiceState.IDLE
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top mode selector strip
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = JarvisColors.Surface,
            border = BorderStroke(1.dp, JarvisColors.Border)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showCompactHeader) {
                    ArcReactorOrb(
                        voiceState = voiceState,
                        activeProvider = activeProvider,
                        size = 40.dp,
                        onClick = onMicTap
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AiProvider.selectableModes.forEach { mode ->
                        val selected = activeProvider == mode
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectProvider(mode) },
                            label = { Text(mode.shortName, fontSize = 12.sp, fontWeight = FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = mode.accentColor.copy(alpha = 0.22f),
                                selectedLabelColor = mode.accentColor,
                                containerColor = JarvisColors.SurfaceElevated,
                                labelColor = JarvisColors.TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = JarvisColors.Border,
                                selectedBorderColor = mode.accentColor
                            )
                        )
                    }
                }
                IconButton(onClick = onClearChat) {
                    Icon(
                        Icons.Rounded.DeleteSweep,
                        contentDescription = "Clear chat",
                        tint = JarvisColors.TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Message List
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            items(messages, key = { "${it.id}_${it.timestamp}" }) { msg ->
                MessageBubble(
                    msg = msg,
                    onSpeak = onSpeak,
                    onCopy = onCopy,
                    onOpenPortal = onOpenPortal,
                    onOpenPasteBack = onOpenPasteBack
                )
            }
            if (isBusy) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = JarvisColors.SurfaceElevated,
                        border = BorderStroke(1.dp, activeProvider.accentColor.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                null,
                                tint = activeProvider.accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "${activeProvider.shortName} is reasoning...",
                                color = JarvisColors.TextSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }

        // Composer Bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = JarvisColors.Surface,
            border = BorderStroke(1.dp, JarvisColors.BorderGlow)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPickImage) {
                    Icon(Icons.Rounded.Image, "Attach image", tint = JarvisColors.TextSecondary)
                }
                IconButton(onClick = onPasteClipboard) {
                    Icon(Icons.Rounded.ContentPaste, "Paste clipboard", tint = JarvisColors.TextSecondary)
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    modifier = Modifier.weight(1f),
                    maxLines = 4,
                    placeholder = {
                        val modelLabel = statuses[activeProvider]?.selectedModel ?: activeProvider.shortName
                        Text(
                            "Message or say \"switch to Claude\" ($modelLabel)...",
                            fontSize = 13.sp,
                            color = JarvisColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = JarvisColors.TextPrimary,
                        unfocusedTextColor = JarvisColors.TextPrimary
                    )
                )
                IconButton(onClick = onMicTap) {
                    Icon(Icons.Rounded.Mic, "Voice input", tint = JarvisColors.Cyan)
                }
                Button(
                    onClick = onSend,
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(42.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Cyan)
                ) {
                    Icon(Icons.Rounded.Send, "Send", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(
    msg: ChatMessage,
    onSpeak: (String) -> Unit,
    onCopy: (String) -> Unit,
    onOpenPortal: (AiProvider, String?) -> Unit,
    onOpenPasteBack: (AiProvider) -> Unit
) {
    val isUser = msg.role == MessageRole.USER
    val provider = AiProvider.fromId(msg.providerId)
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    var expandCouncil by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Card(
            modifier = Modifier.widthIn(max = 680.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) Color(0xFF0E3244) else JarvisColors.SurfaceElevated
            ),
            border = BorderStroke(
                1.dp,
                if (isUser) JarvisColors.Cyan.copy(alpha = 0.45f) else provider.accentColor.copy(alpha = 0.35f)
            )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isUser) JarvisColors.Cyan else provider.accentColor)
                    )
                    Text(
                        if (isUser) "YOU" else provider.displayName.uppercase(),
                        color = if (isUser) JarvisColors.Cyan else provider.accentColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    if (msg.model.isNotBlank() && !isUser) {
                        Text(msg.model, color = JarvisColors.TextMuted, fontSize = 10.sp)
                    }
                    if (msg.latencyMs > 0L) {
                        Text("${msg.latencyMs}ms", color = JarvisColors.TextMuted, fontSize = 10.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(timeFmt.format(Date(msg.timestamp)), color = JarvisColors.TextMuted, fontSize = 10.sp)
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    msg.content,
                    color = JarvisColors.TextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )

                // Zero-Key Sign-In Portal Handoff Actions
                if (msg.isPortalHandoff) {
                    Spacer(Modifier.height(10.dp))
                    val targets = if (provider == AiProvider.COUNCIL) {
                        AiProvider.coreProviders
                    } else {
                        listOf(provider)
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        targets.forEach { target ->
                            Button(
                                onClick = { onOpenPortal(target, msg.handoffPrompt.ifBlank { msg.content }) },
                                colors = ButtonDefaults.buttonColors(containerColor = target.accentColor),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(14.dp), tint = Color.White)
                                Spacer(Modifier.width(5.dp))
                                Text("Open ${target.shortName}", fontSize = 11.sp, color = Color.White)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onCopy(msg.handoffPrompt) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy Prompt", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { onOpenPasteBack(if (provider == AiProvider.COUNCIL) AiProvider.CHATGPT else provider) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste Reply Back", fontSize = 11.sp)
                        }
                    }
                }

                // Expandable individual responses for live All-AI Council
                if (msg.councilEntries.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(JarvisColors.Surface)
                            .clickable { expandCouncil = !expandCouncil }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "View ${msg.councilEntries.size} individual AI answers",
                            color = JarvisColors.Gold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Icon(
                            if (expandCouncil) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            null,
                            tint = JarvisColors.Gold
                        )
                    }
                    if (expandCouncil) {
                        Spacer(Modifier.height(6.dp))
                        msg.councilEntries.forEach { entry ->
                            val ep = AiProvider.fromId(entry.providerId)
                            Surface(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                shape = RoundedCornerShape(10.dp),
                                color = JarvisColors.Surface,
                                border = BorderStroke(1.dp, ep.accentColor.copy(alpha = 0.4f))
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        "${ep.displayName} • ${entry.model} (${entry.latencyMs}ms)",
                                        color = ep.accentColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(entry.content, color = JarvisColors.TextSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // Utility row for assistant messages
                if (!isUser) {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = { onSpeak(msg.content) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.VolumeUp, "Speak", tint = JarvisColors.TextMuted, modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = { onCopy(msg.content) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, "Copy", tint = JarvisColors.TextMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}
