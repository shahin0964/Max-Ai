package com.max.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.max.ai.plugins.PluginManager
import com.max.ai.plugins.PluginManifest
import com.max.ai.ui.theme.MaxColors

@Composable
fun PluginManagerScreen(
    plugins: List<PluginManifest>,
    pluginLogs: List<String>,
    pluginManager: PluginManager,
    onBack: () -> Unit
) {
    var showInstallDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(modifier = Modifier.weight(1f)) {
                ScreenTopBar(title = "Plugin Manager", onBack = onBack)
            }
            IconButton(onClick = { showInstallDialog = true }) {
                Icon(Icons.Rounded.Add, contentDescription = "Install Plugin", tint = MaxColors.OfflineEmerald)
            }
        }

        if (plugins.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaxColors.SurfaceGlass)
                    .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(16.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("No plugins installed", color = MaxColors.TextPrimary, fontWeight = FontWeight.Bold)
                Text("Tap + to install a plugin manifest JSON. Permissions require explicit approval.", color = MaxColors.TextMuted, fontSize = 12.sp)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(plugins, key = { it.id }) { plugin ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaxColors.SurfaceGlass)
                            .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${plugin.name} v${plugin.version}", color = MaxColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(plugin.description, color = MaxColors.TextMuted, fontSize = 12.sp)
                            }
                            Switch(
                                checked = plugin.enabled,
                                onCheckedChange = { pluginManager.approveAndToggle(plugin.id, it) }
                            )
                        }
                        if (plugin.permissions.isNotEmpty()) {
                            Text("Permissions: ${plugin.permissions.joinToString(", ")}", color = MaxColors.ActionAmber, fontSize = 11.sp)
                        }
                        if (plugin.mcpTools.isNotEmpty()) {
                            Text("MCP Tools: ${plugin.mcpTools.joinToString(", ")}", color = MaxColors.OnlineCyan, fontSize = 11.sp)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { pluginManager.reloadPlugin(plugin.id) }, modifier = Modifier.weight(1f)) {
                                Text("Reload", fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = { pluginManager.uninstallPlugin(plugin.id) }, modifier = Modifier.weight(1f)) {
                                Text("Uninstall", color = MaxColors.ErrorRose, fontSize = 12.sp)
                            }
                        }
                    }
                }
                if (pluginLogs.isNotEmpty()) {
                    item {
                        Text("Plugin Logs", color = MaxColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        pluginLogs.take(10).forEach { log ->
                            Text(log, color = MaxColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }

    if (showInstallDialog) {
        var jsonInput by remember {
            mutableStateOf("""{"id":"sample_ext","name":"Custom Extension","version":"1.0.0","description":"User extension","permissions":["notes.read"],"mcpTools":["custom_tool"]}""")
        }
        AlertDialog(
            onDismissRequest = { showInstallDialog = false },
            containerColor = MaxColors.SurfaceGlass,
            title = { Text("Install Plugin Manifest JSON", color = MaxColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    minLines = 4,
                    maxLines = 8
                )
            },
            confirmButton = {
                Button(onClick = {
                    pluginManager.installFromJson(jsonInput)
                    showInstallDialog = false
                }) { Text("Install") }
            },
            dismissButton = {
                TextButton(onClick = { showInstallDialog = false }) { Text("Cancel") }
            }
        )
    }
}
