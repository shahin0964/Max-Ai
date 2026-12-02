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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.max.ai.env.EnvRunState
import com.max.ai.env.UbuntuManager
import com.max.ai.env.UbuntuStatus
import com.max.ai.ui.theme.MaxColors
import kotlinx.coroutines.launch

@Composable
fun UbuntuManagerScreen(
    status: UbuntuStatus,
    ubuntuManager: UbuntuManager,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var lastOutput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        ScreenTopBar(title = "Ubuntu Manager", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaxColors.SurfaceGlass)
                .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Text(status.distribution, color = MaxColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(
                text = "Status: ${status.runState.label} • Storage: ${status.storageBytes / (1024 * 1024)} MB",
                color = MaxColors.OnlineCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(status.statusMessage, color = MaxColors.TextMuted, fontSize = 12.sp)
            Text(
                text = "PRoot: ${if (status.prootAvailable) "Available" else "Not installed"} • Root (su): ${if (status.rootAvailable) "Detected" else "Not detected"}",
                color = MaxColors.TextMuted,
                fontSize = 12.sp
            )

            if (status.runState == EnvRunState.INSTALLING) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { status.downloadProgress },
                    color = MaxColors.OnlineViolet,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (!status.lastError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(status.lastError, color = MaxColors.ErrorRose, fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Rooted Chroot Mode", color = MaxColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Optional; requires root & explicit confirmation", color = MaxColors.TextMuted, fontSize = 11.sp)
                }
                Switch(
                    checked = status.isRootedChrootMode,
                    onCheckedChange = { enable ->
                        scope.launch { ubuntuManager.setChrootMode(enable) }
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            if (status.runState == EnvRunState.NOT_INSTALLED) {
                                ubuntuManager.installUbuntu()
                            } else {
                                ubuntuManager.startUbuntu().onSuccess { lastOutput = it }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaxColors.OnlineViolet, contentColor = MaxColors.TextPrimary),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (status.runState == EnvRunState.NOT_INSTALLED) "Download & Verify" else "Start Ubuntu")
                }
                OutlinedButton(
                    onClick = { ubuntuManager.stopUbuntu() },
                    modifier = Modifier.weight(1f)
                ) { Text("Stop") }
            }

            if (status.runState != EnvRunState.NOT_INSTALLED) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { scope.launch { ubuntuManager.removeUbuntu() } },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Remove Ubuntu Rootfs", color = MaxColors.ErrorRose)
                }
            }

            if (lastOutput.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(lastOutput, color = MaxColors.OfflineEmerald, fontSize = 12.sp)
            }
        }
    }
}
