package com.max.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.max.ai.mcp.McpConnectionType
import com.max.ai.mcp.McpHealthStatus
import com.max.ai.mcp.McpRequestLog
import com.max.ai.mcp.McpServerManager
import com.max.ai.mcp.McpServerRuntimeState
import com.max.ai.ui.theme.MaxColors
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

@Composable
fun McpDashboardScreen(
    servers: List<McpServerRuntimeState>,
    mcpManager: McpServerManager,
    onSelectServer: (String) -> Unit,
    onBack: () -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }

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
            BoxWithBackTitle("MCP Servers", onBack, Modifier.weight(1f))
            IconButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Rounded.Add, contentDescription = "Add MCP Server", tint = MaxColors.OfflineEmerald)
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(servers, key = { it.config.id }) { srv ->
                val statusColor = when (srv.status) {
                    McpHealthStatus.ONLINE -> MaxColors.OfflineEmerald
                    McpHealthStatus.CONNECTING -> MaxColors.OnlineCyan
                    McpHealthStatus.ERROR -> MaxColors.ErrorRose
                    McpHealthStatus.OFFLINE -> MaxColors.TextMuted
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaxColors.SurfaceGlass)
                        .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(16.dp))
                        .clickable { onSelectServer(srv.config.id) }
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Hub, contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(srv.config.name, color = MaxColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "${srv.config.connectionType.label} • ${srv.tools.size} tools • ${srv.status.label}",
                                color = statusColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Switch(
                            checked = srv.config.enabled,
                            onCheckedChange = { mcpManager.toggleServerEnabled(srv.config.id, it) }
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(srv.config.description, color = MaxColors.TextMuted, fontSize = 12.sp)
                    if (!srv.lastError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(srv.lastError, color = MaxColors.ErrorRose, fontSize = 11.sp)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { mcpManager.testConnection(srv.config.id) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Test Connection", fontSize = 12.sp) }
                        OutlinedButton(
                            onClick = { onSelectServer(srv.config.id) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Details & Tools", fontSize = 12.sp) }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showAddDialog) {
        AddMcpServerDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, desc, type, endpoint, auth ->
                mcpManager.addOrUpdateCustomServer(
                    name = name,
                    description = desc,
                    connectionType = type,
                    endpointOrCommand = endpoint,
                    authHeader = auth
                )
                showAddDialog = false
            }
        )
    }
}

@Composable
fun McpServerDetailScreen(
    server: McpServerRuntimeState,
    requestLogs: List<McpRequestLog>,
    mcpManager: McpServerManager,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var lastToolOutput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        ScreenTopBar(title = server.config.name, onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaxColors.SurfaceGlass)
                .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Text("Type: ${server.config.connectionType.label}", color = MaxColors.OnlineCyan, fontSize = 12.sp)
            Text("Endpoint/Cmd: ${server.config.endpointOrCommand}", color = MaxColors.TextMuted, fontSize = 12.sp)
            Text(
                text = "Auth Secret: ${if (server.hasAuthHeaderConfigured) "Configured (masked)" else "None"}",
                color = MaxColors.TextMuted,
                fontSize = 12.sp
            )
            if (!server.lastError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text("Last Error: ${server.lastError}", color = MaxColors.ErrorRose, fontSize = 12.sp)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { mcpManager.testConnection(server.config.id) },
                    modifier = Modifier.weight(1f)
                ) { Text("Test / Refresh") }
                if (!server.config.isBuiltIn) {
                    OutlinedButton(
                        onClick = {
                            mcpManager.removeCustomServer(server.config.id)
                            onBack()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Remove", color = MaxColors.ErrorRose) }
                }
            }
        }

        if (lastToolOutput.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = lastToolOutput,
                color = MaxColors.OfflineEmerald,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaxColors.SurfaceGlass)
                    .padding(12.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text("Available Tools (${server.tools.size})", color = MaxColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))

        server.tools.forEach { tool ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaxColors.SurfaceGlass)
                    .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tool.name, color = MaxColors.OfflineEmerald, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        scope.launch {
                            val res = mcpManager.callTool(server.config.id, tool.name, JsonObject(emptyMap()))
                            lastToolOutput = res.fold(
                                onSuccess = { "${tool.name}:\n$it" },
                                onFailure = { "${tool.name} error:\n${it.localizedMessage}" }
                            )
                        }
                    }) { Text("Run") }
                }
                Text(tool.description, color = MaxColors.TextMuted, fontSize = 12.sp)
                Text(tool.inputSchemaJson, color = MaxColors.TextMuted.copy(alpha = 0.7f), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
        }

        val serverLogs = requestLogs.filter { it.serverId == server.config.id }
        if (serverLogs.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text("Recent Requests", color = MaxColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            serverLogs.take(10).forEach { log ->
                Text(
                    text = "[${if (log.success) "OK" else "ERR"}] ${log.method}: ${log.summary}",
                    color = if (log.success) MaxColors.OfflineEmerald else MaxColors.ErrorRose,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun BoxWithBackTitle(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        ScreenTopBar(title = title, onBack = onBack)
    }
}

@Composable
private fun AddMcpServerDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, McpConnectionType, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var endpoint by remember { mutableStateOf("") }
    var auth by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(McpConnectionType.HTTP) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaxColors.SurfaceGlass,
        title = { Text("Add Custom MCP Server", color = MaxColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(McpConnectionType.HTTP, McpConnectionType.SSE, McpConnectionType.STDIO).forEach { t ->
                        OutlinedButton(
                            onClick = { type = t },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (type == t) MaxColors.OnlineCyan.copy(alpha = 0.2f) else MaxColors.SurfaceCard
                            )
                        ) { Text(t.label, fontSize = 11.sp) }
                    }
                }
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    label = { Text(if (type == McpConnectionType.STDIO) "Command" else "Endpoint URL") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = auth,
                    onValueChange = { auth = it },
                    label = { Text("Bearer Token (optional)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank() && endpoint.isNotBlank()) {
                    onSave(name, desc, type, endpoint, auth)
                }
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
