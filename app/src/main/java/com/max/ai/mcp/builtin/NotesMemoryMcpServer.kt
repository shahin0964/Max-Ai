package com.max.ai.mcp.builtin

import android.content.Context
import com.max.ai.mcp.BuiltInMcpServer
import com.max.ai.mcp.McpToolDefinition
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

@Serializable
data class MemoryTaskItem(
    val id: Int,
    val title: String,
    val done: Boolean = false
)

class NotesMemoryMcpServer(context: Context) : BuiltInMcpServer {
    override val serverId = "builtin_notes_memory"
    override val serverName = "Notes & Memory MCP"
    override val description = "Manage user-controlled notes, tasks, and persistent assistant memory."

    private val notesPrefs = context.getSharedPreferences("max_ai_notes", Context.MODE_PRIVATE)
    private val tasksFile = File(context.filesDir, "max_tasks.json")
    private val json = Json { ignoreUnknownKeys = true }

    override fun listTools(): List<McpToolDefinition> = listOf(
        McpToolDefinition("create_note", "Create a persistent offline note", """{"type":"object","properties":{"text":{"type":"string"}},"required":["text"]}"""),
        McpToolDefinition("read_notes", "Read all saved notes"),
        McpToolDefinition("search_notes", "Search notes by keyword", """{"type":"object","properties":{"query":{"type":"string"}},"required":["query"]}"""),
        McpToolDefinition("add_task", "Add a to-do task", """{"type":"object","properties":{"title":{"type":"string"}},"required":["title"]}"""),
        McpToolDefinition("list_tasks", "List all tasks"),
        McpToolDefinition("toggle_task", "Toggle task completion by ID", """{"type":"object","properties":{"id":{"type":"integer"}},"required":["id"]}""")
    )

    override suspend fun callTool(name: String, arguments: JsonObject): Result<String> {
        return when (name) {
            "create_note" -> {
                val text = arguments["text"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (text.isBlank()) return Result.failure(IllegalArgumentException("text is required"))
                val existing = loadNotes() + text
                saveNotes(existing)
                Result.success("Note saved: $text")
            }
            "read_notes" -> {
                val list = loadNotes()
                if (list.isEmpty()) Result.success("No notes saved.")
                else Result.success(list.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"))
            }
            "search_notes" -> {
                val q = arguments["query"]?.jsonPrimitive?.content.orEmpty()
                val hits = loadNotes().filter { it.contains(q, ignoreCase = true) }
                if (hits.isEmpty()) Result.success("No notes matching '$q'.")
                else Result.success(hits.joinToString("\n") { "• $it" })
            }
            "add_task" -> {
                val title = arguments["title"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (title.isBlank()) return Result.failure(IllegalArgumentException("title is required"))
                val tasks = loadTasks().toMutableList()
                val nextId = (tasks.maxOfOrNull { it.id } ?: 0) + 1
                tasks.add(MemoryTaskItem(id = nextId, title = title))
                saveTasks(tasks)
                Result.success("Added task #$nextId: $title")
            }
            "list_tasks" -> {
                val tasks = loadTasks()
                if (tasks.isEmpty()) Result.success("No tasks.")
                else Result.success(tasks.joinToString("\n") { "[${if (it.done) "x" else " "}] #${it.id} ${it.title}" })
            }
            "toggle_task" -> {
                val id = arguments["id"]?.jsonPrimitive?.intOrNull
                    ?: return Result.failure(IllegalArgumentException("id is required"))
                val tasks = loadTasks().map {
                    if (it.id == id) it.copy(done = !it.done) else it
                }
                saveTasks(tasks)
                Result.success("Toggled task #$id")
            }
            else -> Result.failure(IllegalArgumentException("Unknown tool: $name"))
        }
    }

    private fun loadNotes(): List<String> =
        notesPrefs.getString("notes_list", "").orEmpty()
            .lines()
            .map { it.removePrefix("•").trim() }
            .filter { it.isNotBlank() }

    private fun saveNotes(notes: List<String>) {
        notesPrefs.edit().putString("notes_list", notes.joinToString("\n• ")).apply()
    }

    private fun loadTasks(): List<MemoryTaskItem> {
        if (!tasksFile.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<MemoryTaskItem>>(tasksFile.readText()) }
            .getOrDefault(emptyList())
    }

    private fun saveTasks(tasks: List<MemoryTaskItem>) {
        runCatching { tasksFile.writeText(json.encodeToString(tasks)) }
    }
}
