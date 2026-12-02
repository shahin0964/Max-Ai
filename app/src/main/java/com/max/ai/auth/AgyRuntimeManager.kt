package com.max.ai.auth

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class AgyRuntimeManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var signInJob: Job? = null
    private var activeProcess: Process? = null
    private var activeWriter: java.io.BufferedWriter? = null

    val agyHomeDir: File by lazy {
        File(context.filesDir, "agy_home").apply { mkdirs() }
    }

    private val agyBinary: File
        get() = File(context.applicationInfo.nativeLibraryDir, "libagy.so")

    private val ptyRunnerBinary: File
        get() = File(context.applicationInfo.nativeLibraryDir, "libagy_pty.so")

    private val tokenFiles: List<File>
        get() = listOf(
            File(agyHomeDir, ".gemini/antigravity-cli/antigravity-oauth-token"),
            File(agyHomeDir, ".gemini/jetski-standalone-oauth-token")
        )

    private val _authStatus = MutableStateFlow<AuthStatus>(
        if (hasValidToken()) AuthStatus.Ready() else AuthStatus.SignedOut
    )
    val authStatus: StateFlow<AuthStatus> = _authStatus.asStateFlow()

    private val _openBrowserUrl = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val openBrowserUrl: SharedFlow<String> = _openBrowserUrl.asSharedFlow()

    fun hasBinary(): Boolean = agyBinary.exists() && agyBinary.canExecute()

    fun hasValidToken(): Boolean = tokenFiles.any { it.exists() && it.length() > 0L }

    fun refreshStatus() {
        if (hasValidToken()) {
            _authStatus.value = AuthStatus.Ready()
        } else if (_authStatus.value !is AuthStatus.SigningIn) {
            _authStatus.value = AuthStatus.SignedOut
        }
    }

    fun buildProcessBuilder(usePty: Boolean = false, vararg args: String): ProcessBuilder {
        val workDir = File(agyHomeDir, "workspace").apply { mkdirs() }
        val tmpDir = File(context.cacheDir, "agy_tmp").apply { mkdirs() }
        File(agyHomeDir, ".gemini/antigravity-cli").mkdirs()

        val cmd = if (usePty && ptyRunnerBinary.exists() && ptyRunnerBinary.canExecute()) {
            listOf(ptyRunnerBinary.absolutePath, agyBinary.absolutePath) + args.toList()
        } else {
            listOf(agyBinary.absolutePath) + args.toList()
        }

        return ProcessBuilder(cmd).apply {
            directory(workDir)
            redirectErrorStream(true)
            environment().apply {
                put("HOME", agyHomeDir.absolutePath)
                put("TMPDIR", tmpDir.absolutePath)
                put("SSL_CERT_DIR", "/system/etc/security/cacerts")
                put("GOMEMLIMIT", "1024MiB")
                put("TERM", "xterm-256color")
                put("NO_COLOR", "1")
            }
        }
    }

    fun startSignIn() {
        if (!hasBinary()) {
            _authStatus.value = AuthStatus.Error(
                "Inbuilt Antigravity binary (libagy.so) not found in this build."
            )
            return
        }

        if (hasValidToken()) {
            _authStatus.value = AuthStatus.Ready()
            return
        }

        signInJob?.cancel()
        activeProcess?.destroy()
        _authStatus.value = AuthStatus.SigningIn

        signInJob = scope.launch {
            var sentEnter = false
            var launchedBrowser = false
            val oscRegex = Regex("""\u001B\][^\u0007\u001B]*(?:\u0007|\u001B\\)""")
            val ansiRegex = Regex("""\u001B\[[0-9;?]*[ -/]*[@-~]""")
            val urlRegex = Regex("""https://accounts\.google\.com/o/oauth2/auth\?[^\s"'<>\u0000-\u001F]+""")

            try {
                // Run agy interactively inside PTY so it presents the login method prompt & OAuth URL
                val process = buildProcessBuilder(usePty = true).start()
                activeProcess = process

                val tokenWatcher = launch {
                    while (!hasValidToken()) {
                        delay(800)
                    }
                    _authStatus.value = AuthStatus.Ready()
                    delay(1200)
                    process.destroy()
                }

                val writer = process.outputStream.bufferedWriter()
                activeWriter = writer
                val recentOutput = StringBuilder()

                process.inputStream.bufferedReader().use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        val cleanLine = ansiRegex.replace(oscRegex.replace(line, " "), "").trim()
                        if (cleanLine.isNotEmpty()) {
                            recentOutput.appendLine(cleanLine)
                        }

                        if (!sentEnter && cleanLine.contains("Select login method", ignoreCase = true)) {
                            sentEnter = true
                            delay(250)
                            writer.write("\r")
                            writer.flush()
                        }

                        if (!launchedBrowser) {
                            val match = urlRegex.find(cleanLine)
                            if (match != null) {
                                launchedBrowser = true
                                _openBrowserUrl.emit(match.value)
                            }
                        }

                        if (hasValidToken()) {
                            _authStatus.value = AuthStatus.Ready()
                            break
                        }
                    }
                }

                tokenWatcher.cancel()
                process.waitFor()
                if (hasValidToken()) {
                    _authStatus.value = AuthStatus.Ready()
                } else {
                    val tail = recentOutput.lines().filter { it.isNotBlank() }.takeLast(3).joinToString(" ")
                    _authStatus.value = AuthStatus.Error(
                        if (tail.isNotBlank()) tail else "Sign-in did not complete. Please try again."
                    )
                }
            } catch (e: Exception) {
                if (hasValidToken()) {
                    _authStatus.value = AuthStatus.Ready()
                } else {
                    _authStatus.value = AuthStatus.Error(
                        e.localizedMessage ?: "Failed to start Antigravity sign-in."
                    )
                }
            } finally {
                activeWriter = null
                activeProcess = null
            }
        }
    }

    fun submitAuthCode(code: String) {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            runCatching {
                activeWriter?.apply {
                    write(trimmed)
                    write("\r")
                    flush()
                }
            }
        }
    }

    fun cancelSignIn() {
        signInJob?.cancel()
        activeProcess?.destroy()
        activeProcess = null
        refreshStatus()
    }

    fun signOut() {
        cancelSignIn()
        tokenFiles.forEach { file ->
            if (file.exists()) file.delete()
        }
        _authStatus.value = AuthStatus.SignedOut
    }

    suspend fun runPrompt(prompt: String, autoApproveTools: Boolean = true): Result<String> =
        withContext(Dispatchers.IO) {
            if (!hasBinary()) {
                return@withContext Result.failure(IllegalStateException("Inbuilt agy binary missing."))
            }
            if (!hasValidToken()) {
                return@withContext Result.failure(IllegalStateException("Please sign in with Antigravity first."))
            }

            // Use --continue if a conversation already exists so multi-turn chat remembers context
            val convDir = File(agyHomeDir, ".gemini/antigravity/conversations")
            val hasHistory = convDir.exists() && (convDir.listFiles()?.isNotEmpty() == true)

            val args = buildList {
                if (hasHistory) add("--continue")
                if (autoApproveTools) add("--dangerously-skip-permissions")
                add("-p")
                add(prompt)
                add("--output-format")
                add("text")
                add("--disable-slash-commands")
            }

            runCatching {
                val process = buildProcessBuilder(usePty = false, *args.toTypedArray()).start()

                val output = process.inputStream.bufferedReader().use { it.readText() }
                val exitCode = process.waitFor()

                val cleaned = output.lines()
                    .filterNot { line ->
                        line.startsWith("ERROR: logging before google.Init:") ||
                            (line.startsWith("I") && line.contains("server_zerog.go"))
                    }
                    .joinToString("\n")
                    .trim()

                if (exitCode != 0 && cleaned.isBlank()) {
                    error("Antigravity exited with code $exitCode")
                }
                cleaned.ifBlank { "No response from Antigravity." }
            }
        }
}
