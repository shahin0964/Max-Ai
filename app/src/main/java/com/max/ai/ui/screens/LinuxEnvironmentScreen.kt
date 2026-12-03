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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.max.ai.env.EnvRunState
import com.max.ai.env.EnvironmentKind
import com.max.ai.env.LinuxBootstrapManager
import com.max.ai.env.LinuxEnvironmentStatus
import com.max.ai.env.TerminalManager
import com.max.ai.env.TerminalSession
import com.max.ai.ui.theme.MaxColors
import kotlinx.coroutines.launch

@Composable
fun LinuxEnvironmentScreen(
    status: LinuxEnvironmentStatus,
    terminalSessions: List<TerminalSession>,
    linuxManager: LinuxBootstrapManager,
    terminalManager: TerminalManager,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var cmdInput by remember { mutableStateOf("uname -a && pwd") }
    var pkgInput by remember { mutableStateOf("pkg update") }
    var activeSessionId by remember { mutableStateOf(terminalSessions.firstOrNull()?.id) }

    val activeSession = terminalSessions.firstOrNull { it.id == activeSessionId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        ScreenTopBar(title = "Linux Environment", onBack = onBack)

        // Status Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaxColors.SurfaceGlass)
                .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Text(status.activeKind.title, color = MaxColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(status.activeKind.subtitle, color = MaxColors.TextMuted, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "State: ${status.runState.label} • Storage: ${status.storageBytes / (1024 * 1024)} MB",
                color = MaxColors.OfflineEmerald,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(status.statusMessage, color = MaxColors.TextMuted, fontSize = 12.sp)

            if (status.runState == EnvRunState.INSTALLING) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { status.installProgress },
                    color = MaxColors.OnlineCyan,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (!status.lastError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(status.lastError, color = MaxColors.ErrorRose, fontSize = 12.sp)
            }
            if (status.installedTools.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Tools: ${status.installedTools.joinToString(", ")}",
                    color = MaxColors.OnlineCyan,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            if (status.runState == EnvRunState.NOT_INSTALLED) {
                                linuxManager.installBootstrap()
                            } else {
                                linuxManager.startEnvironment()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaxColors.OfflineEmerald, contentColor = MaxColors.ObsidianBg),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (status.runState == EnvRunState.NOT_INSTALLED) "Install Bootstrap" else "Start / Test")
                }
                OutlinedButton(
                    onClick = { linuxManager.stopEnvironment() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Stop")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { scope.launch { linuxManager.repairEnvironment() } },
                    modifier = Modifier.weight(1f)
                ) { Text("Repair") }
                OutlinedButton(
                    onClick = { scope.launch { linuxManager.createBackup() } },
                    modifier = Modifier.weight(1f)
                ) { Text("Backup") }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Package Manager Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaxColors.SurfaceGlass)
                .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Text("Package Manager (apt / pkg)", color = MaxColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = pkgInput,
                onValueChange = { pkgInput = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    scope.launch {
                        val sid = activeSessionId ?: terminalManager.createSession(
                            "Linux Shell",
                            if (status.runState == EnvRunState.RUNNING) EnvironmentKind.TERMUX_USERSPACE else EnvironmentKind.NATIVE_ANDROID,
                            linuxManager.homeDir.absolutePath
                        ).also { activeSessionId = it.id }.id
                        linuxManager.runPackageCommand(pkgInput, sessionId = sid)
                    }
                },
                enabled = activeSession?.isRunning != true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (activeSession?.isRunning == true) "Running..." else "Run Package Command")
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = {
                    scope.launch {
                        val sid = activeSessionId ?: terminalManager.createSession(
                            "Linux Setup",
                            EnvironmentKind.TERMUX_USERSPACE,
                            linuxManager.homeDir.absolutePath
                        ).also { activeSessionId = it.id }.id
                        linuxManager.installStandardDevTools(sessionId = sid)
                    }
                },
                enabled = activeSession?.isRunning != true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("One-Tap Setup: PRoot + Git + Python + Node")
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Built-in Shell Terminal
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaxColors.SurfaceGlass)
                .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Text("Interactive Shell Terminal", color = MaxColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = cmdInput,
                onValueChange = { cmdInput = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            val bashFile = java.io.File(linuxManager.prefixDir, "bin/bash")
                            val useLinux = bashFile.exists()
                            val sid = activeSessionId ?: terminalManager.createSession(
                                "Shell",
                                if (useLinux) EnvironmentKind.TERMUX_USERSPACE else EnvironmentKind.NATIVE_ANDROID,
                                if (useLinux) linuxManager.homeDir.absolutePath else terminalManager.defaultWorkspace.absolutePath
                            ).also { activeSessionId = it.id }.id
                            terminalManager.executeCommand(
                                sessionId = sid,
                                command = cmdInput,
                                envOverrides = if (useLinux) linuxManager.buildEnvMap() else emptyMap(),
                                shellBinary = if (useLinux) bashFile.absolutePath else "/system/bin/sh"
                            )
                        }
                    },
                    enabled = activeSession?.isRunning != true,
                    modifier = Modifier.weight(1f)
                ) { Text("Run Shell") }

                OutlinedButton(
                    onClick = { activeSessionId?.let { terminalManager.stopSessionProcess(it) } },
                    modifier = Modifier.weight(1f)
                ) { Text("Stop") }
            }

            if (activeSession != null && activeSession.output.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = activeSession.output.takeLast(1800),
                    color = MaxColors.OfflineEmerald,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaxColors.ObsidianBg)
                        .padding(10.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}
