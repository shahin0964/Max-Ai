package com.max.ai.auth

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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

    val agyHomeDir: File by lazy {
        File(context.filesDir, "agy_home").apply { mkdirs() }
    }

    private val agyBinary: File
        get() = File(context.applicationInfo.nativeLibraryDir, "libagy.so")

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
        _authStatus.value = if (hasValidToken()) AuthStatus.Ready() else AuthStatus.SignedOut
    }

    fun buildProcessBuilder(vararg args: String): ProcessBuilder {
        val workDir = File(agyHomeDir, "workspace").apply { mkdirs() }
        val tmpDir = File(context.cacheDir, "agy_tmp").apply { mkdirs() }
        val geminiDir = File(agyHomeDir, ".gemini/antigravity-cli").apply { mkdirs() }
        if (!geminiDir.exists()) geminiDir.mkdirs()

        val cmd = listOf(agyBinary.absolutePath) + args.toList()
        return ProcessBuilder(cmd).apply {
            directory(workDir)
            redirectErrorStream(true)
            environment().apply {
                put("HOME", agyHomeDir.absolutePath)
                put("TMPDIR", tmpDir.absolutePath)
                put("SSL_CERT_DIR", "/system/etc/security/cacerts")
                put("GOMEMLIMIT", "1024MiB")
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
            var launchedBrowser = false
            val urlRegex = Regex("""https://accounts\.google\.com/[^\s"'<>]+""")

            try {
                // Running a lightweight prompt triggers agy's built-in OAuth flow when not signed in
                val process = buildProcessBuilder(
                    "-p", "Say ready",
                    "--output-format", "text",
                    "--disable-slash-commands"
                ).start()
                activeProcess = process

                val outputLines = mutableListOf<String>()
                process.inputStream.bufferedReader().use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        outputLines.add(line)

                        if (!launchedBrowser) {
                            val match = urlRegex.find(line)
                            if (match != null) {
                                launchedBrowser = true
                                _openBrowserUrl.emit(match.value)
                            }
                        }

                        if (hasValidToken()) {
                            _authStatus.value = AuthStatus.Ready()
                        }
                    }
                }

                process.waitFor()
                if (hasValidToken()) {
                    _authStatus.value = AuthStatus.Ready()
                } else {
                    val tail = outputLines.takeLast(3).joinToString(" ").trim()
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
                activeProcess = null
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

    suspend fun runPrompt(prompt: String): Result<String> = withContext(Dispatchers.IO) {
        if (!hasBinary()) {
            return@withContext Result.failure(IllegalStateException("Inbuilt agy binary missing."))
        }
        if (!hasValidToken()) {
            return@withContext Result.failure(IllegalStateException("Please sign in with Antigravity first."))
        }

        runCatching {
            val process = buildProcessBuilder(
                "-p", prompt,
                "--output-format", "text",
                "--disable-slash-commands"
            ).start()

            val output = process.inputStream.bufferedReader().use { it.readText() }
            val exitCode = process.waitFor()

            // Filter out glog/zerog initialization lines
            val cleaned = output.lines()
                .filterNot { line ->
                    line.startsWith("ERROR: logging before google.Init:") ||
                        line.startsWith("I") && line.contains("server_zerog.go")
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
