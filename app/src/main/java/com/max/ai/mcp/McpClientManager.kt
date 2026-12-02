package com.max.ai.mcp

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class McpClientManager(
    context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val rpcId = AtomicInteger(1)

    private val encryptedPrefs by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "max_mcp_secrets",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveAuthHeader(serverId: String, headerValue: String) {
        if (headerValue.isBlank()) {
            encryptedPrefs.edit().remove("auth_$serverId").apply()
        } else {
            encryptedPrefs.edit().putString("auth_$serverId", headerValue.trim()).apply()
        }
    }

    fun hasAuthHeader(serverId: String): Boolean =
        !encryptedPrefs.getString("auth_$serverId", null).isNullOrBlank()

    private fun getAuthHeader(serverId: String): String? =
        encryptedPrefs.getString("auth_$serverId", null)

    suspend fun initializeAndListTools(config: McpServerConfig): Result<List<McpToolDefinition>> =
        withContext(Dispatchers.IO) {
            val initPayload = buildRpc("initialize", buildJsonObject {
                put("protocolVersion", "2024-11-05")
                put("capabilities", buildJsonObject {})
                put("clientInfo", buildJsonObject {
                    put("name", "MaxAi")
                    put("version", "1.3.0")
                })
            })
            val listPayload = buildRpc("tools/list", buildJsonObject {})

            when (config.connectionType) {
                McpConnectionType.BUILTIN -> Result.success(emptyList())
                McpConnectionType.STDIO -> executeStdioBatch(config, listOf(initPayload, listPayload))
                    .map { responses -> parseToolsList(responses.lastOrNull()) }

                McpConnectionType.HTTP,
                McpConnectionType.STREAMABLE_HTTP,
                McpConnectionType.SSE -> {
                    executeHttpRpc(config, initPayload).getOrElse { return@withContext Result.failure(it) }
                    executeHttpRpc(config, listPayload).map { resp -> parseToolsList(resp) }
                }
            }
        }

    suspend fun callTool(
        config: McpServerConfig,
        toolName: String,
        arguments: JsonObject
    ): Result<String> = withContext(Dispatchers.IO) {
        val payload = buildRpc("tools/call", buildJsonObject {
            put("name", toolName)
            put("arguments", arguments)
        })

        when (config.connectionType) {
            McpConnectionType.BUILTIN -> Result.failure(IllegalStateException("Built-in handled locally"))
            McpConnectionType.STDIO -> executeStdioBatch(config, listOf(payload))
                .map { responses -> extractCallResult(responses.lastOrNull()) }

            McpConnectionType.HTTP,
            McpConnectionType.STREAMABLE_HTTP,
            McpConnectionType.SSE -> executeHttpRpc(config, payload)
                .map { resp -> extractCallResult(resp) }
        }
    }

    private suspend fun executeStdioBatch(
        config: McpServerConfig,
        requests: List<String>
    ): Result<List<JsonObject>> = withTimeoutOrNull(20_000L) {
        runCatching {
            val parts = config.endpointOrCommand.trim().split(Regex("\\s+"))
            if (parts.isEmpty() || parts[0].isBlank()) error("Empty STDIO command")

            val pb = ProcessBuilder(parts).apply {
                redirectErrorStream(false)
                environment().putAll(config.envVars)
            }
            val process = pb.start()
            try {
                process.outputStream.bufferedWriter().use { writer ->
                    requests.forEach { req ->
                        writer.write(req)
                        writer.newLine()
                    }
                    writer.flush()
                }
                val lines = process.inputStream.bufferedReader().readLines()
                process.waitFor()
                lines.mapNotNull { line ->
                    runCatching { json.parseToJsonElement(line).jsonObject }.getOrNull()
                }
            } finally {
                process.destroyForcibly()
            }
        }
    } ?: Result.failure(IllegalStateException("STDIO MCP server timed out"))

    private fun executeHttpRpc(config: McpServerConfig, bodyJson: String): Result<JsonObject> {
        return runCatching {
            val builder = Request.Builder()
                .url(config.endpointOrCommand.trim())
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .post(bodyJson.toRequestBody("application/json".toMediaType()))

            getAuthHeader(config.id)?.let { token ->
                val value = if (token.startsWith("Bearer ", ignoreCase = true)) token else "Bearer $token"
                builder.header("Authorization", value)
            }

            httpClient.newCall(builder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code}: ${raw.take(200)}")
                }
                // Handle SSE "data: {...}" or plain JSON response
                val jsonPayload = if (raw.contains("data:")) {
                    raw.lineSequence()
                        .filter { it.startsWith("data:") }
                        .map { it.removePrefix("data:").trim() }
                        .lastOrNull { it.startsWith("{") }
                        ?: raw
                } else {
                    raw
                }
                val parsed = json.parseToJsonElement(jsonPayload).jsonObject
                parsed["error"]?.let { errObj ->
                    error("MCP RPC Error: $errObj")
                }
                parsed
            }
        }
    }

    private fun parseToolsList(rpcResponse: JsonObject?): List<McpToolDefinition> {
        val toolsArray = rpcResponse?.get("result")?.jsonObject?.get("tools")?.jsonArray ?: return emptyList()
        return toolsArray.mapNotNull { el ->
            val obj = el.jsonObject
            val name = obj["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val desc = obj["description"]?.jsonPrimitive?.content.orEmpty()
            val schema = obj["inputSchema"]?.toString() ?: "{}"
            McpToolDefinition(name = name, description = desc, inputSchemaJson = schema)
        }
    }

    private fun extractCallResult(rpcResponse: JsonObject?): String {
        val resultObj = rpcResponse?.get("result")?.jsonObject ?: return "No result"
        val content = resultObj["content"]?.jsonArray
        if (content != null && content.isNotEmpty()) {
            return content.joinToString("\n") { item ->
                item.jsonObject["text"]?.jsonPrimitive?.content ?: item.toString()
            }
        }
        return resultObj.toString()
    }

    private fun buildRpc(method: String, params: JsonObject): String {
        return buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", rpcId.getAndIncrement())
            put("method", method)
            put("params", params)
        }.toString()
    }
}
