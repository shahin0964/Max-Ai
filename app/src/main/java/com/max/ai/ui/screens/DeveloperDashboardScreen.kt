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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.max.ai.auth.AuthStatus
import com.max.ai.core.ActivityLogEntry
import com.max.ai.core.LogSeverity
import com.max.ai.core.PermissionSnapshot
import com.max.ai.env.EnvRunState
import com.max.ai.env.LinuxEnvironmentStatus
import com.max.ai.env.TerminalSession
import com.max.ai.env.UbuntuStatus
import com.max.ai.jarvis.BackgroundTaskStatus
import com.max.ai.jarvis.ManagedTask
import com.max.ai.mcp.McpHealthStatus
import com.max.ai.mcp.McpServerRuntimeState
import com.max.ai.plugins.PluginManifest
import com.max.ai.ui.theme.MaxColors

enum class MoreRoute {
    HUB,
    DASHBOARD,
    LINUX,
    UBUNTU,
    MCP_DASHBOARD,
    MCP_DETAIL,
    AUTOMATION,
    JARVIS,
    PLUGINS,
    LOGS
}

@Composable
fun DeveloperDashboardScreen(
    linuxStatus: LinuxEnvironmentStatus,
    ubuntuStatus: UbuntuStatus,
    mcpServers: List<McpServerRuntimeState>,
    terminalSessions: List<TerminalSession>,
    authStatus: AuthStatus,
    plugins: List<PluginManifest>,
    tasks: List<ManagedTask>,
    permissions: PermissionSnapshot,
    logs: List<ActivityLogEntry>,
    onBack: () -> Unit,
    onNavigate: (MoreRoute) -> Unit
) {
    val onlineMcp = mcpServers.count { it.status == McpHealthStatus.ONLINE }
    val runningTasks = tasks.count { it.status == BackgroundTaskStatus.RUNNING }
    val enabledPlugins = plugins.count { it.enabled }
    val totalStorageMb = (linuxStatus.storageBytes + ubuntuStatus.storageBytes) / (1024 * 1024)
    val errorCount = logs.count { it.severity == LogSeverity.ERROR }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        ScreenTopBar(title = "Developer Dashboard", onBack = onBack)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashCard(
                icon = Icons.Rounded.Terminal,
                title = "Linux Env",
                value = linuxStatus.runState.label,
                sub = linuxStatus.activeKind.title.substringBefore(" "),
                accent = if (linuxStatus.runState == EnvRunState.RUNNING) MaxColors.OfflineEmerald else MaxColors.OnlineCyan,
                onClick = { onNavigate(MoreRoute.LINUX) },
                modifier = Modifier.weight(1f)
            )
            DashCard(
                icon = Icons.Rounded.Terminal,
                title = "Ubuntu",
                value = ubuntuStatus.runState.label,
                sub = if (ubuntuStatus.isRootedChrootMode) "Rooted Chroot" else "PRoot",
                accent = if (ubuntuStatus.runState == EnvRunState.RUNNING) MaxColors.OfflineEmerald else MaxColors.OnlineViolet,
                onClick = { onNavigate(MoreRoute.UBUNTU) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashCard(
                icon = Icons.Rounded.Hub,
                title = "MCP Servers",
                value = "$onlineMcp / ${mcpServers.size} Online",
                sub = "${mcpServers.sumOf { it.tools.size }} tools",
                accent = MaxColors.OnlineCyan,
                onClick = { onNavigate(MoreRoute.MCP_DASHBOARD) },
                modifier = Modifier.weight(1f)
            )
            DashCard(
                icon = Icons.Rounded.PhoneAndroid,
                title = "Automation",
                value = if (permissions.accessibilityEnabled) "Ready" else "Setup Needed",
                sub = "Shizuku: ${if (permissions.shizukuInstalled) "Yes" else "No"}",
                accent = if (permissions.accessibilityEnabled) MaxColors.OfflineEmerald else MaxColors.ActionAmber,
                onClick = { onNavigate(MoreRoute.AUTOMATION) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashCard(
                icon = Icons.Rounded.GraphicEq,
                title = "Jarvis & Tasks",
                value = "$runningTasks Running",
                sub = "${tasks.size} total tasks",
                accent = MaxColors.OfflineEmerald,
                onClick = { onNavigate(MoreRoute.JARVIS) },
                modifier = Modifier.weight(1f)
            )
            DashCard(
                icon = Icons.Rounded.Extension,
                title = "Plugins",
                value = "$enabledPlugins / ${plugins.size} Active",
                sub = "Sandboxed",
                accent = MaxColors.OnlineViolet,
                onClick = { onNavigate(MoreRoute.PLUGINS) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashCard(
                icon = Icons.Rounded.ListAlt,
                title = "Activity Logs",
                value = "${logs.size} Events",
                sub = "$errorCount errors",
                accent = if (errorCount > 0) MaxColors.ErrorRose else MaxColors.TextMuted,
                onClick = { onNavigate(MoreRoute.LOGS) },
                modifier = Modifier.weight(1f)
            )
            DashCard(
                icon = Icons.Rounded.Terminal,
                title = "System Health",
                value = "${totalStorageMb} MB Used",
                sub = "${terminalSessions.size} shells • ${if (authStatus is AuthStatus.Ready) "Agy Ready" else "Offline"}",
                accent = MaxColors.OfflineEmerald,
                onClick = { onNavigate(MoreRoute.LINUX) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
fun ScreenTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = MaxColors.TextPrimary
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            color = MaxColors.TextPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DashCard(
    icon: ImageVector,
    title: String,
    value: String,
    sub: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaxColors.SurfaceGlass)
            .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(title, color = MaxColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(value, color = MaxColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(2.dp))
        Text(sub, color = MaxColors.TextMuted, fontSize = 11.sp)
    }
}
