package com.max.ai.mcp.builtin

import com.max.ai.env.TerminalManager
import com.max.ai.mcp.BuiltInMcpServer
import com.max.ai.mcp.McpToolDefinition
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

class TerminalMcpServer(
    private val terminalManager: TerminalManager
) : BuiltInMcpServer {
    override val serverId = "builtin_terminal"
    override val serverName = "Terminal MCP"
    override val description = "Create sessions, run shell commands with timeout, read output, stop processes."

    override fun listTools(): List<McpToolDefinition> = listOf(
        McpToolDefinition("create_session", "Create a new shell session", """{"type":"object","properties":{"name":{"type":"string"}}}"""),
        McpToolDefinition("list_sessions", "List active terminal sessions"),
        McpToolDefinition("execute_command", "Execute command in a session", """{"type":"object","properties":{"session_id":{"type":"string"},"command":{"type":"string"},"timeout_ms":{"type":"integer"}},"required":["command"]}"""),
        McpToolDefinition("read_output", "Read buffered output of a session", """{"type":"object","properties":{"session_id":{"type":"string"}},"required":["session_id"]}"""),
        McpToolDefinition("stop_process", "Stop running process in a session", """{"type":"object","properties":{"session_id":{"type":"string"}},"required":["session_id"]}""")
    )

    override suspend fun callTool(name: String, arguments: JsonObject): Result<String> {
        return when (name) {
            "create_session" -> {
                val label = arguments["name"]?.jsonPrimitive?.content ?: "MCP Shell"
                val session = terminalManager.createSession(name = label)
                Result.success("Created session ${session.id} (${session.name}) in ${session.workingDir}")
            }
            "list_sessions" -> {
                val list = terminalManager.listSessions()
                if (list.isEmpty()) Result.success("No active sessions.")
                else Result.success(list.joinToString("\n") { "${it.id}: ${it.name} [${if (it.isRunning) "RUNNING" else "IDLE"}] (${it.workingDir})" })
            }
            "execute_command" -> {
                val cmd = arguments["command"]?.jsonPrimitive?.content.orEmpty()
                if (cmd.isBlank()) return Result.failure(IllegalArgumentException("command is required"))
                val sid = arguments["session_id"]?.jsonPrimitive?.content
                    ?: terminalManager.listSessions().firstOrNull()?.id
                    ?: terminalManager.createSession("MCP Auto").id
                val timeout = arguments["timeout_ms"]?.jsonPrimitive?.longOrNull ?: 30_000L
                terminalManager.executeCommand(sid, cmd, timeoutMs = timeout)
            }
            "read_output" -> {
                val sid = arguments["session_id"]?.jsonPrimitive?.content.orEmpty()
                val session = terminalManager.listSessions().firstOrNull { it.id == sid }
                    ?: return Result.failure(IllegalArgumentException("Session not found: $sid"))
                Result.success(session.output.ifBlank { "(empty)" })
            }
            "stop_process" -> {
                val sid = arguments["session_id"]?.jsonPrimitive?.content.orEmpty()
                terminalManager.stopSessionProcess(sid)
                Result.success("Stopped process for session $sid")
            }
            else -> Result.failure(IllegalArgumentException("Unknown tool: $name"))
        }
    }
}
