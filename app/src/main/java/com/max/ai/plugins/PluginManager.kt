package com.max.ai.plugins

import android.content.Context
import com.max.ai.core.ActivityLogManager
import com.max.ai.core.LogSeverity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class PluginManifest(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val permissions: List<String> = emptyList(),
    val mcpTools: List<String> = emptyList(),
    val enabled: Boolean = false,
    val approvedByUser: Boolean = false
)

class PluginManager(
    context: Context,
    private val logManager: ActivityLogManager
) {
    private val pluginsDir = File(context.filesDir, "plugins").apply { mkdirs() }
    private val registryFile = File(pluginsDir, "registry.json")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    private val _plugins = MutableStateFlow<List<PluginManifest>>(loadRegistry())
    val plugins: StateFlow<List<PluginManifest>> = _plugins.asStateFlow()

    private val _pluginLogs = MutableStateFlow<List<String>>(emptyList())
    val pluginLogs: StateFlow<List<String>> = _pluginLogs.asStateFlow()

    fun installFromJson(manifestJson: String): Result<PluginManifest> {
        return runCatching {
            val parsed = json.decodeFromString<PluginManifest>(manifestJson)
            // Enforce least-privilege: newly installed plugins start disabled until user approves permissions
            val safePlugin = parsed.copy(enabled = false, approvedByUser = parsed.permissions.isEmpty())
            val updated = _plugins.value.filterNot { it.id == safePlugin.id } + safePlugin
            _plugins.value = updated
            saveRegistry(updated)
            appendLog("Installed plugin ${safePlugin.name} v${safePlugin.version} (disabled by default)")
            logManager.log("PluginManager", "Installed ${safePlugin.name}", LogSeverity.INFO)
            safePlugin
        }.onFailure { err ->
            appendLog("Install error: ${err.localizedMessage}")
            logManager.log("PluginManager", "Plugin install failed", LogSeverity.ERROR, err.localizedMessage.orEmpty())
        }
    }

    fun approveAndToggle(pluginId: String, enable: Boolean) {
        val updated = _plugins.value.map { p ->
            if (p.id == pluginId) {
                p.copy(enabled = enable, approvedByUser = if (enable) true else p.approvedByUser)
            } else p
        }
        _plugins.value = updated
        saveRegistry(updated)
        val target = updated.firstOrNull { it.id == pluginId }
        if (target != null) {
            appendLog("${if (enable) "Enabled" else "Disabled"} ${target.name}")
            logManager.log("PluginManager", "${if (enable) "Enabled" else "Disabled"} ${target.name}", LogSeverity.INFO)
        }
    }

    fun reloadPlugin(pluginId: String) {
        _plugins.value = loadRegistry()
        val p = _plugins.value.firstOrNull { it.id == pluginId }
        appendLog("Reloaded ${p?.name ?: pluginId}")
    }

    fun uninstallPlugin(pluginId: String) {
        val target = _plugins.value.firstOrNull { it.id == pluginId } ?: return
        val updated = _plugins.value.filterNot { it.id == pluginId }
        _plugins.value = updated
        saveRegistry(updated)
        appendLog("Uninstalled ${target.name}")
        logManager.log("PluginManager", "Uninstalled ${target.name}", LogSeverity.WARNING)
    }

    private fun appendLog(line: String) {
        _pluginLogs.value = (listOf(line) + _pluginLogs.value).take(50)
    }

    private fun loadRegistry(): List<PluginManifest> {
        if (!registryFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<PluginManifest>>(registryFile.readText())
        }.getOrDefault(emptyList())
    }

    private fun saveRegistry(list: List<PluginManifest>) {
        runCatching { registryFile.writeText(json.encodeToString(list)) }
    }
}
