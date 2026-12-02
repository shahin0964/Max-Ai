package com.max.ai.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
enum class LogSeverity {
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

@Serializable
data class ActivityLogEntry(
    val id: Long = System.nanoTime(),
    val timestampMillis: Long = System.currentTimeMillis(),
    val component: String,
    val event: String,
    val severity: LogSeverity = LogSeverity.INFO,
    val details: String = ""
)

class ActivityLogManager(context: Context) {
    private val logFile = File(context.filesDir, "max_activity_logs.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()

    private val _logs = MutableStateFlow<List<ActivityLogEntry>>(loadPersistedLogs())
    val logs: StateFlow<List<ActivityLogEntry>> = _logs.asStateFlow()

    fun log(
        component: String,
        event: String,
        severity: LogSeverity = LogSeverity.INFO,
        details: String = ""
    ) {
        val entry = ActivityLogEntry(
            component = component,
            event = event,
            severity = severity,
            details = details.take(600)
        )
        synchronized(lock) {
            val updated = (listOf(entry) + _logs.value).take(MAX_LOG_ENTRIES)
            _logs.value = updated
            persistLogs(updated)
        }
    }

    fun clearLogs() {
        synchronized(lock) {
            _logs.value = emptyList()
            if (logFile.exists()) logFile.delete()
        }
    }

    private fun loadPersistedLogs(): List<ActivityLogEntry> {
        if (!logFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<ActivityLogEntry>>(logFile.readText())
        }.getOrDefault(emptyList())
    }

    private fun persistLogs(entries: List<ActivityLogEntry>) {
        runCatching {
            logFile.writeText(json.encodeToString(entries))
        }
    }

    private companion object {
        const val MAX_LOG_ENTRIES = 300
    }
}
