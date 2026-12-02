package com.max.ai.bridge

import android.content.Context
import com.max.ai.auth.AgyRuntimeManager
import com.max.ai.core.ActivityLogManager
import com.max.ai.core.LogSeverity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

sealed interface BridgeStatus {
    data object Stopped : BridgeStatus
    data object Starting : BridgeStatus
    data class Running(val port: Int) : BridgeStatus
    data class Error(val message: String) : BridgeStatus
}

class MaxBridgeManager(
    private val context: Context,
    private val agyRuntime: AgyRuntimeManager,
    private val logManager: ActivityLogManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(130, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }
    private val authToken: String = generateToken()
    private var process: Process? = null

    private val bridgeBinary: File
        get() = File(context.applicationInfo.nativeLibraryDir, "libmaxbridge.so")

    private val agyBinary: File
        get() = File(context.applicationInfo.nativeLibraryDir, "libagy.so")

    private val _status = MutableStateFlow<BridgeStatus>(BridgeStatus.Stopped)
    val status: StateFlow<BridgeStatus> = _status.asStateFlow()

    fun isBinaryBundled(): Boolean = bridgeBinary.exists() && bridgeBinary.canExecute()

    fun start() {
        if (_status.value is BridgeStatus.Running || _status.value is BridgeStatus.Starting) return
        if (!isBinaryBundled()) {
            _status.value = BridgeStatus.Error("libmaxbridge.so not bundled")
            return
        }

        _status.value = BridgeStatus.Starting
        scope.launch {
            runCatching {
                val workspace = File(agyRuntime.agyHomeDir, "workspace").apply { mkdirs() }
                val tmpDir = File(context.cacheDir, "agy_tmp").apply { mkdirs() }
                val pb = ProcessBuilder(bridgeBinary.absolutePath).apply {
                    directory(workspace)
                    redirectErrorStream(true)
                    environment().apply {
                        put("MAX_BRIDGE_TOKEN", authToken)
                        put("MAX_BRIDGE_PORT", "0")
                        put("MAX_AGY_BIN", agyBinary.absolutePath)
                        put("MAX_WORKSPACE", workspace.absolutePath)
                        put("HOME", agyRuntime.agyHomeDir.absolutePath)
                        put("TMPDIR", tmpDir.absolutePath)
                        put("SSL_CERT_DIR", "/system/etc/security/cacerts")
                        put("GOMEMLIMIT", "1024MiB")
                    }
                }
                val proc = pb.start()
                process = proc

                proc.inputStream.bufferedReader().use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.startsWith("BRIDGE_PORT=")) {
                            val port = line.removePrefix("BRIDGE_PORT=").trim().toIntOrNull()
                            if (port != null && port > 0) {
                                _status.value = BridgeStatus.Running(port)
                                logManager.log("MaxBridge", "Go Bridge running on 127.0.0.1:$port", LogSeverity.SUCCESS)
                            }
                        }
                    }
                }

                val code = proc.waitFor()
                if (_status.value !is BridgeStatus.Stopped) {
                    _status.value = BridgeStatus.Error("Bridge exited ($code)")
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to start Go Bridge"
                _status.value = BridgeStatus.Error(msg)
                logManager.log("MaxBridge", "Start failed", LogSeverity.ERROR, msg)
            }
        }
    }

    fun stop() {
        _status.value = BridgeStatus.Stopped
        process?.destroyForcibly()
        process = null
        logManager.log("MaxBridge", "Go Bridge stopped", LogSeverity.INFO)
    }

    suspend fun sendChat(prompt: String, autoApproveTools: Boolean = true): Result<String>? {
        val current = _status.value as? BridgeStatus.Running ?: return null
        return withContext(Dispatchers.IO) {
            val payload = buildJsonObject {
                put("prompt", prompt)
                put("autoApproveTools", autoApproveTools)
            }.toString()

            val req = Request.Builder()
                .url("http://127.0.0.1:${current.port}/api/chat")
                .header("Authorization", "Bearer $authToken")
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    val obj = json.parseToJsonElement(raw).jsonObject
                    if (!resp.isSuccessful) {
                        val err = obj["error"]?.jsonPrimitive?.content ?: "HTTP ${resp.code}"
                        error(err)
                    }
                    obj["reply"]?.jsonPrimitive?.content ?: error("Empty reply from bridge")
                }
            }
        }
    }

    private fun generateToken(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
