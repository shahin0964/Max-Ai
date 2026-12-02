package com.max.ai.env

import android.content.Context
import android.system.Os
import com.max.ai.core.ActivityLogManager
import com.max.ai.core.LogSeverity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

class LinuxBootstrapManager(
    private val context: Context,
    private val logManager: ActivityLogManager,
    private val terminalManager: TerminalManager,
    private val httpClient: OkHttpClient = OkHttpClient()
) {
    val rootDir: File by lazy { File(context.filesDir, "linux_env").apply { mkdirs() } }
    val prefixDir: File get() = File(rootDir, "usr")
    val homeDir: File get() = File(rootDir, "home").apply { mkdirs() }
    val backupDir: File by lazy { File(context.filesDir, "env_backups").apply { mkdirs() } }

    private val _status = MutableStateFlow(inspectEnvironment())
    val status: StateFlow<LinuxEnvironmentStatus> = _status.asStateFlow()

    fun refresh() {
        _status.value = inspectEnvironment()
    }

    fun inspectEnvironment(): LinuxEnvironmentStatus {
        val bash = File(prefixDir, "bin/bash")
        val sh = File(prefixDir, "bin/sh")
        val installed = bash.exists() || sh.exists()
        val tools = if (installed) {
            listOf("bash", "apt", "pkg", "python3", "node", "git", "proot").filter { tool ->
                File(prefixDir, "bin/$tool").exists()
            }
        } else {
            emptyList()
        }

        val size = computeFolderSize(rootDir)
        return if (!installed) {
            LinuxEnvironmentStatus(
                activeKind = EnvironmentKind.NATIVE_ANDROID,
                runState = EnvRunState.NOT_INSTALLED,
                version = "Native Android Shell",
                statusMessage = "Termux-compatible userspace not installed. Native Android shell active.",
                storageBytes = size,
                installedTools = emptyList()
            )
        } else {
            LinuxEnvironmentStatus(
                activeKind = EnvironmentKind.TERMUX_USERSPACE,
                runState = if (_statusOrNull()?.runState == EnvRunState.RUNNING) EnvRunState.RUNNING else EnvRunState.STOPPED,
                version = "Termux Bootstrap (aarch64)",
                statusMessage = "Userspace extracted (${tools.size} tools detected)",
                storageBytes = size,
                installedTools = tools
            )
        }
    }

    private fun _statusOrNull(): LinuxEnvironmentStatus? = runCatching { _status.value }.getOrNull()

    fun buildEnvMap(): Map<String, String> = mapOf(
        "PREFIX" to prefixDir.absolutePath,
        "HOME" to homeDir.absolutePath,
        "PATH" to "${File(prefixDir, "bin").absolutePath}:/system/bin",
        "LD_LIBRARY_PATH" to File(prefixDir, "lib").absolutePath,
        "TMPDIR" to File(prefixDir, "tmp").apply { mkdirs() }.absolutePath,
        "SSL_CERT_FILE" to File(prefixDir, "etc/tls/cert.pem").absolutePath
    )

    suspend fun installBootstrap(): Result<Unit> = withContext(Dispatchers.IO) {
        _status.value = _status.value.copy(
            runState = EnvRunState.INSTALLING,
            installProgress = 0.05f,
            statusMessage = "Fetching Termux bootstrap checksums...",
            lastError = null
        )
        logManager.log("LinuxBootstrap", "Starting Termux bootstrap install", LogSeverity.INFO)

        runCatching {
            val expectedSha = fetchExpectedSha256(CHECKSUMS_URL, "bootstrap-aarch64.zip")
            val archiveFile = File(context.cacheDir, "bootstrap-aarch64.zip")

            _status.value = _status.value.copy(
                installProgress = 0.1f,
                statusMessage = "Downloading bootstrap-aarch64.zip..."
            )
            downloadFile(BOOTSTRAP_URL, archiveFile) { progress ->
                _status.value = _status.value.copy(
                    installProgress = 0.1f + (progress * 0.55f),
                    statusMessage = "Downloading bootstrap (${(progress * 100).toInt()}%)..."
                )
            }

            if (expectedSha != null) {
                _status.value = _status.value.copy(
                    installProgress = 0.7f,
                    statusMessage = "Verifying SHA-256 checksum..."
                )
                val actualSha = sha256Hex(archiveFile)
                if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                    archiveFile.delete()
                    error("SHA-256 mismatch! Expected $expectedSha, got $actualSha")
                }
            }

            _status.value = _status.value.copy(
                installProgress = 0.8f,
                statusMessage = "Extracting userspace & symlinks..."
            )
            val staging = File(rootDir, "usr.staging").apply {
                deleteRecursively()
                mkdirs()
            }
            extractZipAndSymlinks(archiveFile, staging)
            archiveFile.delete()

            if (prefixDir.exists()) prefixDir.deleteRecursively()
            if (!staging.renameTo(prefixDir)) {
                error("Failed to move extracted userspace to ${prefixDir.absolutePath}")
            }

            markExecutables(File(prefixDir, "bin"))
            markExecutables(File(prefixDir, "libexec"))

            val finalState = inspectEnvironment().copy(
                runState = EnvRunState.RUNNING,
                installProgress = 1f,
                statusMessage = "Termux userspace installed & ready"
            )
            _status.value = finalState
            logManager.log("LinuxBootstrap", "Bootstrap installed successfully", LogSeverity.SUCCESS)
        }.onFailure { err ->
            val msg = err.localizedMessage ?: "Bootstrap installation failed"
            _status.value = _status.value.copy(
                runState = EnvRunState.ERROR,
                installProgress = 0f,
                statusMessage = "Installation failed",
                lastError = msg
            )
            logManager.log("LinuxBootstrap", "Install failed", LogSeverity.ERROR, msg)
        }
    }

    suspend fun startEnvironment(): Result<String> = withContext(Dispatchers.IO) {
        val bash = File(prefixDir, "bin/bash")
        if (!bash.exists()) {
            return@withContext Result.failure(IllegalStateException("Linux userspace is not installed."))
        }
        val session = terminalManager.createSession(
            name = "Linux Health",
            environment = EnvironmentKind.TERMUX_USERSPACE,
            workingDir = homeDir.absolutePath
        )
        val res = terminalManager.executeCommand(
            sessionId = session.id,
            command = "echo 'Linux userspace OK' && uname -a",
            envOverrides = buildEnvMap(),
            shellBinary = bash.absolutePath
        )
        if (res.isSuccess) {
            _status.value = inspectEnvironment().copy(
                runState = EnvRunState.RUNNING,
                statusMessage = "Userspace running"
            )
        } else {
            val errMsg = res.exceptionOrNull()?.localizedMessage.orEmpty()
            val selinuxHint = if (errMsg.contains("Permission denied", ignoreCase = true) ||
                errMsg.contains("Operation not permitted", ignoreCase = true)
            ) {
                "Android SELinux (targetSdk 35) blocks executing binaries from app data dir. Native Android shell & inbuilt libagy.so remain available."
            } else {
                errMsg
            }
            _status.value = inspectEnvironment().copy(
                runState = EnvRunState.ERROR,
                statusMessage = "Execution blocked by platform policy",
                lastError = selinuxHint
            )
        }
        res
    }

    fun stopEnvironment() {
        _status.value = inspectEnvironment().copy(
            runState = EnvRunState.STOPPED,
            statusMessage = "Userspace stopped"
        )
        logManager.log("LinuxBootstrap", "Environment stopped", LogSeverity.INFO)
    }

    suspend fun runPackageCommand(cmd: String): Result<String> {
        val bash = File(prefixDir, "bin/bash")
        if (!bash.exists()) {
            return Result.failure(IllegalStateException("Install Linux userspace first."))
        }
        val session = terminalManager.createSession(
            name = "Package Manager",
            environment = EnvironmentKind.TERMUX_USERSPACE,
            workingDir = homeDir.absolutePath
        )
        return terminalManager.executeCommand(
            sessionId = session.id,
            command = cmd,
            timeoutMs = 120_000L,
            envOverrides = buildEnvMap(),
            shellBinary = bash.absolutePath
        )
    }

    suspend fun repairEnvironment(): Result<Unit> = withContext(Dispatchers.IO) {
        if (!prefixDir.exists()) {
            return@withContext installBootstrap()
        }
        runCatching {
            markExecutables(File(prefixDir, "bin"))
            markExecutables(File(prefixDir, "libexec"))
            File(prefixDir, "tmp").mkdirs()
            _status.value = inspectEnvironment().copy(
                runState = EnvRunState.STOPPED,
                statusMessage = "Permissions and tmp directory repaired"
            )
            logManager.log("LinuxBootstrap", "Environment repaired", LogSeverity.SUCCESS)
        }
    }

    suspend fun createBackup(): Result<File> = withContext(Dispatchers.IO) {
        if (!prefixDir.exists()) {
            return@withContext Result.failure(IllegalStateException("Nothing to back up."))
        }
        runCatching {
            val outFile = File(backupDir, "linux_backup_${System.currentTimeMillis()}.tar.gz")
            val proc = ProcessBuilder(
                "/system/bin/tar", "-czf", outFile.absolutePath, "-C", rootDir.absolutePath, "home"
            ).redirectErrorStream(true).start()
            val code = proc.waitFor()
            if (code != 0) error("tar exited with code $code")
            logManager.log("LinuxBootstrap", "Backup created: ${outFile.name}", LogSeverity.SUCCESS)
            outFile
        }
    }

    private fun extractZipAndSymlinks(zipFile: File, destDir: File) {
        var symlinksText: String? = null
        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.name == "SYMLINKS.txt") {
                    symlinksText = zis.readBytes().toString(Charsets.UTF_8)
                    zis.closeEntry()
                    continue
                }
                val outFile = File(destDir, entry.name)
                if (!outFile.canonicalPath.startsWith(destDir.canonicalPath)) {
                    error("Blocked zip path traversal: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                }
                zis.closeEntry()
            }
        }

        symlinksText?.lineSequence()?.forEach { line ->
            val parts = line.split("←")
            if (parts.size == 2) {
                val target = parts[0].trim()
                val linkRel = parts[1].trim().removePrefix("./")
                val linkFile = File(destDir, linkRel)
                linkFile.parentFile?.mkdirs()
                if (linkFile.exists()) linkFile.delete()
                runCatching { Os.symlink(target, linkFile.absolutePath) }
            }
        }
    }

    private fun markExecutables(dir: File) {
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { file ->
            if (file.isFile) {
                file.setExecutable(true, false)
            }
        }
    }

    private fun fetchExpectedSha256(checksumsUrl: String, targetName: String): String? {
        return runCatching {
            val req = Request.Builder().url(checksumsUrl).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()?.lineSequence()
                    ?.firstOrNull { it.contains(targetName) }
                    ?.trim()
                    ?.split(Regex("\\s+"))
                    ?.firstOrNull()
            }
        }.getOrNull()
    }

    private fun downloadFile(url: String, dest: File, onProgress: (Float) -> Unit) {
        val req = Request.Builder().url(url).build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} downloading $url")
            val body = resp.body ?: error("Empty response body")
            val total = body.contentLength()
            body.byteStream().use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        copied += read
                        if (total > 0) {
                            onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun computeFolderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private companion object {
        const val BOOTSTRAP_URL =
            "https://github.com/termux/termux-packages/releases/latest/download/bootstrap-aarch64.zip"
        const val CHECKSUMS_URL =
            "https://github.com/termux/termux-packages/releases/latest/download/CHECKSUMS-sha256.txt"
    }
}
