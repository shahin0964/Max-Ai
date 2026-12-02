package com.max.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.max.ai.agent.AgentMode
import com.max.ai.auth.AuthStatus
import com.max.ai.ui.theme.MaxColors

@Composable
fun MoreTab(
    selectedMode: AgentMode,
    isTtsEnabled: Boolean,
    authStatus: AuthStatus,
    onModeSelected: (AgentMode) -> Unit,
    onToggleTts: () -> Unit,
    onOpenAntigravityAccount: () -> Unit,
    onNavigateRoute: (MoreRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "More",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MaxColors.TextPrimary
        )
        Text(
            text = "Settings, Max Ai Core & Antigravity Engine",
            fontSize = 12.sp,
            color = MaxColors.TextMuted
        )

        Spacer(modifier = Modifier.height(16.dp))

        // 1. Settings Section
        SectionLabel("SETTINGS")
        GroupedCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconBox(Icons.Rounded.VolumeUp, MaxColors.OfflineEmerald)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Voice Output (TTS)", color = MaxColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("Speak Max Ai replies aloud", color = MaxColors.TextMuted, fontSize = 12.sp)
                }
                Switch(
                    checked = isTtsEnabled,
                    onCheckedChange = { onToggleTts() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaxColors.ObsidianBg,
                        checkedTrackColor = MaxColors.OfflineEmerald
                    )
                )
            }

            HorizontalDivider(color = MaxColors.BorderSubtle)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBox(Icons.Rounded.Settings, MaxColors.OnlineCyan)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Execution Mode", color = MaxColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Choose Offline-first, Online, or Auto routing", color = MaxColors.TextMuted, fontSize = 12.sp)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AgentMode.entries.forEach { mode ->
                        val active = mode == selectedMode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) MaxColors.OnlineCyan.copy(alpha = 0.18f) else MaxColors.SurfaceCard)
                                .border(
                                    1.dp,
                                    if (active) MaxColors.OnlineCyan else MaxColors.BorderSubtle,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onModeSelected(mode) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                color = if (active) MaxColors.OnlineCyan else MaxColors.TextMuted,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 2. Max Ai Section
        SectionLabel("MAX AI")
        GroupedCard {
            MoreInfoRow(
                icon = Icons.Rounded.AutoAwesome,
                tint = MaxColors.OfflineEmerald,
                title = "Max Ai Core",
                subtitle = "Offline Voice + Device Actions (v1.3.0)",
                trailingText = "com.max.ai"
            )
            HorizontalDivider(color = MaxColors.BorderSubtle)
            MoreNavRow(
                icon = Icons.Rounded.Bolt,
                tint = MaxColors.ActionAmber,
                title = "Developer Dashboard",
                subtitle = "System health, storage & module status",
                onClick = { onNavigateRoute(MoreRoute.DASHBOARD) }
            )
            HorizontalDivider(color = MaxColors.BorderSubtle)
            MoreNavRow(
                icon = Icons.Rounded.VolumeUp,
                tint = MaxColors.OfflineEmerald,
                title = "Jarvis & Tasks",
                subtitle = "Hands-free, wake phrase & background tasks",
                onClick = { onNavigateRoute(MoreRoute.JARVIS) }
            )
            HorizontalDivider(color = MaxColors.BorderSubtle)
            MoreNavRow(
                icon = Icons.Rounded.PhoneAndroid,
                tint = MaxColors.OnlineCyan,
                title = "Android Automation",
                subtitle = "Accessibility, Shizuku, ADB & Root status",
                onClick = { onNavigateRoute(MoreRoute.AUTOMATION) }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 3. Environment & MCP Section
        SectionLabel("ENVIRONMENT & MCP")
        GroupedCard {
            MoreNavRow(
                icon = Icons.Rounded.Terminal,
                tint = MaxColors.OfflineEmerald,
                title = "Linux Environment",
                subtitle = "Termux userspace, pkg/apt & terminal",
                onClick = { onNavigateRoute(MoreRoute.LINUX) }
            )
            HorizontalDivider(color = MaxColors.BorderSubtle)
            MoreNavRow(
                icon = Icons.Rounded.Terminal,
                tint = MaxColors.OnlineViolet,
                title = "Ubuntu Manager",
                subtitle = "Rootless PRoot & optional rooted chroot",
                onClick = { onNavigateRoute(MoreRoute.UBUNTU) }
            )
            HorizontalDivider(color = MaxColors.BorderSubtle)
            MoreNavRow(
                icon = Icons.Rounded.Hub,
                tint = MaxColors.OnlineCyan,
                title = "MCP Servers",
                subtitle = "Built-in & custom STDIO / HTTP / SSE servers",
                onClick = { onNavigateRoute(MoreRoute.MCP_DASHBOARD) }
            )
            HorizontalDivider(color = MaxColors.BorderSubtle)
            MoreNavRow(
                icon = Icons.Rounded.Extension,
                tint = MaxColors.OnlineViolet,
                title = "Plugin Manager",
                subtitle = "Sandboxed extensions & tool permissions",
                onClick = { onNavigateRoute(MoreRoute.PLUGINS) }
            )
            HorizontalDivider(color = MaxColors.BorderSubtle)
            MoreNavRow(
                icon = Icons.Rounded.ListAlt,
                tint = MaxColors.TextMuted,
                title = "Activity & Logs",
                subtitle = "System events, errors & task history",
                onClick = { onNavigateRoute(MoreRoute.LOGS) }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 3. Antigravity Section
        SectionLabel("ANTIGRAVITY")
        val (statusText, statusTint) = when (authStatus) {
            is AuthStatus.Ready -> "Ready" to MaxColors.OfflineEmerald
            is AuthStatus.SigningIn -> "Signing in..." to MaxColors.ActionAmber
            is AuthStatus.Error -> "Auth Error" to MaxColors.ErrorRose
            is AuthStatus.SignedOut -> "Sign in required" to MaxColors.TextMuted
        }
        GroupedCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAntigravityAccount)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconBox(
                    if (authStatus is AuthStatus.Ready) Icons.Rounded.CheckCircle else Icons.Rounded.Psychology,
                    statusTint
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Account & CLI", color = MaxColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("Inbuilt Antigravity (libagy.so)", color = MaxColors.TextMuted, fontSize = 12.sp)
                }
                Text(
                    text = statusText,
                    color = statusTint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaxColors.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = MaxColors.TextMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
    )
}

@Composable
private fun GroupedCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaxColors.SurfaceGlass)
            .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(18.dp))
    ) {
        content()
    }
}

@Composable
private fun IconBox(icon: ImageVector, tint: Color) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun MoreInfoRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    trailingText: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBox(icon, tint)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = MaxColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = MaxColors.TextMuted, fontSize = 12.sp)
        }
        Text(trailingText, color = MaxColors.TextMuted, fontSize = 12.sp)
    }
}

@Composable
private fun MoreNavRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBox(icon, tint)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = MaxColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = MaxColors.TextMuted, fontSize = 12.sp)
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaxColors.TextMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}
