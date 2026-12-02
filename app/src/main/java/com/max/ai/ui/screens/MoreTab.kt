package com.max.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.max.ai.agent.AgentMode
import com.max.ai.auth.AuthStatus
import com.max.ai.bridge.BridgeStatus
import com.max.ai.core.PermissionSnapshot
import com.max.ai.env.EnvRunState
import com.max.ai.env.LinuxEnvironmentStatus
import com.max.ai.env.UbuntuStatus
import com.max.ai.mcp.McpHealthStatus
import com.max.ai.mcp.McpServerRuntimeState
import com.max.ai.ui.theme.MaxColors

@Composable
fun MoreTab(
    selectedMode: AgentMode,
    isTtsEnabled: Boolean,
    authStatus: AuthStatus,
    bridgeStatus: BridgeStatus,
    linuxStatus: LinuxEnvironmentStatus,
    ubuntuStatus: UbuntuStatus,
    mcpServers: List<McpServerRuntimeState>,
    permissions: PermissionSnapshot,
    activeTasksCount: Int,
    activePluginsCount: Int,
    logsCount: Int,
    onModeSelected: (AgentMode) -> Unit,
    onToggleTts: () -> Unit,
    onOpenAntigravityAccount: () -> Unit,
    onNavigateRoute: (MoreRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val onlineMcpCount = mcpServers.count { it.status == McpHealthStatus.ONLINE }
    var showAboutDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = "Settings & Tools",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MaxColors.TextPrimary,
            modifier = Modifier.padding(start = 4.dp, bottom = 12.dp)
        )

        // Group 1: Voice & Routing Preferences
        MaxGroupedCard {
            MaxToggleRow(
                icon = Icons.Rounded.VolumeUp,
                tint = MaxColors.OfflineEmerald,
                title = "Voice Output (TTS)",
                checked = isTtsEnabled,
                onCheckedChange = { onToggleTts() }
            )
            IndentedDivider()
            MaxChevronRow(
                icon = Icons.Rounded.Tune,
                tint = MaxColors.OnlineCyan,
                title = "Execution Mode",
                value = selectedMode.label,
                valueDotColor = when (selectedMode) {
                    AgentMode.OFFLINE -> MaxColors.OfflineEmerald
                    AgentMode.ONLINE -> MaxColors.OnlineCyan
                    AgentMode.AUTO -> MaxColors.OnlineViolet
                },
                onClick = {
                    val modes = AgentMode.entries
                    val next = modes[(modes.indexOf(selectedMode) + 1) % modes.size]
                    onModeSelected(next)
                }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Group 2: Max Ai Core & Automation
        MaxGroupedCard {
            MaxChevronRow(
                icon = Icons.Rounded.Dashboard,
                tint = MaxColors.ActionAmber,
                title = "Developer Dashboard",
                value = "Overview",
                onClick = { onNavigateRoute(MoreRoute.DASHBOARD) }
            )
            IndentedDivider()
            MaxChevronRow(
                icon = Icons.Rounded.GraphicEq,
                tint = MaxColors.OfflineEmerald,
                title = "Jarvis & Tasks",
                value = if (activeTasksCount > 0) "$activeTasksCount running" else "Ready",
                valueDotColor = MaxColors.OfflineEmerald,
                onClick = { onNavigateRoute(MoreRoute.JARVIS) }
            )
            IndentedDivider()
            MaxChevronRow(
                icon = Icons.Rounded.PhoneAndroid,
                tint = MaxColors.OnlineCyan,
                title = "Android Automation",
                value = if (permissions.accessibilityEnabled) "Active" else "Setup",
                valueDotColor = if (permissions.accessibilityEnabled) MaxColors.OfflineEmerald else MaxColors.ActionAmber,
                onClick = { onNavigateRoute(MoreRoute.AUTOMATION) }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Group 3: Environments, MCP & Extensions
        MaxGroupedCard {
            MaxChevronRow(
                icon = Icons.Rounded.Terminal,
                tint = MaxColors.OfflineEmerald,
                title = "Linux Environment",
                value = linuxStatus.runState.label,
                valueDotColor = when (linuxStatus.runState) {
                    EnvRunState.RUNNING -> MaxColors.OfflineEmerald
                    EnvRunState.ERROR -> MaxColors.ErrorRose
                    else -> MaxColors.TextMuted
                },
                onClick = { onNavigateRoute(MoreRoute.LINUX) }
            )
            IndentedDivider()
            MaxChevronRow(
                icon = Icons.Rounded.Terminal,
                tint = MaxColors.OnlineViolet,
                title = "Ubuntu Manager",
                value = ubuntuStatus.runState.label,
                valueDotColor = when (ubuntuStatus.runState) {
                    EnvRunState.RUNNING -> MaxColors.OfflineEmerald
                    EnvRunState.ERROR -> MaxColors.ErrorRose
                    else -> MaxColors.TextMuted
                },
                onClick = { onNavigateRoute(MoreRoute.UBUNTU) }
            )
            IndentedDivider()
            MaxChevronRow(
                icon = Icons.Rounded.Hub,
                tint = MaxColors.OnlineCyan,
                title = "MCP Servers",
                value = "$onlineMcpCount/${mcpServers.size} online",
                valueDotColor = if (onlineMcpCount > 0) MaxColors.OfflineEmerald else MaxColors.TextMuted,
                onClick = { onNavigateRoute(MoreRoute.MCP_DASHBOARD) }
            )
            IndentedDivider()
            MaxChevronRow(
                icon = Icons.Rounded.Extension,
                tint = MaxColors.OnlineViolet,
                title = "Plugin Manager",
                value = "$activePluginsCount active",
                onClick = { onNavigateRoute(MoreRoute.PLUGINS) }
            )
            IndentedDivider()
            MaxChevronRow(
                icon = Icons.Rounded.ListAlt,
                tint = MaxColors.TextMuted,
                title = "Activity & Logs",
                value = "$logsCount events",
                onClick = { onNavigateRoute(MoreRoute.LOGS) }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Group 4: Antigravity Account & Core Info
        val (agyText, agyColor) = when (authStatus) {
            is AuthStatus.Ready -> "Ready" to MaxColors.OfflineEmerald
            is AuthStatus.SigningIn -> "Signing in" to MaxColors.ActionAmber
            is AuthStatus.Error -> "Error" to MaxColors.ErrorRose
            is AuthStatus.SignedOut -> "Sign in" to MaxColors.TextMuted
        }
        MaxGroupedCard {
            MaxChevronRow(
                icon = Icons.Rounded.Psychology,
                tint = MaxColors.OnlineCyan,
                title = "Antigravity Account",
                value = agyText,
                valueDotColor = agyColor,
                onClick = onOpenAntigravityAccount
            )
            IndentedDivider()
            val (bridgeText, bridgeColor) = when (bridgeStatus) {
                is BridgeStatus.Running -> "127.0.0.1:${bridgeStatus.port}" to MaxColors.OfflineEmerald
                is BridgeStatus.Starting -> "Starting" to MaxColors.ActionAmber
                is BridgeStatus.Error -> "Error" to MaxColors.ErrorRose
                is BridgeStatus.Stopped -> "Stopped" to MaxColors.TextMuted
            }
            MaxChevronRow(
                icon = Icons.Rounded.Hub,
                tint = MaxColors.OfflineEmerald,
                title = "Go Local Bridge",
                value = bridgeText,
                valueDotColor = bridgeColor,
                onClick = { onNavigateRoute(MoreRoute.DASHBOARD) }
            )
            IndentedDivider()
            MaxChevronRow(
                icon = Icons.Rounded.AutoAwesome,
                tint = MaxColors.OfflineEmerald,
                title = "About Max Ai",
                value = "v1.3.2",
                onClick = { showAboutDialog = true }
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = MaxColors.SurfaceGlass,
            title = { Text("Max Ai", color = MaxColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Package: com.max.ai", color = MaxColors.TextMuted, fontSize = 13.sp)
                    Text("Version: 1.3.2", color = MaxColors.TextMuted, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Offline-first Android AI Voice Assistant with inbuilt Antigravity runtime, Go Local Bridge, Linux/Ubuntu managers, MCP servers, and Android automation.",
                        color = MaxColors.TextPrimary,
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun MaxGroupedCard(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaxColors.SurfaceGlass)
            .border(1.dp, MaxColors.BorderSubtle, shape)
    ) {
        content()
    }
}

@Composable
private fun IndentedDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 60.dp),
        thickness = 0.6.dp,
        color = MaxColors.BorderSubtle.copy(alpha = 0.7f)
    )
}

@Composable
private fun MaxIconBadge(icon: ImageVector, tint: Color) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(tint.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun MaxChevronRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    value: String? = null,
    valueDotColor: Color? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MaxIconBadge(icon, tint)
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            color = MaxColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!value.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            if (valueDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(valueDotColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = value,
                color = MaxColors.TextMuted,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 130.dp)
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaxColors.TextMuted.copy(alpha = 0.55f),
            modifier = Modifier
                .padding(start = 4.dp)
                .size(20.dp)
        )
    }
}

@Composable
private fun MaxToggleRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .heightIn(min = 56.dp)
            .padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MaxIconBadge(icon, tint)
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            color = MaxColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaxColors.ObsidianBg,
                checkedTrackColor = MaxColors.OfflineEmerald
            )
        )
    }
}
