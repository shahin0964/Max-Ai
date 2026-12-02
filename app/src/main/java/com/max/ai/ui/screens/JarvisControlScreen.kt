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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.max.ai.agent.MaxAiUiState
import com.max.ai.jarvis.BackgroundTaskStatus
import com.max.ai.jarvis.JarvisConfigState
import com.max.ai.jarvis.JarvisManager
import com.max.ai.jarvis.ManagedTask
import com.max.ai.jarvis.TaskManager
import com.max.ai.ui.theme.MaxColors

@Composable
fun JarvisControlScreen(
    uiState: MaxAiUiState,
    jarvisConfig: JarvisConfigState,
    tasks: List<ManagedTask>,
    jarvisManager: JarvisManager,
    taskManager: TaskManager,
    onOrbClick: () -> Unit,
    onBack: () -> Unit
) {
    var wakeInput by remember(jarvisConfig.wakePhrase) { mutableStateOf(jarvisConfig.wakePhrase) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        ScreenTopBar(title = "Jarvis & Tasks", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaxColors.SurfaceGlass)
                .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Text("Assistant State: ${uiState.orbPhase.name}", color = MaxColors.OfflineEmerald, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("STT: ${jarvisConfig.speechEngineName} (${if (jarvisConfig.speechRecognitionAvailable) "Ready" else "Unavailable"})", color = MaxColors.TextMuted, fontSize = 12.sp)
            Text("TTS: ${jarvisConfig.voiceOutputEngineName} (${if (uiState.isTtsEnabled) "Enabled" else "Muted"})", color = MaxColors.TextMuted, fontSize = 12.sp)
            Text(jarvisConfig.offlineSpeechNote, color = MaxColors.TextMuted, fontSize = 11.sp)

            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Hands-Free Mode", color = MaxColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Continuous voice prompt workflow", color = MaxColors.TextMuted, fontSize = 11.sp)
                }
                Switch(
                    checked = jarvisConfig.handsFreeEnabled,
                    onCheckedChange = { jarvisManager.setHandsFree(it) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = wakeInput,
                onValueChange = { wakeInput = it },
                label = { Text("Wake Phrase") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { jarvisManager.setWakePhrase(wakeInput) },
                    modifier = Modifier.weight(1f)
                ) { Text("Save Phrase") }
                Button(
                    onClick = onOrbClick,
                    modifier = Modifier.weight(1f)
                ) { Text("Trigger Mic") }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Background Tasks (${tasks.size})", color = MaxColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (tasks.any { it.status != BackgroundTaskStatus.RUNNING }) {
                OutlinedButton(onClick = { taskManager.clearFinished() }) { Text("Clear Finished", fontSize = 11.sp) }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        if (tasks.isEmpty()) {
            Text("No active or recent background tasks.", color = MaxColors.TextMuted, fontSize = 12.sp)
        } else {
            tasks.forEach { task ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaxColors.SurfaceGlass)
                        .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(task.title, color = MaxColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(task.status.label, color = MaxColors.OnlineCyan, fontSize = 11.sp)
                    }
                    if (task.detail.isNotBlank()) {
                        Text(task.detail, color = MaxColors.TextMuted, fontSize = 11.sp)
                    }
                    if (task.status == BackgroundTaskStatus.RUNNING) {
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(progress = { task.progress }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(onClick = { taskManager.cancelTask(task.id) }) {
                            Text("Cancel Task", color = MaxColors.ErrorRose, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}
