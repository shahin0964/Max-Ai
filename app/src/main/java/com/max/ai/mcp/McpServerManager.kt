package com.max.ai.mcp

import android.content.Context
import com.max.ai.core.ActivityLogManager
import com.max.ai.core.LogSeverity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.util.UUID

class McpServerManager(
    context: Context,
    private val clientManager: McpClientManager,
    private val logManager: ActivityLogManager,
    builtInServersList: List<BuiltInMcpServer>
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val configFile = File(context.filesDir, "mcp_servers.json")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    private val builtIns: Map<String, BuiltInMcpServer> = builtInServersList.associateBy { it.serverId }

    private val _servers = MutableStateFlow<List<McpServerRuntimeState>>(emptyList())
    val servers: StateFlow<List<McpServerRuntimeState>> = _servers.asStateFlow()

    private val _requestLogs = MutableStateFlow<List<McpRequestLog>>(emptyList())
    val requestLogs: StateFlow<List<McpRequestLog>> = _requestLogs.asStateFlow()

    init {
        loadInitialServers()
    }

    private fun loadInitialServers() {
        val customConfigs = loadCustomConfigs()
        val builtInStates = builtIns.values.map { srv ->
            McpServerRuntimeState(
                config = McpServerConfig(
                    id = srv.serverId,
                    name = srv.serverName,
                    description = srv.description,
                    connectionType = McpConnectionType.BUILTIN,
                    endpointOrCommand = "local://${srv.serverId}",
                    enabled = true,
                    isBuiltIn = true
                ),
                status = McpHealthStatus.ONLINE,
                tools = srv.listTools(),
                lastSuccessMillis = System.currentTimeMillis()
            )
        }
        val customStates = customConfigs.map { cfg ->
            McpServerRuntimeState(
                config = cfg,
                status = McpHealthStatus.OFFLINE,
                hasAuthHeaderConfigured = clientManager.hasAuthHeader(cfg.id)
            )
        }
        _servers.value = builtInStates + customStates
    }

    fun addOrUpdateCustomServer(
        id: String? = null,
        name: String,
        description: String,
        connectionType: McpConnectionType,
        endpointOrCommand: String,
        authHeader: String? = null
    ) {
        val serverId = id ?: "mcp_${UUID.randomUUID().toString().take(8)}"
        val config = McpServerConfig(
            id = serverId,
            name = name.trim(),
            description = description.trim(),
            connectionType = connectionType,
            endpointOrCommand = endpointOrCommand.trim(),
            enabled = true,
            isBuiltIn = false
        )
        if (!authHeader.isNullOrBlank()) {
            clientManager.saveAuthHeader(serverId, authHeader)
        }
        val current = _servers.value.toMutableList()
        val idx = current.indexOfFirst { it.config.id == serverId }
        val runtime = McpServerRuntimeState(
            config = config,
            status = McpHealthStatus.OFFLINE,
            hasAuthHeaderConfigured = clientManager.hasAuthHeader(serverId)
        )
        if (idx >= 0) current[idx] = runtime else current.add(runtime)
        _servers.value = current
        persistCustomConfigs()
        logManager.log("McpServerManager", "Saved MCP server: ${config.name}", LogSeverity.INFO)
    }

    fun removeCustomServer(serverId: String) {
        val target = _servers.value.firstOrNull { it.config.id == serverId } ?: return
        if (target.config.isBuiltIn) return
        clientManager.saveAuthHeader(serverId, "")
        _servers.value = _servers.value.filterNot { it.config.id == serverId }
        persistCustomConfigs()
        logManager.log("McpServerManager", "Removed MCP server: ${target.config.name}", LogSeverity.WARNING)
    }

    fun toggleServerEnabled(serverId: String, enabled: Boolean) {
        _servers.value = _servers.value.map { state ->
            if (state.config.id == serverId) {
                state.copy(
                    config = state.config.copy(enabled = enabled),
                    status = if (!enabled) McpHealthStatus.OFFLINE
                    else if (state.config.isBuiltIn) McpHealthStatus.ONLINE
                    else state.status
                )
            } else state
        }
        persistCustomConfigs()
    }

    fun testConnection(serverId: String) {
        val state = _servers.value.firstOrNull { it.config.id == serverId } ?: return
        if (!state.config.enabled) return

        if (state.config.isBuiltIn) {
            val builtIn = builtIns[serverId] ?: return
            updateServerState(serverId) {
                it.copy(
                    status = McpHealthStatus.ONLINE,
                    tools = builtIn.listTools(),
                    lastError = null,
                    lastSuccessMillis = System.currentTimeMillis()
                )
            }
            recordRequestLog(serverId, "tools/list", true, "Listed ${builtIn.listTools().size} built-in tools")
            return
        }

        updateServerState(serverId) { it.copy(status = McpHealthStatus.CONNECTING, lastError = null) }
        scope.launch {
            val result = clientManager.initializeAndListTools(state.config)
            if (result.isSuccess) {
                val tools = result.getOrThrow()
                updateServerState(serverId) {
                    it.copy(
                        status = McpHealthStatus.ONLINE,
                        tools = tools,
                        lastError = null,
                        lastSuccessMillis = System.currentTimeMillis()
                    )
                }
                recordRequestLog(serverId, "initialize+tools/list", true, "Discovered ${tools.size} tools")
                logManager.log("McpServerManager", "${state.config.name} connected (${tools.size} tools)", LogSeverity.SUCCESS)
            } else {
                val err = result.exceptionOrNull()?.localizedMessage ?: "Connection failed"
                updateServerState(serverId) {
                    it.copy(status = McpHealthStatus.ERROR, lastError = err)
                }
                recordRequestLog(serverId, "initialize", false, err)
                logManager.log("McpServerManager", "${state.config.name} failed", LogSeverity.ERROR, err)
            }
        }
    }

    suspend fun callTool(serverId: String, toolName: String, arguments: JsonObject): Result<String> {
        val state = _servers.value.firstOrNull { it.config.id == serverId }
            ?: return Result.failure(IllegalArgumentException("Server not found: $serverId"))
        if (!state.config.enabled) {
            return Result.failure(IllegalStateException("Server ${state.config.name} is disabled"))
        }

        val result = if (state.config.isBuiltIn) {
            val builtIn = builtIns[serverId]
                ?: return Result.failure(IllegalStateException("Built-in server missing"))
            builtIn.callTool(toolName, arguments)
        } else {
            clientManager.callTool(state.config, toolName, arguments)
        }

        recordRequestLog(
            serverId = serverId,
            method = "tools/call:$toolName",
            success = result.isSuccess,
            summary = result.fold(
                onSuccess = { it.take(160) },
                onFailure = { it.localizedMessage ?: "Failed" }
            )
        )
        return result
    }

    private fun updateServerState(serverId: String, transform: (McpServerRuntimeState) -> McpServerRuntimeState) {
        _servers.value = _servers.value.map { if (it.config.id == serverId) transform(it) else it }
    }

    private fun recordRequestLog(serverId: String, method: String, success: Boolean, summary: String) {
        val entry = McpRequestLog(serverId = serverId, method = method, success = success, summary = summary)
        _requestLogs.value = (listOf(entry) + _requestLogs.value).take(120)
    }

    private fun loadCustomConfigs(): List<McpServerConfig> {
        if (!configFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<McpServerConfig>>(configFile.readText())
                .filterNot { it.isBuiltIn }
        }.getOrDefault(emptyList())
    }

    private fun persistCustomConfigs() {
        val custom = _servers.value.map { it.config }.filterNot { it.isBuiltIn }
        runCatching { configFile.writeText(json.encodeToString(custom)) }
    }
}
