package com.max.ai.env

import android.content.Context
import com.max.ai.core.ActivityLogManager
import com.max.ai.core.ConfirmationGate
import com.max.ai.core.LogSeverity
import com.max.ai.core.PermissionManager
import com.max.ai.core.SensitiveActionCategory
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

class UbuntuManager(
    private val context: Context,
    private val logManager: ActivityLogManager,
    private val permissionManager: PermissionManager,
    private val confirmationGate: ConfirmationGate,
    private val linuxManager: LinuxBootstrapManager,
    private val terminalManager: TerminalManager,
    private val httpClient: OkHttpClient = OkHttpClient()
) {
    val ubuntuRootDir: File by lazy { File(context.filesDir, "ubuntu_env").apply { mkdirs() } }
    private val rootfsMarker: File get() = File(ubuntuRootDir, "etc/os-release")

    private val _status = MutableStateFlow(inspectStatus())
    val status: StateFlow<UbuntuStatus> = _status.asStateFlow()

    fun refresh() {
        _status.value = inspectStatus()
    }

    fun inspectStatus(): UbuntuStatus {
        val perms = permissionManager.readSnapshot()
        val prootBin = File(linuxManager.prefixDir, "bin/proot")
        val installed = rootfsMarker.exists()
        val size = computeFolderSize(ubuntuRootDir)
        val current = runCatching { _status.value }.getOrNull()

        return UbuntuStatus(
            distribution = if (installed) readOsPrettyName() else "Ubuntu 24.04 LTS (arm64)",
            runState = when {
                !installed -> EnvRunState.NOT_INSTALLED
                current?.runState == EnvRunState.RUNNING -> EnvRunState.RUNNING
                else -> EnvRunState.STOPPED
            },
            isRootedChrootMode = current?.isRootedChrootMode ?: false,
            rootAvailable = perms.rootSuPresent,
            prootAvailable = prootBin.exists(),
            statusMessage = when {
                !installed -> "Ubuntu rootfs not installed"
                current?.runState == EnvRunState.RUNNING -> "Ubuntu session active"
                else -> "Ubuntu rootfs installed (${size / (1024 * 1024)} MB)"
            },
            storageBytes = size,
            lastError = current?.lastError
        )
    }

    suspend fun setChrootMode(enableRootChroot: Boolean): Boolean {
        if (!enableRootChroot) {
            _status.value = _status.value.copy(isRootedChrootMode = false, lastError = null)
            return true
        }
        val perms = permissionManager.readSnapshot()
        if (!perms.rootSuPresent) {
            _status.value = _status.value.copy(
                isRootedChrootMode = false,
                lastError = "su binary not found. Device is not rooted."
            )
            return false
        }
        val approved = confirmationGate.requestConfirmation(
            category = SensitiveActionCategory.SECURITY_CHANGE,
            title = "Enable Rooted Ubuntu Chroot",
            description = "Rooted chroot executes privileged su mount/chroot commands. Enable only if you trust this device.",
            source = "UbuntuManager"
        )
        if (approved) {
            _status.value = _status.value.copy(isRootedChrootMode = true, lastError = null)
            logManager.log("UbuntuManager", "Rooted chroot mode enabled by user", LogSeverity.WARNING)
        }
        return approved
    }

    suspend fun installUbuntu(): Result<Unit> = withContext(Dispatchers.IO) {
        _status.value = _status.value.copy(
            runState = EnvRunState.INSTALLING,
            downloadProgress = 0.05f,
            statusMessage = "Fetching Ubuntu 24.04 SHA256SUMS...",
            lastError = null
        )
        logManager.log("UbuntuManager", "Starting Ubuntu rootfs download", LogSeverity.INFO)

        runCatching {
            val (rootfsFilename, expectedSha) = fetchLatestRootfsAndSha256()
                ?: error("Could not find Ubuntu 24.04 arm64 rootfs in SHA256SUMS")
            val rootfsUrl = "$RELEASE_BASE_URL/$rootfsFilename"
            val tarFile = File(context.cacheDir, rootfsFilename)

            downloadFile(rootfsUrl, tarFile) { progress ->
                _status.value = _status.value.copy(
                    downloadProgress = 0.05f + (progress * 0.65f),
                    statusMessage = "Downloading $rootfsFilename (${(progress * 100).toInt()}%)..."
                )
            }

            _status.value = _status.value.copy(
                downloadProgress = 0.75f,
                statusMessage = "Verifying SHA-256 checksum..."
            )
            val actual = sha256Hex(tarFile)
            if (!actual.equals(expectedSha, ignoreCase = true)) {
                tarFile.delete()
                error("Ubuntu SHA-256 mismatch! Expected $expectedSha, got $actual")
            }

            _status.value = _status.value.copy(
                downloadProgress = 0.85f,
                statusMessage = "Extracting Ubuntu rootfs..."
            )
            if (ubuntuRootDir.exists()) ubuntuRootDir.deleteRecursively()
            ubuntuRootDir.mkdirs()

            val proc = ProcessBuilder(
                "/system/bin/tar", "-xzf", tarFile.absolutePath, "-C", ubuntuRootDir.absolutePath
            ).redirectErrorStream(true).start()
            val exit = proc.waitFor()
            tarFile.delete()

            if (exit != 0) error("tar extraction failed with exit code $exit")

            File(ubuntuRootDir, "etc/resolv.conf").apply {
                parentFile?.mkdirs()
                writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n")
            }

            _status.value = inspectStatus().copy(
                runState = EnvRunState.STOPPED,
                downloadProgress = 1f,
                statusMessage = "Ubuntu rootfs installed & verified"
            )
            logManager.log("UbuntuManager", "Ubuntu rootfs installed", LogSeverity.SUCCESS)
        }.onFailure { err ->
            val msg = err.localizedMessage ?: "Ubuntu installation failed"
            _status.value = _status.value.copy(
                runState = EnvRunState.ERROR,
                downloadProgress = 0f,
                statusMessage = "Installation failed",
                lastError = msg
            )
            logManager.log("UbuntuManager", "Ubuntu install failed", LogSeverity.ERROR, msg)
        }
    }

    suspend fun startUbuntu(): Result<String> = withContext(Dispatchers.IO) {
        if (!rootfsMarker.exists()) {
            return@withContext Result.failure(IllegalStateException("Ubuntu rootfs is not installed."))
        }

        val current = _status.value
        val session = terminalManager.createSession(
            name = "Ubuntu Shell",
            environment = if (current.isRootedChrootMode) EnvironmentKind.UBUNTU_CHROOT else EnvironmentKind.UBUNTU_PROOT,
            workingDir = ubuntuRootDir.absolutePath
        )

        if (current.isRootedChrootMode) {
            if (!permissionManager.readSnapshot().rootSuPresent) {
                return@withContext Result.failure(IllegalStateException("Root (su) is not available."))
            }
            val approved = confirmationGate.requestConfirmation(
                category = SensitiveActionCategory.SHELL_DESTRUCTIVE,
                title = "Start Rooted Ubuntu Chroot",
                description = "Mount /proc, /sys, /dev and enter chroot at ${ubuntuRootDir.absolutePath} using su.",
                source = "UbuntuManager"
            )
            if (!approved) {
                return@withContext Result.failure(SecurityException("Rooted chroot cancelled by user."))
            }
            val cmd = "su -c 'chroot ${ubuntuRootDir.absolutePath} /bin/sh -c \"cat /etc/os-release | head -n 2\"'"
            val res = terminalManager.executeCommand(session.id, cmd)
            if (res.isSuccess) {
                _status.value = _status.value.copy(runState = EnvRunState.RUNNING, statusMessage = "Rooted chroot active")
            }
            return@withContext res
        }

        // Non-root PRoot mode
        val prootBin = File(linuxManager.prefixDir, "bin/proot")
        if (!prootBin.exists()) {
            val msg = "Non-root Ubuntu requires 'proot' inside Linux Userspace. Install Linux Userspace & 'pkg install proot' first."
            _status.value = _status.value.copy(runState = EnvRunState.ERROR, lastError = msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }

        val prootCmd = "${prootBin.absolutePath} -0 -r ${ubuntuRootDir.absolutePath} -b /dev -b /proc -b /sys /bin/sh -c 'cat /etc/os-release | head -n 2'"
        val res = terminalManager.executeCommand(
            sessionId = session.id,
            command = prootCmd,
            envOverrides = linuxManager.buildEnvMap()
        )
        if (res.isSuccess) {
            _status.value = _status.value.copy(runState = EnvRunState.RUNNING, statusMessage = "PRoot Ubuntu running")
        } else {
            _status.value = _status.value.copy(
                runState = EnvRunState.ERROR,
                lastError = res.exceptionOrNull()?.localizedMessage
            )
        }
        res
    }

    fun stopUbuntu() {
        _status.value = inspectStatus().copy(runState = EnvRunState.STOPPED, statusMessage = "Ubuntu stopped")
        logManager.log("UbuntuManager", "Ubuntu stopped", LogSeverity.INFO)
    }

    suspend fun removeUbuntu(): Result<Unit> = withContext(Dispatchers.IO) {
        val approved = confirmationGate.requestConfirmation(
            category = SensitiveActionCategory.FILE_DELETE,
            title = "Remove Ubuntu Environment",
            description = "Delete all Ubuntu rootfs files at ${ubuntuRootDir.absolutePath}?",
            source = "UbuntuManager"
        )
        if (!approved) {
            return@withContext Result.failure(SecurityException("Removal cancelled by user."))
        }
        runCatching {
            ubuntuRootDir.deleteRecursively()
            _status.value = inspectStatus()
            logManager.log("UbuntuManager", "Ubuntu environment removed", LogSeverity.SUCCESS)
        }
    }

    private fun readOsPrettyName(): String {
        val lines = runCatching { rootfsMarker.readLines() }.getOrDefault(emptyList())
        val pretty = lines.firstOrNull { it.startsWith("PRETTY_NAME=") }
            ?.substringAfter("=")
            ?.trim('"')
        return pretty ?: "Ubuntu 24.04 LTS (arm64)"
    }

    private fun fetchLatestRootfsAndSha256(): Pair<String, String>? {
        return runCatching {
            val req = Request.Builder().url(SHA256SUMS_URL).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val line = resp.body?.string()?.lineSequence()
                    ?.filter { it.contains("base-arm64.tar.gz") }
                    ?.lastOrNull()
                    ?.trim() ?: return@use null
                val parts = line.split(Regex("\\s+"))
                if (parts.size < 2) return@use null
                val sha = parts[0].trim()
                val filename = parts[1].trim().removePrefix("*")
                filename to sha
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
        const val RELEASE_BASE_URL =
            "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release"
        const val SHA256SUMS_URL = "$RELEASE_BASE_URL/SHA256SUMS"
    }
}
