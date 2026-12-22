package com.jarvis.pad6.actions

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import com.jarvis.pad6.ai.PortalAuthLauncher
import com.jarvis.pad6.data.JarvisDatabase
import com.jarvis.pad6.model.MemoryEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DeviceActionOutcome(
    val handled: Boolean,
    val replyText: String,
    val spokenText: String = replyText,
    val actionTag: String = "ACTION"
)

class DeviceActionExecutor(
    private val context: Context,
    private val database: JarvisDatabase
) {

    fun tryExecute(rawInput: String): DeviceActionOutcome? {
        val text = rawInput.trim()
        val lower = text.lowercase()

        // 1. Time & Date
        if (lower.matches(Regex("""^(what('s| is) the )?(current )?(time|date|day)( is it| today)?\??$"""))) {
            val fmt = SimpleDateFormat("EEEE, MMMM d, yyyy 'at' h:mm a", Locale.getDefault())
            val now = fmt.format(Date())
            return DeviceActionOutcome(true, "It is currently $now.", "It's $now.", "CLOCK")
        }

        // 2. Battery & Pad 6 System Status
        if (lower.contains("battery") || lower.contains("device status") || lower.contains("system status") || lower.contains("storage")) {
            val status = readDeviceStatus()
            return DeviceActionOutcome(true, status, status.replace("\n", ". "), "SYSTEM")
        }

        // 3. Read Clipboard
        if (lower == "read clipboard" || lower == "what is in my clipboard" || lower == "what's in my clipboard" || lower == "clipboard") {
            val clip = PortalAuthLauncher.readClipboard(context)
            return if (clip.isBlank()) {
                DeviceActionOutcome(true, "Your clipboard is currently empty.", "Your clipboard is empty.", "CLIPBOARD")
            } else {
                DeviceActionOutcome(true, "Clipboard contents:\n\n$clip", "Clipboard says: ${clip.take(180)}", "CLIPBOARD")
            }
        }

        // 4. Remember / Save Note
        Regex("""^(?:remember|save note|note to self|jarvis remember)[:,\s]+(?:that\s+)?(.+)$""", RegexOption.IGNORE_CASE)
            .matchEntire(text)?.let { m ->
                val content = m.groupValues[1].trim()
                if (content.isNotBlank()) {
                    val title = content.split(" ").take(5).joinToString(" ").replaceFirstChar { it.uppercase() }
                    database.upsertMemory(
                        MemoryEntry(
                            title = title,
                            content = content,
                            category = "Voice Note",
                            isPinned = lower.startsWith("remember")
                        )
                    )
                    return DeviceActionOutcome(
                        true,
                        "Saved to JARVIS Memory:\n\"$content\"",
                        "Got it. I saved that to memory.",
                        "MEMORY"
                    )
                }
            }

        // 5. Recall Memory
        if (lower.startsWith("what do you remember") || lower.startsWith("show memories") || lower.startsWith("list memories")) {
            val items = database.getMemories()
            return if (items.isEmpty()) {
                DeviceActionOutcome(true, "Your JARVIS memory vault is empty.", "I don't have any saved memories yet.", "MEMORY")
            } else {
                val summary = items.take(8).joinToString("\n") {
                    val pin = if (it.isPinned) "★ " else "• "
                    "$pin${it.title}: ${it.content}"
                }
                DeviceActionOutcome(true, "JARVIS Memory Vault (${items.size} items):\n\n$summary", "You have ${items.size} saved memories.", "MEMORY")
            }
        }

        // 6. Set Timer
        Regex("""^set (?:a )?timer (?:for )?(\d+)\s*(second|seconds|sec|minute|minutes|min|hour|hours|hr|hrs)(?:\s+(?:called|named|for)\s+(.+))?$""", RegexOption.IGNORE_CASE)
            .matchEntire(text)?.let { m ->
                val amount = m.groupValues[1].toIntOrNull() ?: return@let
                val unit = m.groupValues[2].lowercase()
                val label = m.groupValues[3].trim().ifBlank { "JARVIS Timer" }
                val seconds = when {
                    unit.startsWith("h") -> amount * 3600
                    unit.startsWith("m") -> amount * 60
                    else -> amount
                }
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return startIntentSafely(
                    intent,
                    "Started a $amount $unit timer ($label).",
                    "Setting a $amount $unit timer.",
                    "TIMER"
                )
            }

        // 7. Set Alarm
        Regex("""^set (?:an )?alarm (?:for|at) (\d{1,2})(?::(\d{2}))?\s*(am|pm)?(?:\s+(?:called|named|for)\s+(.+))?$""", RegexOption.IGNORE_CASE)
            .matchEntire(text)?.let { m ->
                var hour = m.groupValues[1].toIntOrNull() ?: return@let
                val minute = m.groupValues[2].toIntOrNull() ?: 0
                val ampm = m.groupValues[3].lowercase()
                val label = m.groupValues[4].trim().ifBlank { "JARVIS Alarm" }
                if (ampm == "pm" && hour in 1..11) hour += 12
                if (ampm == "am" && hour == 12) hour = 0
                if (hour !in 0..23 || minute !in 0..59) return@let

                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, minute)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val formatted = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
                return startIntentSafely(
                    intent,
                    "Setting alarm for $formatted ($label).",
                    "Setting alarm for $formatted.",
                    "ALARM"
                )
            }

        // 8. Calendar Event shortcut
        Regex("""^(?:add|create|schedule) (?:a )?(?:calendar )?event(?:\s+called|\s+titled)?\s+(.+)$""", RegexOption.IGNORE_CASE)
            .matchEntire(text)?.let { m ->
                val title = m.groupValues[1].trim()
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    data = CalendarContract.Events.CONTENT_URI
                    putExtra(CalendarContract.Events.TITLE, title)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return startIntentSafely(
                    intent,
                    "Opened Calendar to create \"$title\".",
                    "Opening Calendar for $title.",
                    "CALENDAR"
                )
            }

        // 9. Open Installed App by Name
        Regex("""^(?:open|launch|start)\s+(.+)$""", RegexOption.IGNORE_CASE)
            .matchEntire(text)?.let { m ->
                val appQuery = m.groupValues[1].trim().lowercase()
                if (appQuery == "settings") {
                    return startIntentSafely(
                        Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        "Opening Xiaomi Pad 6 Settings.",
                        "Opening Settings.",
                        "APP"
                    )
                }
                val found = findLaunchIntentByName(appQuery)
                if (found != null) {
                    val (label, intent) = found
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    return startIntentSafely(intent, "Launching $label.", "Opening $label.", "APP")
                }
            }

        return null
    }

    fun readDeviceStatus(): String {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val statusInt = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = statusInt == BatteryManager.BATTERY_STATUS_CHARGING || statusInt == BatteryManager.BATTERY_STATUS_FULL
        val tempC = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = stat.availableBytes / (1024f * 1024f * 1024f)
        val totalGb = stat.totalBytes / (1024f * 1024f * 1024f)

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val freeRamGb = mi.availMem / (1024f * 1024f * 1024f)
        val totalRamGb = mi.totalMem / (1024f * 1024f * 1024f)

        val chargeStr = if (charging) "Charging" else "On battery"
        return buildString {
            append("Xiaomi Pad 6 System Telemetry:\n")
            append("• Battery: ${if (pct >= 0) "$pct%" else "N/A"} ($chargeStr, ${"%.1f".format(tempC)}°C)\n")
            append("• RAM Available: ${"%.1f".format(freeRamGb)} / ${"%.1f".format(totalRamGb)} GB\n")
            append("• Storage Free: ${"%.1f".format(freeGb)} / ${"%.1f".format(totalGb)} GB")
        }
    }

    fun openQuickTimer(minutes: Int = 5): DeviceActionOutcome {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, minutes * 60)
            putExtra(AlarmClock.EXTRA_MESSAGE, "JARVIS $minutes-min Timer")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntentSafely(intent, "Opened $minutes-minute timer.", "Setting a $minutes-minute timer.", "TIMER")
    }

    fun openHyperOsBatterySettings(): Boolean {
        val candidates = listOf(
            Intent().setClassName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity"
            ),
            Intent().setClassName(
                "com.miui.powerkeeper",
                "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
            ).putExtra("package_name", context.packageName)
                .putExtra("package_label", "JARVIS Pad 6")
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = android.net.Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(fallback) }.isSuccess
    }

    fun openAutostartSettings(): Boolean {
        val intent = Intent().apply {
            setClassName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(intent) }.isSuccess) return true
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = android.net.Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(fallback) }.isSuccess
    }

    private fun findLaunchIntentByName(query: String): Pair<String, Intent>? {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = runCatching { pm.queryIntentActivities(mainIntent, 0) }.getOrDefault(emptyList())
        val exact = apps.firstOrNull {
            it.loadLabel(pm).toString().equals(query, ignoreCase = true)
        }
        val partial = exact ?: apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase().contains(query) ||
                it.activityInfo.packageName.lowercase().contains(query)
        } ?: return null

        val label = partial.loadLabel(pm).toString()
        val launch = pm.getLaunchIntentForPackage(partial.activityInfo.packageName) ?: return null
        return label to launch
    }

    private fun startIntentSafely(
        intent: Intent,
        okMsg: String,
        spokenMsg: String,
        tag: String
    ): DeviceActionOutcome = runCatching {
        context.startActivity(intent)
        DeviceActionOutcome(true, okMsg, spokenMsg, tag)
    }.getOrElse {
        DeviceActionOutcome(
            true,
            "Couldn't launch that system action on this device (${it.message}).",
            "I couldn't launch that action right now.",
            tag
        )
    }
}
