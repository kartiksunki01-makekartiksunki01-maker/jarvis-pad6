package com.jarvis.pad6.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.jarvis.pad6.JarvisContainer
import com.jarvis.pad6.ai.PortalAuthLauncher
import com.jarvis.pad6.model.AiProvider
import com.jarvis.pad6.ui.theme.JarvisColors

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PortalHubScreen(container: JarvisContainer) {
    val selected by container.portalTarget.collectAsState()
    val statuses by container.providerStatuses.collectAsState()
    val lastPrompt by container.lastPortalPrompt.collectAsState()
    val context = LocalContext.current

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var useEmbeddedView by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header + AI Selector Tabs
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = JarvisColors.Surface,
            border = BorderStroke(1.dp, JarvisColors.Border)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "NO-API-KEY AI PORTAL",
                            color = JarvisColors.Cyan,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            letterSpacing = 1.2.sp
                        )
                        Text(
                            "Sign in directly with your official Google Gemini, Claude Pro, ChatGPT & Antigravity accounts.",
                            color = JarvisColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    if (lastPrompt.isNotBlank()) {
                        OutlinedButton(
                            onClick = { PortalAuthLauncher.copyToClipboard(context, "JARVIS Prompt", lastPrompt) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Copy Last Prompt", fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiProvider.coreProviders.forEach { p ->
                        val active = selected == p
                        FilterChip(
                            selected = active,
                            onClick = { container.setPortalTabProvider(p) },
                            label = { Text(p.shortName, fontSize = 12.sp) },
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
                }
            }
        }

        val st = statuses[selected]

        if (useEmbeddedView && selected.supportsEmbeddedLogin) {
            // Optional Embedded Tablet Portal View for ChatGPT / Claude
            Surface(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = JarvisColors.Surface,
                border = BorderStroke(1.dp, selected.accentColor.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${selected.displayName} • Split Portal",
                            color = selected.accentColor,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                        Row {
                            IconButton(onClick = { webViewRef?.reload() }) {
                                Icon(Icons.Rounded.Refresh, "Reload", tint = JarvisColors.TextSecondary)
                            }
                            OutlinedButton(
                                onClick = { PortalAuthLauncher.openSignInCustomTab(context, selected.webUrl) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Open in Chrome Tab", fontSize = 11.sp)
                            }
                            Spacer(Modifier.width(6.dp))
                            OutlinedButton(
                                onClick = { useEmbeddedView = false },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Cards View", fontSize = 11.sp)
                            }
                        }
                    }
                    AndroidView(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                webViewClient = WebViewClient()
                                webChromeClient = WebChromeClient()
                                loadUrl(selected.webUrl)
                                webViewRef = this
                            }
                        },
                        update = { view ->
                            if (view.url?.startsWith(selected.webUrl) != true) {
                                view.loadUrl(selected.webUrl)
                            }
                        }
                    )
                }
            }
        } else {
            // Safe Sign-In & Official Session Launch Cards (works cleanly for ALL 4 including Google OAuth!)
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AiProvider.coreProviders.forEach { p ->
                    val pst = statuses[p]
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = JarvisColors.Surface),
                        border = BorderStroke(
                            if (selected == p) 1.5.dp else 1.dp,
                            if (selected == p) p.accentColor else JarvisColors.Border
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        p.displayName,
                                        color = p.accentColor,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                    Text(p.tagline, color = JarvisColors.TextSecondary, fontSize = 12.sp)
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (pst?.isSignInMarked == true || pst?.canCallLiveApi == true) {
                                        JarvisColors.Emerald.copy(alpha = 0.16f)
                                    } else {
                                        JarvisColors.SurfaceElevated
                                    }
                                ) {
                                    Text(
                                        pst?.statusBadge ?: "Ready",
                                        color = if (pst?.isSignInMarked == true || pst?.canCallLiveApi == true) {
                                            JarvisColors.Emerald
                                        } else {
                                            JarvisColors.TextMuted
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        PortalAuthLauncher.openSignInCustomTab(context, p.webUrl)
                                        container.markProviderSignedIn(p, true)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accentColor)
                                ) {
                                    Icon(Icons.Rounded.Login, null, modifier = Modifier.size(16.dp), tint = Color.White)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sign in with ${p.shortName}", color = Color.White, fontSize = 12.sp)
                                }

                                if (pst?.isNativeAppInstalled == true) {
                                    OutlinedButton(
                                        onClick = {
                                            PortalAuthLauncher.launchNativeApp(
                                                context,
                                                p,
                                                lastPrompt.takeIf { it.isNotBlank() }
                                            )
                                        }
                                    ) {
                                        Icon(Icons.Rounded.PhoneAndroid, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Open App", fontSize = 12.sp)
                                    }
                                }

                                if (p.supportsEmbeddedLogin) {
                                    OutlinedButton(
                                        onClick = {
                                            container.setPortalTabProvider(p)
                                            useEmbeddedView = true
                                        }
                                    ) {
                                        Icon(Icons.Rounded.OpenInBrowser, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Dock Inside", fontSize = 12.sp)
                                    }
                                }
                            }

                            if (!p.supportsEmbeddedLogin) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.Security,
                                        null,
                                        tint = JarvisColors.CyanSoft,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "Uses Chrome Custom Tab for official Google OAuth sign-in (safe & prevents embedded-browser blocks).",
                                        color = JarvisColors.TextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
