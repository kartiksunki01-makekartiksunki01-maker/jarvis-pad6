package com.jarvis.pad6.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.jarvis.pad6.model.AgentLogEntry
import com.jarvis.pad6.model.AgentTask
import com.jarvis.pad6.model.ChatMessage
import com.jarvis.pad6.model.CouncilEntry
import com.jarvis.pad6.model.MemoryEntry
import com.jarvis.pad6.model.MessageRole
import com.jarvis.pad6.model.TaskScheduleType
import org.json.JSONArray
import org.json.JSONObject

class JarvisDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                provider_id TEXT NOT NULL,
                model TEXT DEFAULT '',
                timestamp INTEGER NOT NULL,
                latency_ms INTEGER DEFAULT 0,
                is_portal_handoff INTEGER DEFAULT 0,
                handoff_prompt TEXT DEFAULT '',
                council_json TEXT DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE memories (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                content TEXT NOT NULL,
                category TEXT DEFAULT 'Note',
                is_pinned INTEGER DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE tasks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                prompt TEXT NOT NULL,
                provider_id TEXT NOT NULL,
                schedule_type TEXT NOT NULL,
                interval_minutes INTEGER DEFAULT 60,
                cron_expression TEXT DEFAULT '0 9 * * *',
                is_enabled INTEGER DEFAULT 1,
                last_run_at INTEGER DEFAULT 0,
                last_result TEXT DEFAULT '',
                remote_trigger_id TEXT DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE agent_logs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                source TEXT NOT NULL,
                message TEXT NOT NULL,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )

        // Seed helpful welcome message and starter memory/task items
        val now = System.currentTimeMillis()
        db.insert("messages", null, ContentValues().apply {
            put("role", MessageRole.ASSISTANT.name)
            put(
                "content",
                "JARVIS online on your Xiaomi Pad 6.\n\n" +
                    "• No API key needed to start: open Connections and tap Sign In for Google Gemini, Claude Pro, ChatGPT, or Antigravity.\n" +
                    "• Say or type \"switch to Claude\", \"use ChatGPT\", \"ask Gemini\", \"switch to Antigravity\", or \"Council mode\" anytime.\n" +
                    "• Optional: add API keys (including Gemini AI Studio's free tier) inside Power Mode to unlock live parallel 4-AI Council synthesis & autonomous background agents."
            )
            put("provider_id", "auto")
            put("model", "jarvis-core")
            put("timestamp", now)
        })

        db.insert("memories", null, ContentValues().apply {
            put("title", "Device Profile")
            put("content", "Primary tablet is Xiaomi Pad 6 running HyperOS (11-inch 2880×1800 display). Keep answers clear, well-structured, and scannable.")
            put("category", "Device")
            put("is_pinned", 1)
            put("updated_at", now)
        })

        db.insert("tasks", null, ContentValues().apply {
            put("name", "Morning Multi-AI Brief")
            put("prompt", "Summarize the top 3 priorities I should review today based on my pinned JARVIS memories and suggest one smart focus block.")
            put("provider_id", "gemini")
            put("schedule_type", TaskScheduleType.INTERVAL_MINUTES.name)
            put("interval_minutes", 720)
            put("cron_expression", "0 8 * * *")
            put("is_enabled", 0)
            put("last_run_at", 0L)
            put("last_result", "Paused — enable after signing in or adding a Gemini/OpenAI/Claude API key.")
            put("remote_trigger_id", "")
        })

        db.insert("agent_logs", null, ContentValues().apply {
            put("source", "CORE")
            put("message", "JARVIS local database initialized on Xiaomi Pad 6.")
            put("timestamp", now)
        })
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future schema migrations go here.
    }

    // ---- Messages ----

    fun insertMessage(message: ChatMessage): Long {
        val cv = ContentValues().apply {
            put("role", message.role.name)
            put("content", message.content)
            put("provider_id", message.providerId)
            put("model", message.model)
            put("timestamp", message.timestamp)
            put("latency_ms", message.latencyMs)
            put("is_portal_handoff", if (message.isPortalHandoff) 1 else 0)
            put("handoff_prompt", message.handoffPrompt)
            put("council_json", encodeCouncil(message.councilEntries))
        }
        return writableDatabase.insert("messages", null, cv)
    }

    fun getMessages(limit: Int = 200): List<ChatMessage> {
        val out = mutableListOf<ChatMessage>()
        readableDatabase.rawQuery(
            "SELECT * FROM (SELECT * FROM messages ORDER BY id DESC LIMIT ?) ORDER BY id ASC",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += ChatMessage(
                    id = c.getLong(c.getColumnIndexOrThrow("id")),
                    role = runCatching {
                        MessageRole.valueOf(c.getString(c.getColumnIndexOrThrow("role")))
                    }.getOrDefault(MessageRole.ASSISTANT),
                    content = c.getString(c.getColumnIndexOrThrow("content")),
                    providerId = c.getString(c.getColumnIndexOrThrow("provider_id")),
                    model = c.getString(c.getColumnIndexOrThrow("model")) ?: "",
                    timestamp = c.getLong(c.getColumnIndexOrThrow("timestamp")),
                    latencyMs = c.getLong(c.getColumnIndexOrThrow("latency_ms")),
                    isPortalHandoff = c.getInt(c.getColumnIndexOrThrow("is_portal_handoff")) == 1,
                    handoffPrompt = c.getString(c.getColumnIndexOrThrow("handoff_prompt")) ?: "",
                    councilEntries = decodeCouncil(c.getString(c.getColumnIndexOrThrow("council_json")) ?: "")
                )
            }
        }
        return out
    }

    fun clearMessages() {
        writableDatabase.delete("messages", null, null)
    }

    // ---- Memories ----

    fun upsertMemory(entry: MemoryEntry): Long {
        val cv = ContentValues().apply {
            put("title", entry.title.trim())
            put("content", entry.content.trim())
            put("category", entry.category.ifBlank { "Note" })
            put("is_pinned", if (entry.isPinned) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        return if (entry.id == 0L) {
            writableDatabase.insert("memories", null, cv)
        } else {
            writableDatabase.update("memories", cv, "id = ?", arrayOf(entry.id.toString()))
            entry.id
        }
    }

    fun getMemories(): List<MemoryEntry> {
        val out = mutableListOf<MemoryEntry>()
        readableDatabase.rawQuery(
            "SELECT * FROM memories ORDER BY is_pinned DESC, updated_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += MemoryEntry(
                    id = c.getLong(c.getColumnIndexOrThrow("id")),
                    title = c.getString(c.getColumnIndexOrThrow("title")),
                    content = c.getString(c.getColumnIndexOrThrow("content")),
                    category = c.getString(c.getColumnIndexOrThrow("category")) ?: "Note",
                    isPinned = c.getInt(c.getColumnIndexOrThrow("is_pinned")) == 1,
                    updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"))
                )
            }
        }
        return out
    }

    fun deleteMemory(id: Long) {
        writableDatabase.delete("memories", "id = ?", arrayOf(id.toString()))
    }

    // ---- Tasks ----

    fun upsertTask(task: AgentTask): Long {
        val cv = ContentValues().apply {
            put("name", task.name.trim())
            put("prompt", task.prompt.trim())
            put("provider_id", task.providerId)
            put("schedule_type", task.scheduleType.name)
            put("interval_minutes", task.intervalMinutes.coerceAtLeast(15))
            put("cron_expression", task.cronExpression.trim())
            put("is_enabled", if (task.isEnabled) 1 else 0)
            put("last_run_at", task.lastRunAt)
            put("last_result", task.lastResult)
            put("remote_trigger_id", task.remoteTriggerId)
        }
        return if (task.id == 0L) {
            writableDatabase.insert("tasks", null, cv)
        } else {
            writableDatabase.update("tasks", cv, "id = ?", arrayOf(task.id.toString()))
            task.id
        }
    }

    fun getTasks(): List<AgentTask> {
        val out = mutableListOf<AgentTask>()
        readableDatabase.rawQuery("SELECT * FROM tasks ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) {
                out += AgentTask(
                    id = c.getLong(c.getColumnIndexOrThrow("id")),
                    name = c.getString(c.getColumnIndexOrThrow("name")),
                    prompt = c.getString(c.getColumnIndexOrThrow("prompt")),
                    providerId = c.getString(c.getColumnIndexOrThrow("provider_id")),
                    scheduleType = runCatching {
                        TaskScheduleType.valueOf(c.getString(c.getColumnIndexOrThrow("schedule_type")))
                    }.getOrDefault(TaskScheduleType.INTERVAL_MINUTES),
                    intervalMinutes = c.getInt(c.getColumnIndexOrThrow("interval_minutes")),
                    cronExpression = c.getString(c.getColumnIndexOrThrow("cron_expression")) ?: "0 9 * * *",
                    isEnabled = c.getInt(c.getColumnIndexOrThrow("is_enabled")) == 1,
                    lastRunAt = c.getLong(c.getColumnIndexOrThrow("last_run_at")),
                    lastResult = c.getString(c.getColumnIndexOrThrow("last_result")) ?: "",
                    remoteTriggerId = c.getString(c.getColumnIndexOrThrow("remote_trigger_id")) ?: ""
                )
            }
        }
        return out
    }

    fun deleteTask(id: Long) {
        writableDatabase.delete("tasks", "id = ?", arrayOf(id.toString()))
    }

    // ---- Logs ----

    fun addLog(source: String, message: String) {
        val cv = ContentValues().apply {
            put("source", source)
            put("message", message.take(500))
            put("timestamp", System.currentTimeMillis())
        }
        val db = writableDatabase
        db.insert("agent_logs", null, cv)
        // Trim to last 150 logs to keep storage lean
        db.execSQL(
            "DELETE FROM agent_logs WHERE id NOT IN (SELECT id FROM agent_logs ORDER BY id DESC LIMIT 150)"
        )
    }

    fun getLogs(limit: Int = 80): List<AgentLogEntry> {
        val out = mutableListOf<AgentLogEntry>()
        readableDatabase.rawQuery(
            "SELECT * FROM agent_logs ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += AgentLogEntry(
                    id = c.getLong(c.getColumnIndexOrThrow("id")),
                    source = c.getString(c.getColumnIndexOrThrow("source")),
                    message = c.getString(c.getColumnIndexOrThrow("message")),
                    timestamp = c.getLong(c.getColumnIndexOrThrow("timestamp"))
                )
            }
        }
        return out
    }

    private fun encodeCouncil(entries: List<CouncilEntry>): String {
        if (entries.isEmpty()) return ""
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(JSONObject().apply {
                put("providerId", e.providerId)
                put("model", e.model)
                put("content", e.content)
                put("latencyMs", e.latencyMs)
                put("isError", e.isError)
            })
        }
        return arr.toString()
    }

    private fun decodeCouncil(raw: String): List<CouncilEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        CouncilEntry(
                            providerId = o.optString("providerId"),
                            model = o.optString("model"),
                            content = o.optString("content"),
                            latencyMs = o.optLong("latencyMs"),
                            isError = o.optBoolean("isError", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val DB_NAME = "jarvis_pad6.db"
        private const val DB_VERSION = 1
    }
}
