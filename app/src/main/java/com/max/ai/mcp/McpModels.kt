package com.max.ai.mcp

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
enum class McpConnectionType(val label: String) {
    BUILTIN("Built-in Local"),
    STDIO("STDIO"),
    HTTP("HTTP"),
    STREAMABLE_HTTP("Streamable HTTP"),
    SSE("SSE")
}

enum class McpHealthStatus(val label: String) {
    ONLINE("Online"),
    OFFLINE("Offline"),
    CONNECTING("Connecting"),
    ERROR("Error")
}

@Serializable
data class McpToolDefinition(
    val name: String,
    val description: String,
    val inputSchemaJson: String = "{}"
)

@Serializable
data class McpServerConfig(
    val id: String,
    val name: String,
    val description: String,
    val connectionType: McpConnectionType,
    val endpointOrCommand: String,
    val envVars: Map<String, String> = emptyMap(),
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false
)

data class McpServerRuntimeState(
    val config: McpServerConfig,
    val status: McpHealthStatus = McpHealthStatus.OFFLINE,
    val tools: List<McpToolDefinition> = emptyList(),
    val hasAuthHeaderConfigured: Boolean = false,
    val lastError: String? = null,
    val lastSuccessMillis: Long? = null
)

data class McpRequestLog(
    val id: Long = System.nanoTime(),
    val timestampMillis: Long = System.currentTimeMillis(),
    val serverId: String,
    val method: String,
    val success: Boolean,
    val summary: String
)

interface BuiltInMcpServer {
    val serverId: String
    val serverName: String
    val description: String
    fun listTools(): List<McpToolDefinition>
    suspend fun callTool(name: String, arguments: JsonObject): Result<String>
}
