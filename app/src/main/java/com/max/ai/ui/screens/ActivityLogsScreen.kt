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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.max.ai.core.ActivityLogEntry
import com.max.ai.core.ActivityLogManager
import com.max.ai.core.LogSeverity
import com.max.ai.ui.theme.MaxColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ActivityLogsScreen(
    logs: List<ActivityLogEntry>,
    logManager: ActivityLogManager,
    onAnalyzeWithAi: (String) -> Unit,
    onBack: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var filterSeverity by remember { mutableStateOf<LogSeverity?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val clipboard = LocalClipboardManager.current

    val filtered = logs.filter { entry ->
        val matchesSeverity = filterSeverity == null || entry.severity == filterSeverity
        val matchesQuery = search.isBlank() ||
            entry.component.contains(search, ignoreCase = true) ||
            entry.event.contains(search, ignoreCase = true) ||
            entry.details.contains(search, ignoreCase = true)
        matchesSeverity && matchesQuery
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(modifier = Modifier.weight(1f)) {
                ScreenTopBar(title = "Activity & Logs", onBack = onBack)
            }
            TextButton(onClick = {
                val dump = filtered.take(25).joinToString("\n") {
                    "[${fmt.format(Date(it.timestampMillis))}] [${it.severity}] ${it.component}: ${it.event} ${it.details}".trim()
                }
                if (dump.isNotBlank()) clipboard.setText(AnnotatedString(dump))
            }) {
                Text("Copy", color = MaxColors.OnlineCyan)
            }
            TextButton(onClick = {
                val errors = filtered.filter { it.severity == LogSeverity.ERROR || it.severity == LogSeverity.WARNING }
                    .ifEmpty { filtered }
                    .take(12)
                    .joinToString("\n") {
                        "[${it.component}/${it.severity}] ${it.event}: ${it.details}"
                    }
                if (errors.isNotBlank()) {
                    onAnalyzeWithAi("Analyze these Max Ai logs/crashes and explain what went wrong:\n$errors")
                }
            }) {
                Text("Ask AI", color = MaxColors.OfflineEmerald)
            }
            TextButton(onClick = { confirmClear = true }) {
                Text("Clear", color = MaxColors.ErrorRose)
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search logs...", fontSize = 13.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { filterSeverity = null }) { Text("All", fontSize = 11.sp) }
            LogSeverity.entries.forEach { sev ->
                OutlinedButton(
                    onClick = { filterSeverity = sev },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (filterSeverity == sev) MaxColors.OnlineCyan.copy(alpha = 0.2f) else MaxColors.SurfaceGlass
                    )
                ) { Text(sev.name.take(4), fontSize = 11.sp) }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filtered, key = { it.id }) { item ->
                val color = when (item.severity) {
                    LogSeverity.SUCCESS -> MaxColors.OfflineEmerald
                    LogSeverity.WARNING -> MaxColors.ActionAmber
                    LogSeverity.ERROR -> MaxColors.ErrorRose
                    LogSeverity.INFO -> MaxColors.OnlineCyan
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaxColors.SurfaceGlass)
                        .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(12.dp))
                        .padding(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${item.component} • ${item.severity.name}", color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(fmt.format(Date(item.timestampMillis)), color = MaxColors.TextMuted, fontSize = 11.sp)
                    }
                    Text(item.event, color = MaxColors.TextPrimary, fontSize = 13.sp)
                    if (item.details.isNotBlank()) {
                        Text(item.details, color = MaxColors.TextMuted, fontSize = 11.sp)
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = MaxColors.SurfaceGlass,
            title = { Text("Clear Activity Logs?", color = MaxColors.TextPrimary) },
            text = { Text("This will permanently delete all local activity logs.", color = MaxColors.TextMuted) },
            confirmButton = {
                Button(
                    onClick = {
                        logManager.clearLogs()
                        confirmClear = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaxColors.ErrorRose)
                ) { Text("Clear Logs") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }
}
