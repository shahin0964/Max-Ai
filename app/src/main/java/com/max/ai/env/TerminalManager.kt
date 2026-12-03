package com.max.ai.env

import android.content.Context
import com.max.ai.core.ActivityLogManager
import com.max.ai.core.ConfirmationGate
import com.max.ai.core.LogSeverity
import com.max.ai.core.SensitiveActionCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class TerminalSession(
    val id: String,
    val name: String,
    val environment: EnvironmentKind,
    val workingDir: String,
    val output: String = "",
    val isRunning: Boolean = false,
    val lastExitCode: Int? = null
)

class TerminalManager(
    private val context: Context,
    private val logManager: ActivityLogManager,
    private val confirmationGate: ConfirmationGate
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeProcesses = ConcurrentHashMap<String, Process>()
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _sessions = MutableStateFlow<List<TerminalSession>>(emptyList())
    val sessions: StateFlow<List<TerminalSession>> = _sessions.asStateFlow()

    val defaultWorkspace: File by lazy {
        File(context.filesDir, "workspace").apply { mkdirs() }
    }

    fun createSession(
        name: String = "Shell ${_sessions.value.size + 1}",
        environment: EnvironmentKind = EnvironmentKind.NATIVE_ANDROID,
        workingDir: String = defaultWorkspace.absolutePath
    ): TerminalSession {
        val session = TerminalSession(
            id = UUID.randomUUID().toString().take(8),
            name = name,
            environment = environment,
            workingDir = workingDir
        )
        _sessions.value = _sessions.value + session
        logManager.log("TerminalManager", "Created session ${session.id}", LogSeverity.INFO, environment.title)
        return session
    }

    fun listSessions(): List<TerminalSession> = _sessions.value

    suspend fun executeCommand(
        sessionId: String,
        command: String,
        timeoutMs: Long = 30_000L,
        envOverrides: Map<String, String> = emptyMap(),
        shellBinary: String = "/system/bin/sh"
    ): Result<String> = withContext(Dispatchers.IO) {
        val session = _sessions.value.firstOrNull { it.id == sessionId }
            ?: return@withContext Result.failure(IllegalArgumentException("Session $sessionId not found"))

        if (ConfirmationGate.isDestructiveCommand(command)) {
            val approved = confirmationGate.requestConfirmation(
                category = SensitiveActionCategory.SHELL_DESTRUCTIVE,
                title = "Confirm Shell Command",
                description = "Execute potentially destructive command:\n$command",
                source = "Terminal (${session.id})"
            )
            if (!approved) {
                appendOutput(sessionId, "\n$ $command\n[Cancelled by user]\n", isRunning = false, exitCode = 130)
                return@withContext Result.failure(SecurityException("Command cancelled by user"))
            }
        }

        appendOutput(sessionId, "\n$ $command\n", isRunning = true, exitCode = null)

        val workDir = File(session.workingDir).takeIf { it.exists() && it.isDirectory } ?: defaultWorkspace
        val pb = ProcessBuilder(shellBinary, "-c", command).apply {
            directory(workDir)
            redirectErrorStream(true)
            environment().apply {
                put("HOME", context.filesDir.absolutePath)
                put("TMPDIR", context.cacheDir.absolutePath)
                put("TERM", "xterm-256color")
                putAll(envOverrides)
            }
        }

        runCatching {
            val process = pb.start()
            activeProcesses[sessionId] = process

            val outputBuilder = StringBuilder()
            val readerJob = scope.launch {
                process.inputStream.bufferedReader().use { reader ->
                    val buffer = CharArray(1024)
                    while (true) {
                        val read = reader.read(buffer)
                        if (read <= 0) break
                        val chunk = String(buffer, 0, read)
                        if (outputBuilder.length < MAX_OUTPUT_CHARS) {
                            outputBuilder.append(chunk)
                            appendOutput(sessionId, chunk, isRunning = true, exitCode = null)
                        }
                    }
                }
            }
            activeJobs[sessionId] = readerJob

            val finished = withTimeoutOrNull(timeoutMs) {
                readerJob.join()
                process.waitFor()
            }

            if (finished == null) {
                process.destroyForcibly()
                readerJob.cancel()
                val msg = "\n[Timed out after ${timeoutMs / 1000}s]\n"
                appendOutput(sessionId, msg, isRunning = false, exitCode = 124)
                error("Command timed out after ${timeoutMs / 1000}s")
            }

            appendOutput(sessionId, "", isRunning = false, exitCode = finished)
            val tail = outputBuilder.toString().lines().filter { it.isNotBlank() }.takeLast(4).joinToString(" | ")
            logManager.log(
                "TerminalManager",
                "Command finished (exit $finished)",
                if (finished == 0) LogSeverity.SUCCESS else LogSeverity.WARNING,
                if (finished == 0) command.take(120) else "${command.take(80)} -> $tail"
            )
            outputBuilder.toString().trim()
        }.onFailure { err ->
            if (err is CancellationException) throw err
            appendOutput(sessionId, "\n[Error: ${err.localizedMessage}]\n", isRunning = false, exitCode = 1)
            logManager.log("TerminalManager", "Command error", LogSeverity.ERROR, err.localizedMessage.orEmpty())
        }.also {
            activeProcesses.remove(sessionId)
            activeJobs.remove(sessionId)
        }
    }

    fun stopSessionProcess(sessionId: String) {
        activeProcesses.remove(sessionId)?.destroyForcibly()
        activeJobs.remove(sessionId)?.cancel()
        appendOutput(sessionId, "\n[Process stopped]\n", isRunning = false, exitCode = 130)
        logManager.log("TerminalManager", "Stopped process in session $sessionId", LogSeverity.WARNING)
    }

    fun updateWorkingDirectory(sessionId: String, path: String): Boolean {
        val dir = File(path)
        if (!dir.exists() || !dir.isDirectory) return false
        _sessions.value = _sessions.value.map {
            if (it.id == sessionId) it.copy(workingDir = dir.absolutePath) else it
        }
        return true
    }

    private fun appendOutput(sessionId: String, text: String, isRunning: Boolean, exitCode: Int?) {
        _sessions.value = _sessions.value.map { session ->
            if (session.id == sessionId) {
                val combined = (session.output + text).takeLast(MAX_OUTPUT_CHARS)
                session.copy(
                    output = combined,
                    isRunning = isRunning,
                    lastExitCode = exitCode ?: session.lastExitCode
                )
            } else {
                session
            }
        }
    }

    private companion object {
        const val MAX_OUTPUT_CHARS = 24_000
    }
}
