package com.max.ai.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class SensitiveActionCategory(val label: String) {
    FILE_DELETE("File Deletion"),
    SHELL_DESTRUCTIVE("Destructive Shell Command"),
    SEND_MESSAGE("Send Message"),
    APP_UNINSTALL("App Uninstall"),
    PAYMENT("Payment Action"),
    SECURITY_CHANGE("Security Setting Change")
}

data class PendingConfirmation(
    val id: Long = System.nanoTime(),
    val category: SensitiveActionCategory,
    val title: String,
    val description: String,
    val source: String
)

class ConfirmationGate(private val logManager: ActivityLogManager) {
    private val mutex = Mutex()
    private val _pending = MutableStateFlow<PendingConfirmation?>(null)
    val pending: StateFlow<PendingConfirmation?> = _pending.asStateFlow()

    private var activeDeferred: CompletableDeferred<Boolean>? = null

    suspend fun requestConfirmation(
        category: SensitiveActionCategory,
        title: String,
        description: String,
        source: String
    ): Boolean = mutex.withLock {
        val request = PendingConfirmation(
            category = category,
            title = title,
            description = description,
            source = source
        )
        val deferred = CompletableDeferred<Boolean>()
        activeDeferred = deferred
        _pending.value = request
        logManager.log(
            component = "ConfirmationGate",
            event = "Awaiting confirmation: $title",
            severity = LogSeverity.WARNING,
            details = "${category.label} requested by $source"
        )
        try {
            deferred.await()
        } finally {
            _pending.value = null
            activeDeferred = null
        }
    }

    fun resolve(approved: Boolean) {
        val current = _pending.value
        if (current != null) {
            logManager.log(
                component = "ConfirmationGate",
                event = if (approved) "Approved: ${current.title}" else "Denied: ${current.title}",
                severity = if (approved) LogSeverity.SUCCESS else LogSeverity.WARNING
            )
        }
        activeDeferred?.complete(approved)
    }

    companion object {
        private val destructivePatterns = listOf(
            Regex("""\brm\s+-[rf]*r"""),
            Regex("""\bmkfs\b"""),
            Regex("""\bdd\s+if="""),
            Regex("""\bchmod\s+-R\s+777"""),
            Regex("""\breboot\b"""),
            Regex("""\bshutdown\b"""),
            Regex("""\bpm\s+uninstall\b""")
        )

        fun isDestructiveCommand(command: String): Boolean {
            val lower = command.lowercase()
            return destructivePatterns.any { it.containsMatchIn(lower) }
        }
    }
}
