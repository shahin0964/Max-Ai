package com.max.ai.mcp.builtin

import android.content.Context
import com.max.ai.core.ConfirmationGate
import com.max.ai.core.SensitiveActionCategory
import com.max.ai.mcp.BuiltInMcpServer
import com.max.ai.mcp.McpToolDefinition
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

class FileSystemMcpServer(
    private val context: Context,
    private val confirmationGate: ConfirmationGate
) : BuiltInMcpServer {
    override val serverId = "builtin_filesystem"
    override val serverName = "File System MCP"
    override val description = "Sandboxed list, read, write, search, mkdir, rename, move, and confirmed delete."

    private val sandboxRoot: File by lazy {
        File(context.filesDir, "workspace").apply { mkdirs() }
    }

    override fun listTools(): List<McpToolDefinition> = listOf(
        McpToolDefinition("list_files", "List files in workspace path", """{"type":"object","properties":{"path":{"type":"string"}}}"""),
        McpToolDefinition("read_file", "Read text file contents", """{"type":"object","properties":{"path":{"type":"string"}},"required":["path"]}"""),
        McpToolDefinition("write_file", "Write text to file", """{"type":"object","properties":{"path":{"type":"string"},"content":{"type":"string"}},"required":["path","content"]}"""),
        McpToolDefinition("search_files", "Search files by name", """{"type":"object","properties":{"query":{"type":"string"}},"required":["query"]}"""),
        McpToolDefinition("create_dir", "Create directory", """{"type":"object","properties":{"path":{"type":"string"}},"required":["path"]}"""),
        McpToolDefinition("rename_or_move", "Rename or move file", """{"type":"object","properties":{"from":{"type":"string"},"to":{"type":"string"}},"required":["from","to"]}"""),
        McpToolDefinition("delete_file", "Delete file (requires confirmation)", """{"type":"object","properties":{"path":{"type":"string"}},"required":["path"]}""")
    )

    override suspend fun callTool(name: String, arguments: JsonObject): Result<String> {
        return when (name) {
            "list_files" -> runCatching {
                val target = resolveSandboxed(arguments["path"]?.jsonPrimitive?.content ?: ".")
                val items = target.listFiles()?.sortedBy { it.name } ?: emptyList()
                if (items.isEmpty()) "(empty directory)"
                else items.joinToString("\n") { "${if (it.isDirectory) "[DIR]" else "[FILE]"} ${it.name} (${it.length()}B)" }
            }
            "read_file" -> runCatching {
                val target = resolveSandboxed(arguments["path"]?.jsonPrimitive?.content.orEmpty())
                if (!target.exists() || !target.isFile) error("File not found: ${target.name}")
                target.readText().take(32_000)
            }
            "write_file" -> runCatching {
                val target = resolveSandboxed(arguments["path"]?.jsonPrimitive?.content.orEmpty())
                val content = arguments["content"]?.jsonPrimitive?.content.orEmpty()
                target.parentFile?.mkdirs()
                target.writeText(content)
                "Wrote ${content.length} chars to ${target.relativeTo(sandboxRoot).path}"
            }
            "search_files" -> runCatching {
                val q = arguments["query"]?.jsonPrimitive?.content.orEmpty()
                val matches = sandboxRoot.walkTopDown()
                    .filter { it != sandboxRoot && it.name.contains(q, ignoreCase = true) }
                    .take(50)
                    .map { it.relativeTo(sandboxRoot).path }
                    .toList()
                if (matches.isEmpty()) "No matches for '$q'" else matches.joinToString("\n")
            }
            "create_dir" -> runCatching {
                val target = resolveSandboxed(arguments["path"]?.jsonPrimitive?.content.orEmpty())
                target.mkdirs()
                "Directory ready: ${target.relativeTo(sandboxRoot).path}"
            }
            "rename_or_move" -> runCatching {
                val src = resolveSandboxed(arguments["from"]?.jsonPrimitive?.content.orEmpty())
                val dst = resolveSandboxed(arguments["to"]?.jsonPrimitive?.content.orEmpty())
                dst.parentFile?.mkdirs()
                if (!src.renameTo(dst)) error("Rename/move failed")
                "Moved to ${dst.relativeTo(sandboxRoot).path}"
            }
            "delete_file" -> {
                val path = arguments["path"]?.jsonPrimitive?.content.orEmpty()
                val target = runCatching { resolveSandboxed(path) }.getOrElse { return Result.failure(it) }
                val approved = confirmationGate.requestConfirmation(
                    SensitiveActionCategory.FILE_DELETE,
                    "Delete File",
                    "Delete ${target.relativeTo(sandboxRoot).path} permanently?",
                    serverName
                )
                if (!approved) return Result.failure(SecurityException("Deletion cancelled by user"))
                val ok = if (target.isDirectory) target.deleteRecursively() else target.delete()
                if (ok) Result.success("Deleted $path") else Result.failure(IllegalStateException("Delete failed"))
            }
            else -> Result.failure(IllegalArgumentException("Unknown tool: $name"))
        }
    }

    private fun resolveSandboxed(relativePath: String): File {
        val candidate = if (relativePath.isBlank() || relativePath == ".") {
            sandboxRoot
        } else {
            File(sandboxRoot, relativePath)
        }
        val canonicalRoot = sandboxRoot.canonicalPath
        val canonicalTarget = candidate.canonicalPath
        if (canonicalTarget != canonicalRoot && !canonicalTarget.startsWith("$canonicalRoot${File.separator}")) {
            throw SecurityException("Access denied outside workspace sandbox: $relativePath")
        }
        return candidate
    }
}
