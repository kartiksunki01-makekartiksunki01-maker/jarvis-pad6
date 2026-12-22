package com.jarvis.pad6.ui.screens

import android.provider.Settings
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.jarvis.pad6.JarvisContainer
import com.jarvis.pad6.model.AgentTask
import com.jarvis.pad6.model.AiProvider
import com.jarvis.pad6.model.TaskScheduleType
import com.jarvis.pad6.ui.theme.JarvisColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AlwaysOnScreen(
    container: JarvisContainer,
    onRequestOverlayPermission: () -> Unit,
    onRequestMicPermission: () -> Unit
) {
    val context = LocalContext.current
    val isServiceRunning by container.isServiceRunning.collectAsState()
    val tasks by container.tasks.collectAsState()
    val remoteTriggers by container.remoteTriggers.collectAsState()
    val logs by container.logs.collectAsState()

    var continuousVoice by remember { mutableStateOf(container.settings.continuousVoiceEnabled) }
    var floatingHud by remember { mutableStateOf(container.settings.floatingHudEnabled) }
    var startOnBoot by remember { mutableStateOf(container.settings.startOnBoot) }
    var showAddTask by remember { mutableStateOf(false) }

    val timeFmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Always-On Core Controls
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = JarvisColors.Surface),
            border = BorderStroke(1.dp, JarvisColors.BorderGlow)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "ALWAYS-ON AGENT ENGINE",
                    color = JarvisColors.Cyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    letterSpacing = 1.2.sp
                )
                ToggleRow(
                    title = "Persistent Foreground Service",
                    subtitle = "Keeps JARVIS alive on Xiaomi Pad 6 with Quick Settings tile & ongoing notification.",
                    checked = isServiceRunning,
                    onCheckedChange = { container.setAlwaysOnEnabled(it) }
                )
                ToggleRow(
                    title = "Continuous Wake Listening (\"${container.settings.wakePhrase}\")",
                    subtitle = "Listens in the background and pauses automatically while speaking.",
                    checked = continuousVoice,
                    onCheckedChange = {
                        continuousVoice = it
                        if (it) onRequestMicPermission()
                        container.setContinuousVoice(it)
                    }
                )
                ToggleRow(
                    title = "Floating Arc-Reactor HUD Bubble",
                    subtitle = "Draggable overlay orb over any app, Split-Screen, or HyperOS Floating Window.",
                    checked = floatingHud,
                    onCheckedChange = {
                        if (it && !Settings.canDrawOverlays(context)) {
                            onRequestOverlayPermission()
                        } else {
                            floatingHud = it
                            container.setFloatingHudEnabled(it)
                        }
                    }
                )
                ToggleRow(
                    title = "Auto-Start on Tablet Reboot",
                    subtitle = "Re-launches JARVIS automatically whenever your Xiaomi Pad 6 restarts.",
                    checked = startOnBoot,
                    onCheckedChange = {
                        startOnBoot = it
                        container.settings.startOnBoot = it
                    }
                )
            }
        }

        // Autonomous Scheduled Tasks
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = JarvisColors.Surface),
            border = BorderStroke(1.dp, JarvisColors.Border)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "AUTONOMOUS TASKS & TRIGGERS",
                            color = JarvisColors.Violet,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            letterSpacing = 1.sp
                        )
                        Text(
                            "Schedule local WorkManager agents or Antigravity cloud cron triggers.",
                            color = JarvisColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(onClick = { container.refreshRemoteTriggers() }) {
                            Icon(Icons.Rounded.Refresh, "Sync Antigravity triggers", tint = JarvisColors.TextSecondary)
                        }
                        Button(
                            onClick = { showAddTask = true },
                            colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Cyan),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New Task", fontSize = 12.sp)
                        }
                    }
                }

                tasks.forEach { task ->
                    val provider = AiProvider.fromId(task.providerId)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = JarvisColors.SurfaceElevated,
                        border = BorderStroke(1.dp, provider.accentColor.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(task.name, color = JarvisColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    val sched = if (task.scheduleType == TaskScheduleType.ANTIGRAVITY_TRIGGER) {
                                        "Cloud Cron: ${task.cronExpression}"
                                    } else {
                                        "Every ${task.intervalMinutes} min"
                                    }
                                    Text("${provider.shortName} • $sched", color = provider.accentColor, fontSize = 11.sp)
                                }
                                Switch(
                                    checked = task.isEnabled,
                                    onCheckedChange = { container.saveTask(task.copy(isEnabled = it)) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = JarvisColors.Cyan)
                                )
                            }
                            Text(task.prompt, color = JarvisColors.TextSecondary, fontSize = 12.sp)
                            if (task.lastResult.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = JarvisColors.Surface
                                ) {
                                    Text(
                                        task.lastResult,
                                        color = JarvisColors.TextMuted,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (task.lastRunAt > 0L) "Last run: ${timeFmt.format(Date(task.lastRunAt))}" else "Not run yet",
                                    color = JarvisColors.TextMuted,
                                    fontSize = 10.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { container.runTaskNow(task) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Run Now", fontSize = 11.sp)
                                    }
                                    IconButton(
                                        onClick = { container.deleteTask(task) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.Delete, "Delete task", tint = JarvisColors.Error, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                if (remoteTriggers.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Synced Antigravity Cloud Triggers (${remoteTriggers.size})",
                        color = JarvisColors.Violet,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    remoteTriggers.forEach { trig ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = JarvisColors.SurfaceElevated
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.CloudQueue, null, tint = JarvisColors.Violet, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(trig.displayName, color = JarvisColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text("${trig.schedule} • ${trig.status} • Next: ${trig.nextRunTime}", color = JarvisColors.TextMuted, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live Heartbeat Log
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = JarvisColors.Surface),
            border = BorderStroke(1.dp, JarvisColors.Border)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "LIVE HEARTBEAT & ACTIVITY LOG",
                    color = JarvisColors.CyanSoft,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 1.sp
                )
                logs.take(18).forEach { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "[${entry.source}]",
                            color = JarvisColors.Cyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            entry.message,
                            color = JarvisColors.TextSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            timeFmt.format(Date(entry.timestamp)),
                            color = JarvisColors.TextMuted,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }
    }

    if (showAddTask) {
        AddTaskDialog(
            onDismiss = { showAddTask = false },
            onSave = {
                container.saveTask(it)
                showAddTask = false
            }
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = JarvisColors.TextPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Text(subtitle, color = JarvisColors.TextSecondary, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF041A21),
                checkedTrackColor = JarvisColors.Cyan
            )
        )
    }
}

@Composable
private fun AddTaskDialog(
    onDismiss: () -> Unit,
    onSave: (AgentTask) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var provider by remember { mutableStateOf(AiProvider.GEMINI) }
    var scheduleType by remember { mutableStateOf(TaskScheduleType.INTERVAL_MINUTES) }
    var interval by remember { mutableStateOf("60") }
    var cron by remember { mutableStateOf("0 9 * * *") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = JarvisColors.SurfaceElevated,
        title = { Text("New Autonomous Agent Task", color = JarvisColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Task Name") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Prompt / Instruction") },
                    modifier = Modifier.fillMaxWidth().height(92.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiProvider.coreProviders.forEach { p ->
                        FilterChip(
                            selected = provider == p,
                            onClick = { provider = p },
                            label = { Text(p.shortName, fontSize = 11.sp) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskScheduleType.entries.forEach { st ->
                        FilterChip(
                            selected = scheduleType == st,
                            onClick = { scheduleType = st },
                            label = { Text(if (st == TaskScheduleType.INTERVAL_MINUTES) "Local Timer" else "Antigravity Cron", fontSize = 11.sp) }
                        )
                    }
                }
                if (scheduleType == TaskScheduleType.INTERVAL_MINUTES) {
                    OutlinedTextField(
                        value = interval,
                        onValueChange = { interval = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Interval (minutes, min 15)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = cron,
                        onValueChange = { cron = it },
                        label = { Text("Cron (e.g. 0 9 * * 1-5)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && prompt.isNotBlank()) {
                        onSave(
                            AgentTask(
                                name = name,
                                prompt = prompt,
                                providerId = provider.id,
                                scheduleType = scheduleType,
                                intervalMinutes = interval.toIntOrNull()?.coerceAtLeast(15) ?: 60,
                                cronExpression = cron.ifBlank { "0 9 * * *" },
                                isEnabled = true
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Cyan)
            ) {
                Text("Save Task")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
