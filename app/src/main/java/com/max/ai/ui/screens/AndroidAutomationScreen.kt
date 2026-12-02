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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.max.ai.automation.MaxAccessibilityService
import com.max.ai.core.PermissionManager
import com.max.ai.core.PermissionSnapshot
import com.max.ai.mcp.McpServerManager
import com.max.ai.ui.theme.MaxColors
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

@Composable
fun AndroidAutomationScreen(
    permissions: PermissionSnapshot,
    permissionManager: PermissionManager,
    mcpManager: McpServerManager,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val foregroundApp by MaxAccessibilityService.foregroundPackage.collectAsState()
    val accessibilityConnected by MaxAccessibilityService.isConnected.collectAsState()
    var previewOutput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        ScreenTopBar(title = "Android Automation", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaxColors.SurfaceGlass)
                .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            StatusLine("Accessibility Service", permissions.accessibilityEnabled || accessibilityConnected)
            StatusLine("Shizuku Installed", permissions.shizukuInstalled)
            StatusLine("ADB Binary Detected", permissions.adbReachable)
            StatusLine("Root (su) Binary", permissions.rootSuPresent)
            Spacer(modifier = Modifier.height(6.dp))
            Text("Foreground App: $foregroundApp", color = MaxColors.OnlineCyan, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Note: Accessibility Service alone cannot perform privileged system/root operations or silent app uninstalls.",
                color = MaxColors.TextMuted,
                fontSize = 11.sp
            )

            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { permissionManager.openAccessibilitySettings() },
                    modifier = Modifier.weight(1f)
                ) { Text("Accessibility Settings") }
                OutlinedButton(
                    onClick = { permissionManager.refresh() },
                    modifier = Modifier.weight(1f)
                ) { Text("Refresh Status") }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val res = mcpManager.callTool("builtin_android_automation", "get_ui_tree", JsonObject(emptyMap()))
                            previewOutput = res.fold(onSuccess = { it }, onFailure = { it.localizedMessage.orEmpty() })
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Inspect UI Tree") }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val res = mcpManager.callTool("builtin_android_automation", "take_screenshot", JsonObject(emptyMap()))
                            previewOutput = res.fold(onSuccess = { it }, onFailure = { it.localizedMessage.orEmpty() })
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Screenshot") }
            }
        }

        if (previewOutput.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = previewOutput.take(2500),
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
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun StatusLine(label: String, enabled: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = MaxColors.TextPrimary, fontSize = 13.sp)
        Text(
            text = if (enabled) "Available" else "Unavailable",
            color = if (enabled) MaxColors.OfflineEmerald else MaxColors.TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
