package com.jarvis.pad6

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.jarvis.pad6.service.JarvisTileService
import com.jarvis.pad6.ui.screens.AlwaysOnScreen
import com.jarvis.pad6.ui.screens.CommandDeckScreen
import com.jarvis.pad6.ui.screens.ConnectionsScreen
import com.jarvis.pad6.ui.screens.MemoryActionsScreen
import com.jarvis.pad6.ui.screens.PortalHubScreen
import com.jarvis.pad6.ui.screens.UnifiedWorkspaceScreen
import com.jarvis.pad6.ui.theme.JarvisColors
import com.jarvis.pad6.ui.theme.JarvisTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private data class NavTab(val label: String, val icon: ImageVector)

class MainActivity : ComponentActivity() {

    private val container get() = (applicationContext as JarvisApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            JarvisTheme {
                JarvisRootShell(container = container, activity = this)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        intent.data?.let { uri ->
            if (uri.scheme == "jarvispad6" && uri.host == "oauth") {
                container.handleOAuthRedirect(uri)
            }
        }
        if (intent.getBooleanExtra(JarvisTileService.EXTRA_TRIGGER_LISTEN, false)) {
            container.triggerVoiceListenNow()
        }
    }
}

@Composable
private fun JarvisRootShell(container: JarvisContainer, activity: ComponentActivity) {
    val tabs = remember {
        listOf(
            NavTab("Workspace", Icons.Rounded.Hub),
            NavTab("JARVIS Log", Icons.Rounded.AutoAwesome),
            NavTab("Always-On", Icons.Rounded.Bolt),
            NavTab("Memory", Icons.Rounded.Memory),
            NavTab("Connect", Icons.Rounded.Settings)
        )
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    val navEvent by container.navigateTabEvent.collectAsState()
    val banner by container.statusBanner.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(navEvent) {
        navEvent?.let {
            selectedTab = it.coerceIn(0, tabs.lastIndex)
            container.consumeTabEvent()
        }
    }

    LaunchedEffect(banner) {
        banner?.let {
            snackbarHostState.showSnackbar(it)
            container.clearBanner()
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true) {
            container.triggerVoiceListenNow()
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            CoroutineScope(Dispatchers.IO).launch {
                val bytes = runCatching {
                    activity.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
                val mime = activity.contentResolver.getType(uri) ?: "image/jpeg"
                val b64 = bytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
                activity.runOnUiThread {
                    container.processUserInput(
                        rawText = "Analyze this image from my Xiaomi Pad 6.",
                        imageBase64 = b64,
                        imageMimeType = mime
                    )
                }
            }
        }
    }

    fun requestCorePermissions() {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permLauncher.launch(perms.toTypedArray())
    }

    fun requestMicAndListen() {
        val granted = ContextCompat.checkSelfPermission(
            activity,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) container.triggerVoiceListenNow() else requestCorePermissions()
    }

    fun openOverlayPermission() {
        runCatching {
            activity.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${activity.packageName}")
                )
            )
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().background(JarvisColors.Background).safeDrawingPadding(),
        containerColor = JarvisColors.Background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            val useRail = maxWidth >= 700.dp

            val content: @Composable () -> Unit = {
                when (selectedTab) {
                    0 -> UnifiedWorkspaceScreen(
                        container = container,
                        onPickImage = { imagePicker.launch("image/*") },
                        onRequestMicAndListen = { requestMicAndListen() },
                        onNavigateToConnections = { selectedTab = 4 }
                    )
                    1 -> CommandDeckScreen(
                        container = container,
                        onPickImage = { imagePicker.launch("image/*") },
                        onRequestMicAndListen = { requestMicAndListen() },
                        onNavigateToConnections = { selectedTab = 4 }
                    )
                    2 -> AlwaysOnScreen(
                        container = container,
                        onRequestOverlayPermission = { openOverlayPermission() },
                        onRequestMicPermission = { requestCorePermissions() }
                    )
                    3 -> MemoryActionsScreen(container = container)
                    4 -> ConnectionsScreen(
                        container = container,
                        onRequestPermissions = { requestCorePermissions() },
                        onRequestOverlayPermission = { openOverlayPermission() }
                    )
                }
            }

            if (useRail) {
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = JarvisColors.Surface,
                        header = {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
                            ) {
                                Text("J", color = JarvisColors.Cyan, fontSize = 22.sp, fontWeight = FontWeight.Black)
                                Text("PAD 6", color = JarvisColors.TextMuted, fontSize = 9.sp, letterSpacing = 1.sp)
                            }
                        }
                    ) {
                        Spacer(Modifier.height(8.dp))
                        tabs.forEachIndexed { idx, tab ->
                            NavigationRailItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = { Icon(tab.icon, tab.label, modifier = Modifier.size(22.dp)) },
                                label = { Text(tab.label, fontSize = 10.sp) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = JarvisColors.Cyan,
                                    selectedTextColor = JarvisColors.Cyan,
                                    indicatorColor = JarvisColors.Cyan.copy(alpha = 0.14f),
                                    unselectedIconColor = JarvisColors.TextMuted,
                                    unselectedTextColor = JarvisColors.TextMuted
                                )
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        content()
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f)) {
                        content()
                    }
                    NavigationBar(containerColor = JarvisColors.Surface) {
                        tabs.forEachIndexed { idx, tab ->
                            NavigationBarItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = { Icon(tab.icon, tab.label, modifier = Modifier.size(21.dp)) },
                                label = { Text(tab.label, fontSize = 10.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = JarvisColors.Cyan,
                                    selectedTextColor = JarvisColors.Cyan,
                                    indicatorColor = JarvisColors.Cyan.copy(alpha = 0.14f),
                                    unselectedIconColor = JarvisColors.TextMuted,
                                    unselectedTextColor = JarvisColors.TextMuted
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
