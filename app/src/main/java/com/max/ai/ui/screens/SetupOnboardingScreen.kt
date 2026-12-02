package com.max.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.max.ai.env.EnvRunState
import com.max.ai.env.LinuxBootstrapManager
import com.max.ai.env.LinuxEnvironmentStatus
import com.max.ai.ui.theme.MaxColors
import kotlinx.coroutines.launch

@Composable
fun SetupOnboardingScreen(
    status: LinuxEnvironmentStatus,
    linuxManager: LinuxBootstrapManager,
    onSetupComplete: () -> Unit,
    onSkip: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var bundleUrl by remember {
        mutableStateOf("https://github.com/shahin0964/Max-Ai/releases/download/runtime-bundle/maxai-linux-bundle-arm64.zip")
    }
    var expectedSha by remember { mutableStateOf("") }

    val isInstalling = status.runState == EnvRunState.INSTALLING

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaxColors.ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaxColors.OfflineEmerald.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaxColors.OfflineEmerald,
                modifier = Modifier.size(32.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Max Ai Environment Setup",
            color = MaxColors.TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Download & verify your Linux runtime bundle once. After extraction, Bash, APT/PKG, and tools work automatically.",
            color = MaxColors.TextMuted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp
        )

        Spacer(modifier = Modifier.height(20.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaxColors.SurfaceGlass)
                .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Custom Runtime Bundle (.zip)",
                color = MaxColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )

            OutlinedTextField(
                value = bundleUrl,
                onValueChange = { bundleUrl = it },
                label = { Text("Bundle ZIP URL", fontSize = 12.sp) },
                enabled = !isInstalling,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = expectedSha,
                onValueChange = { expectedSha = it },
                label = { Text("SHA-256 (optional — auto-checks .sha256)", fontSize = 12.sp) },
                enabled = !isInstalling,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (isInstalling) {
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { status.installProgress },
                    color = MaxColors.OfflineEmerald,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = status.statusMessage,
                    color = MaxColors.OnlineCyan,
                    fontSize = 12.sp
                )
            }

            if (!status.lastError.isNullOrBlank()) {
                Text(
                    text = status.lastError,
                    color = MaxColors.ErrorRose,
                    fontSize = 12.sp
                )
            }

            Button(
                onClick = {
                    scope.launch {
                        val res = linuxManager.installBundle(
                            zipUrl = bundleUrl,
                            expectedSha256 = expectedSha.ifBlank { null }
                        )
                        if (res.isSuccess) {
                            onSetupComplete()
                        }
                    }
                },
                enabled = !isInstalling && bundleUrl.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaxColors.OfflineEmerald,
                    contentColor = MaxColors.ObsidianBg
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text(if (isInstalling) "Installing..." else "Download, Verify & Install", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        val res = linuxManager.installBootstrap()
                        if (res.isSuccess) {
                            onSetupComplete()
                        }
                    }
                },
                enabled = !isInstalling,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Use Official Termux Bootstrap Instead", fontSize = 12.sp)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            TextButton(
                onClick = onSkip,
                enabled = !isInstalling
            ) {
                Text("Skip for Now (Basic Offline Mode)", color = MaxColors.TextMuted)
            }
        }
    }
}
