package com.jarvis.pad6.ui.screens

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
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.pad6.JarvisContainer
import com.jarvis.pad6.model.MemoryEntry
import com.jarvis.pad6.ui.theme.JarvisColors

@Composable
fun MemoryActionsScreen(container: JarvisContainer) {
    val memories by container.memories.collectAsState()
    var query by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }

    val filtered = remember(memories, query) {
        if (query.isBlank()) memories
        else memories.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.content.contains(query, ignoreCase = true) ||
                it.category.contains(query, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick Xiaomi Pad 6 Device Actions Deck
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = JarvisColors.Surface),
            border = BorderStroke(1.dp, JarvisColors.Border)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "XIAOMI PAD 6 QUICK ACTIONS (OFFLINE)",
                    color = JarvisColors.Cyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    letterSpacing = 1.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { container.processUserInput("Device status") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.BatteryChargingFull, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Telemetry", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { container.deviceActions.openQuickTimer(5) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Timer, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("5m Timer", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { container.processUserInput("Read clipboard") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Clipboard", fontSize = 12.sp)
                    }
                }
                Text(
                    "Spoken commands you can use anytime:\n" +
                        "• \"Switch to Claude Opus\" / \"Use GPT-6.3 Astra\" / \"Ask Gemini Neon\" / \"Council mode\"\n" +
                        "• \"Remember that my project deadline is Friday\"\n" +
                        "• \"Set a timer for 10 minutes\" / \"Set an alarm for 7:30 am\"\n" +
                        "• \"Open YouTube\" / \"Open Chrome\" / \"Open Settings\"\n" +
                        "• \"Device status\" / \"Read clipboard\" / \"Create event Team Sync\"",
                    color = JarvisColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        }

        // Persistent Memory Vault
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
                            "SHARED AI MEMORY VAULT",
                            color = JarvisColors.Gold,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            letterSpacing = 1.sp
                        )
                        Text(
                            "Pinned memories are automatically included when calling or handing off to all 4 AIs.",
                            color = JarvisColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Button(
                        onClick = { showAdd = true },
                        colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Cyan),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Memory", fontSize = 12.sp)
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search memories...") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                filtered.forEach { entry ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = JarvisColors.SurfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (entry.isPinned) JarvisColors.Gold.copy(alpha = 0.5f) else JarvisColors.Border
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${if (entry.isPinned) "★ " else ""}${entry.title}  •  ${entry.category}",
                                    color = if (entry.isPinned) JarvisColors.Gold else JarvisColors.CyanSoft,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(entry.content, color = JarvisColors.TextPrimary, fontSize = 13.sp)
                            }
                            IconButton(
                                onClick = { container.saveMemory(entry.copy(isPinned = !entry.isPinned)) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.PushPin,
                                    "Pin memory",
                                    tint = if (entry.isPinned) JarvisColors.Gold else JarvisColors.TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = { container.deleteMemory(entry.id) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, "Delete", tint = JarvisColors.Error, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var title by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Note") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            containerColor = JarvisColors.SurfaceElevated,
            title = { Text("Add JARVIS Memory", color = JarvisColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Detail to remember") }, modifier = Modifier.fillMaxWidth().height(100.dp))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank() && content.isNotBlank()) {
                            container.saveMemory(MemoryEntry(title = title, content = content, category = category, isPinned = true))
                            showAdd = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Cyan)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showAdd = false }) { Text("Cancel") }
            }
        )
    }
}
