package com.jarvis.pad6.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.viewinterop.AndroidView
import com.jarvis.pad6.JarvisContainer
import com.jarvis.pad6.ai.PortalAuthLauncher
import com.jarvis.pad6.model.AiProvider
import com.jarvis.pad6.model.VoiceState
import com.jarvis.pad6.model.WorkspaceMode
import com.jarvis.pad6.ui.components.ArcReactorOrb
import com.jarvis.pad6.ui.theme.JarvisColors
import org.json.JSONObject

/**
 * Retains live embedded WebView sessions across layout switches (Single ↔ Split 2× ↔ Council 4×)
 * so chats, scroll positions, and logins stay alive in memory with zero reload.
 *
 * Security & policy hygiene:
 * - Never spoofs User-Agent or extracts/steals cookies or OAuth tokens.
 * - Redirects Google OAuth flows (which Google blocks in embedded WebViews with disallowed_useragent)
 *   into a partial-height Chrome Custom Tab overlay sheet right over JARVIS.
 * - Injects prompts only when the user taps Send in JARVIS's unified composer bar.
 */
class AiWebViewPool(
    private val context: Context,
    private val onProgress: (AiProvider, Int) -> Unit,
    private val onGoogleSignInIntercepted: (AiProvider, String) -> Unit
) {
    private val views = mutableMapOf<AiProvider, WebView>()

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreate(provider: AiProvider): WebView {
        views[provider]?.let { return it }

        val webView = WebView(context).apply {
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.setSupportMultipleWindows(false)
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

            setBackgroundColor(android.graphics.Color.parseColor("#070B12"))

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return false
                    if (isGoogleOAuthUrl(uri)) {
                        onGoogleSignInIntercepted(provider, uri.toString())
                        return true
                    }
                    return false
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    runCatching { CookieManager.getInstance().flush() }
                    onProgress(provider, 100)
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    onProgress(provider, newProgress)
                }
            }

            loadUrl(provider.webUrl)
        }
        views[provider] = webView
        return webView
    }

    fun reload(provider: AiProvider) {
        views[provider]?.reload()
    }

    fun goBack(provider: AiProvider) {
        views[provider]?.let { if (it.canGoBack()) it.goBack() }
    }

    fun injectPrompt(provider: AiProvider, prompt: String, onStatus: (String) -> Unit) {
        val wv = views[provider] ?: return
        val quoted = JSONObject.quote(prompt)
        val js = """
            (function() {
              const text = $quoted;
              const selectors = [
                '#prompt-textarea',
                'textarea[data-id="root"]',
                'rich-textarea div[contenteditable="true"]',
                'div.ProseMirror[contenteditable="true"]',
                'div[contenteditable="true"][role="textbox"]',
                'textarea'
              ];
              let el = null;
              for (const s of selectors) {
                const candidate = document.querySelector(s);
                if (candidate && candidate.offsetParent !== null) {
                  el = candidate;
                  break;
                }
              }
              if (!el) return 'NO_INPUT';
              el.focus();
              if (el.tagName === 'TEXTAREA' || el.tagName === 'INPUT') {
                const proto = el.tagName === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
                const setter = Object.getOwnPropertyDescriptor(proto, 'value')?.set;
                if (setter) setter.call(el, text); else el.value = text;
                el.dispatchEvent(new Event('input', { bubbles: true }));
                el.dispatchEvent(new Event('change', { bubbles: true }));
              } else {
                try {
                  document.execCommand('selectAll', false, null);
                  document.execCommand('insertText', false, text);
                } catch (e) {
                  el.innerText = text;
                }
                el.dispatchEvent(new InputEvent('input', { bubbles: true, inputType: 'insertText', data: text }));
              }
              setTimeout(() => {
                const btnSelectors = [
                  'button[data-testid="send-button"]',
                  'button[aria-label*="Send" i]',
                  'button[aria-label*="Submit" i]',
                  'button[type="submit"]'
                ];
                for (const bs of btnSelectors) {
                  const btn = document.querySelector(bs);
                  if (btn && !btn.disabled && btn.offsetParent !== null) {
                    btn.click();
                    break;
                  }
                }
              }, 220);
              return 'OK';
            })();
        """.trimIndent()

        wv.evaluateJavascript(js) { result ->
            if (result != null && result.contains("OK")) {
                onStatus("SENT")
            } else {
                onStatus("COPIED")
            }
        }
    }

    fun destroyAll() {
        runCatching { CookieManager.getInstance().flush() }
        views.values.forEach { wv ->
            runCatching {
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.stopLoading()
                wv.destroy()
            }
        }
        views.clear()
    }

    private fun isGoogleOAuthUrl(uri: Uri): Boolean {
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path?.lowercase().orEmpty()
        if (host == "accounts.google.com" &&
            (path.contains("/o/oauth2") || path.contains("/v3/signin") ||
                path.contains("/servicelogin") || path.contains("/signin/oauth") ||
                path.contains("/accountchooser"))
        ) {
            return true
        }
        return false
    }
}

@Composable
fun UnifiedWorkspaceScreen(
    container: JarvisContainer,
    onPickImage: () -> Unit,
    onRequestMicAndListen: () -> Unit,
    onNavigateToConnections: () -> Unit
) {
    val context = LocalContext.current
    val mode by container.workspaceMode.collectAsState()
    val singleProvider by container.workspaceSingleProvider.collectAsState()
    val splitLeft by container.splitLeftProvider.collectAsState()
    val splitRight by container.splitRightProvider.collectAsState()
    val voiceState by container.voiceState.collectAsState()
    val dispatchEvent by container.dispatchPromptEvent.collectAsState()

    val progressMap = remember { mutableStateMapOf<AiProvider, Int>() }
    var googleOverlayNotice by remember { mutableStateOf<AiProvider?>(null) }
    var composerText by remember { mutableStateOf("") }
    var reloadTick by remember { mutableIntStateOf(0) }

    val pool = remember {
        AiWebViewPool(
            context = context,
            onProgress = { p, prog -> progressMap[p] = prog },
            onGoogleSignInIntercepted = { p, url ->
                googleOverlayNotice = p
                PortalAuthLauncher.openSignInOverlaySheet(context, url)
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose { pool.destroyAll() }
    }

    // Receive prompt dispatches from composer, voice wake loop, or floating HUD bubble
    LaunchedEffect(dispatchEvent?.id) {
        val ev = dispatchEvent ?: return@LaunchedEffect
        ev.targets.forEach { target ->
            pool.injectPrompt(target, ev.prompt) { status ->
                if (status == "COPIED") {
                    android.widget.Toast.makeText(
                        context,
                        "Copied for ${target.shortName} — sign in or tap paste",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
        container.consumeDispatchEvent()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 1. Sleek Top Switcher Bar (Single AI tabs + Split 2x + Council 4x + JARVIS Log)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = JarvisColors.Surface,
            border = BorderStroke(1.dp, JarvisColors.Border)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArcReactorOrb(
                    voiceState = voiceState,
                    activeProvider = if (mode == WorkspaceMode.COUNCIL_4X) AiProvider.COUNCIL else singleProvider,
                    size = 34.dp,
                    onClick = onRequestMicAndListen
                )
                Spacer(Modifier.width(6.dp))

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AiProvider.coreProviders.forEach { p ->
                        val active = (mode == WorkspaceMode.SINGLE && singleProvider == p)
                        FilterChip(
                            selected = active,
                            onClick = { container.setWorkspaceSingleProvider(p) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(p.accentColor)
                                )
                            },
                            label = {
                                Text(p.shortName, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = p.accentColor.copy(alpha = 0.22f),
                                selectedLabelColor = p.accentColor,
                                containerColor = JarvisColors.SurfaceElevated,
                                labelColor = JarvisColors.TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = active,
                                borderColor = JarvisColors.Border,
                                selectedBorderColor = p.accentColor
                            )
                        )
                    }

                    // Layout Switchers
                    FilterChip(
                        selected = mode == WorkspaceMode.SPLIT_2X,
                        onClick = { container.setWorkspaceMode(WorkspaceMode.SPLIT_2X) },
                        leadingIcon = { Icon(Icons.Rounded.ViewColumn, null, modifier = Modifier.size(14.dp)) },
                        label = { Text("Split 2×", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = JarvisColors.Cyan.copy(alpha = 0.2f),
                            selectedLabelColor = JarvisColors.Cyan,
                            containerColor = JarvisColors.SurfaceElevated,
                            labelColor = JarvisColors.TextSecondary
                        )
                    )
                    FilterChip(
                        selected = mode == WorkspaceMode.COUNCIL_4X,
                        onClick = { container.setWorkspaceMode(WorkspaceMode.COUNCIL_4X) },
                        leadingIcon = { Icon(Icons.Rounded.GridView, null, modifier = Modifier.size(14.dp)) },
                        label = { Text("Council 4×", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = JarvisColors.Gold.copy(alpha = 0.2f),
                            selectedLabelColor = JarvisColors.Gold,
                            containerColor = JarvisColors.SurfaceElevated,
                            labelColor = JarvisColors.TextSecondary
                        )
                    )
                    FilterChip(
                        selected = mode == WorkspaceMode.NATIVE_LOG,
                        onClick = { container.setWorkspaceMode(WorkspaceMode.NATIVE_LOG) },
                        leadingIcon = { Icon(Icons.Rounded.History, null, modifier = Modifier.size(14.dp)) },
                        label = { Text("JARVIS Log", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = JarvisColors.Violet.copy(alpha = 0.2f),
                            selectedLabelColor = JarvisColors.Violet,
                            containerColor = JarvisColors.SurfaceElevated,
                            labelColor = JarvisColors.TextSecondary
                        )
                    )
                }
            }
        }

        // Subtle, honest Google OAuth banner if user tapped "Continue with Google"
        if (googleOverlayNotice != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF0E2235),
                border = BorderStroke(1.dp, JarvisColors.Blue.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Security, null, tint = JarvisColors.CyanSoft, modifier = Modifier.size(15.dp))
                    Text(
                        "Google blocks embedded WebView logins for security — opened an in-app Chrome sheet over JARVIS. ChatGPT & Claude email/magic-link sign-in work right inside each pane.",
                        color = JarvisColors.TextSecondary,
                        fontSize = 10.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "Dismiss",
                        color = JarvisColors.Cyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { googleOverlayNotice = null }
                    )
                }
            }
        }

        // 2. Main Live Multi-AI Surface
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (mode) {
                WorkspaceMode.SINGLE -> {
                    LiveAiPane(
                        provider = singleProvider,
                        pool = pool,
                        progress = progressMap[singleProvider] ?: 100,
                        showSelector = false,
                        onSwapProvider = { container.setWorkspaceSingleProvider(it) },
                        onExpand = null,
                        onGoogleSheet = {
                            PortalAuthLauncher.openSignInOverlaySheet(context, singleProvider.webUrl)
                        },
                        reloadKey = reloadTick,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                WorkspaceMode.SPLIT_2X -> {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val sideBySide = maxWidth >= 600.dp
                        if (sideBySide) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LiveAiPane(
                                    provider = splitLeft,
                                    pool = pool,
                                    progress = progressMap[splitLeft] ?: 100,
                                    showSelector = true,
                                    onSwapProvider = { container.setSplitLeftProvider(it) },
                                    onExpand = { container.setWorkspaceSingleProvider(splitLeft) },
                                    onGoogleSheet = { PortalAuthLauncher.openSignInOverlaySheet(context, splitLeft.webUrl) },
                                    reloadKey = reloadTick,
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                                LiveAiPane(
                                    provider = splitRight,
                                    pool = pool,
                                    progress = progressMap[splitRight] ?: 100,
                                    showSelector = true,
                                    onSwapProvider = { container.setSplitRightProvider(it) },
                                    onExpand = { container.setWorkspaceSingleProvider(splitRight) },
                                    onGoogleSheet = { PortalAuthLauncher.openSignInOverlaySheet(context, splitRight.webUrl) },
                                    reloadKey = reloadTick,
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LiveAiPane(
                                    provider = splitLeft,
                                    pool = pool,
                                    progress = progressMap[splitLeft] ?: 100,
                                    showSelector = true,
                                    onSwapProvider = { container.setSplitLeftProvider(it) },
                                    onExpand = { container.setWorkspaceSingleProvider(splitLeft) },
                                    onGoogleSheet = { PortalAuthLauncher.openSignInOverlaySheet(context, splitLeft.webUrl) },
                                    reloadKey = reloadTick,
                                    modifier = Modifier.weight(1f).fillMaxWidth()
                                )
                                LiveAiPane(
                                    provider = splitRight,
                                    pool = pool,
                                    progress = progressMap[splitRight] ?: 100,
                                    showSelector = true,
                                    onSwapProvider = { container.setSplitRightProvider(it) },
                                    onExpand = { container.setWorkspaceSingleProvider(splitRight) },
                                    onGoogleSheet = { PortalAuthLauncher.openSignInOverlaySheet(context, splitRight.webUrl) },
                                    reloadKey = reloadTick,
                                    modifier = Modifier.weight(1f).fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                WorkspaceMode.COUNCIL_4X -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LiveAiPane(
                                provider = AiProvider.CHATGPT,
                                pool = pool,
                                progress = progressMap[AiProvider.CHATGPT] ?: 100,
                                showSelector = false,
                                onSwapProvider = {},
                                onExpand = { container.setWorkspaceSingleProvider(AiProvider.CHATGPT) },
                                onGoogleSheet = { PortalAuthLauncher.openSignInOverlaySheet(context, AiProvider.CHATGPT.webUrl) },
                                reloadKey = reloadTick,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                            LiveAiPane(
                                provider = AiProvider.CLAUDE,
                                pool = pool,
                                progress = progressMap[AiProvider.CLAUDE] ?: 100,
                                showSelector = false,
                                onSwapProvider = {},
                                onExpand = { container.setWorkspaceSingleProvider(AiProvider.CLAUDE) },
                                onGoogleSheet = { PortalAuthLauncher.openSignInOverlaySheet(context, AiProvider.CLAUDE.webUrl) },
                                reloadKey = reloadTick,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                        Row(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LiveAiPane(
                                provider = AiProvider.GEMINI,
                                pool = pool,
                                progress = progressMap[AiProvider.GEMINI] ?: 100,
                                showSelector = false,
                                onSwapProvider = {},
                                onExpand = { container.setWorkspaceSingleProvider(AiProvider.GEMINI) },
                                onGoogleSheet = { PortalAuthLauncher.openSignInOverlaySheet(context, AiProvider.GEMINI.webUrl) },
                                reloadKey = reloadTick,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                            LiveAiPane(
                                provider = AiProvider.ANTIGRAVITY,
                                pool = pool,
                                progress = progressMap[AiProvider.ANTIGRAVITY] ?: 100,
                                showSelector = false,
                                onSwapProvider = {},
                                onExpand = { container.setWorkspaceSingleProvider(AiProvider.ANTIGRAVITY) },
                                onGoogleSheet = { PortalAuthLauncher.openSignInOverlaySheet(context, AiProvider.ANTIGRAVITY.webUrl) },
                                reloadKey = reloadTick,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    }
                }

                WorkspaceMode.NATIVE_LOG -> {
                    CommandDeckScreen(
                        container = container,
                        onPickImage = onPickImage,
                        onRequestMicAndListen = onRequestMicAndListen,
                        onNavigateToConnections = onNavigateToConnections
                    )
                }
            }
        }

        // 3. Unified Broadcast Composer Bar (shown in Single, Split 2x, and Council 4x)
        if (mode != WorkspaceMode.NATIVE_LOG) {
            val targetBadge = when (mode) {
                WorkspaceMode.SINGLE -> "→ ${singleProvider.shortName}"
                WorkspaceMode.SPLIT_2X -> "→ ${splitLeft.shortName} + ${splitRight.shortName}"
                WorkspaceMode.COUNCIL_4X -> "→ All 4 AIs"
                else -> ""
            }
            val targetColor = when (mode) {
                WorkspaceMode.SINGLE -> singleProvider.accentColor
                WorkspaceMode.SPLIT_2X -> JarvisColors.Cyan
                WorkspaceMode.COUNCIL_4X -> JarvisColors.Gold
                else -> JarvisColors.Cyan
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = JarvisColors.Surface,
                border = BorderStroke(1.dp, targetColor.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = targetColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            targetBadge,
                            color = targetColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    OutlinedTextField(
                        value = composerText,
                        onValueChange = { composerText = it },
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        placeholder = {
                            Text(
                                "Ask here or say \"switch to Claude\" / \"split mode\" / \"council 4x\"...",
                                fontSize = 12.sp,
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
                    IconButton(
                        onClick = {
                            val clip = PortalAuthLauncher.readClipboard(context)
                            if (clip.isNotBlank()) composerText = if (composerText.isBlank()) clip else "$composerText $clip"
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, "Paste", tint = JarvisColors.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onRequestMicAndListen,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Mic,
                            "Speak",
                            tint = if (voiceState == VoiceState.LISTENING) JarvisColors.Emerald else JarvisColors.Cyan,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Button(
                        onClick = {
                            val msg = composerText.trim()
                            if (msg.isNotBlank()) {
                                container.processUserInput(msg, fromVoice = false)
                                composerText = ""
                            }
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(38.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = targetColor)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Send,
                            "Broadcast Send",
                            tint = Color(0xFF05131B),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveAiPane(
    provider: AiProvider,
    pool: AiWebViewPool,
    progress: Int,
    showSelector: Boolean,
    onSwapProvider: (AiProvider) -> Unit,
    onExpand: (() -> Unit)?,
    onGoogleSheet: () -> Unit,
    reloadKey: Int,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = JarvisColors.Surface,
        border = BorderStroke(1.dp, provider.accentColor.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Pane Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(JarvisColors.SurfaceElevated)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(provider.accentColor)
                )
                Spacer(Modifier.width(6.dp))

                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = if (showSelector) Modifier.clickable { menuOpen = true } else Modifier
                    ) {
                        Text(
                            provider.displayName,
                            color = provider.accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (showSelector) {
                            Icon(Icons.Rounded.ExpandMore, null, tint = JarvisColors.TextSecondary, modifier = Modifier.size(14.dp))
                        }
                    }
                    if (showSelector) {
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            modifier = Modifier.background(JarvisColors.SurfaceElevated)
                        ) {
                            AiProvider.coreProviders.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text(p.displayName, color = p.accentColor, fontSize = 12.sp) },
                                    onClick = { onSwapProvider(p); menuOpen = false }
                                )
                            }
                        }
                    }
                }

                if (!provider.supportsEmbeddedLogin) {
                    Text(
                        "Google Sheet",
                        color = JarvisColors.CyanSoft,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(JarvisColors.Blue.copy(alpha = 0.18f))
                            .clickable { onGoogleSheet() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }

                IconButton(onClick = { pool.goBack(provider) }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = JarvisColors.TextMuted, modifier = Modifier.size(14.dp))
                }
                IconButton(onClick = { pool.reload(provider) }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Rounded.Refresh, "Reload", tint = JarvisColors.TextMuted, modifier = Modifier.size(14.dp))
                }
                if (onExpand != null) {
                    IconButton(onClick = onExpand, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Rounded.OpenInFull, "Expand", tint = JarvisColors.CyanSoft, modifier = Modifier.size(14.dp))
                    }
                }
            }

            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = provider.accentColor,
                    trackColor = JarvisColors.Background
                )
            }

            // Keep-alive WebView container that cleanly detaches/reattaches on layout switches
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        val wv = pool.getOrCreate(provider)
                        (wv.parent as? ViewGroup)?.removeView(wv)
                        addView(
                            wv,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                },
                update = { containerFrame ->
                    // Ensure the correct provider's live WebView is mounted when swapping slots
                    val targetWv = pool.getOrCreate(provider)
                    if (containerFrame.childCount == 0 || containerFrame.getChildAt(0) !== targetWv) {
                        containerFrame.removeAllViews()
                        (targetWv.parent as? ViewGroup)?.removeView(targetWv)
                        containerFrame.addView(
                            targetWv,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                }
            )
        }
    }
}
