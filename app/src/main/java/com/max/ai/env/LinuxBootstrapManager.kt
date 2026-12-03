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
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Base64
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

    fun buildEnvMap(): Map<String, String> {
        val certPem = File(prefixDir, "etc/tls/cert.pem")
        return mapOf(
            "PREFIX" to prefixDir.absolutePath,
            "HOME" to homeDir.absolutePath,
            "PATH" to "${File(prefixDir, "bin").absolutePath}:/system/bin",
            "LD_LIBRARY_PATH" to File(prefixDir, "lib").absolutePath,
            "TMPDIR" to File(prefixDir, "tmp").apply { mkdirs() }.absolutePath,
            "SSL_CERT_FILE" to certPem.absolutePath,
            "CURL_CA_BUNDLE" to certPem.absolutePath,
            "SSL_CERT_DIR" to "/system/etc/security/cacerts",
            "APT_CONFIG" to File(prefixDir, "etc/apt/apt.conf").absolutePath,
            "DPKG_ADMINDIR" to File(prefixDir, "var/lib/dpkg").absolutePath
        )
    }

    suspend fun installBootstrap(): Result<Unit> {
        val expectedSha = withContext(Dispatchers.IO) {
            fetchExpectedSha256(CHECKSUMS_URL, "bootstrap-aarch64.zip")
        }
        return installBundle(
            zipUrl = BOOTSTRAP_URL,
            expectedSha256 = expectedSha,
            label = "Termux bootstrap-aarch64.zip"
        )
    }

    suspend fun installBundle(
        zipUrl: String,
        expectedSha256: String? = null,
        label: String = "Custom Linux Bundle"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanUrl = zipUrl.trim()
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
            return@withContext Result.failure(IllegalArgumentException("Invalid bundle URL"))
        }

        _status.value = _status.value.copy(
            runState = EnvRunState.INSTALLING,
            installProgress = 0.05f,
            statusMessage = "Checking $label...",
            lastError = null
        )
        logManager.log("LinuxBootstrap", "Starting install from $cleanUrl", LogSeverity.INFO)

        runCatching {
            val resolvedSha = expectedSha256?.trim()?.takeIf { it.isNotBlank() }
                ?: fetchExpectedSha256("$cleanUrl.sha256", cleanUrl.substringAfterLast('/'))

            val archiveFile = File(context.cacheDir, "linux_bundle.zip")
            if (archiveFile.exists()) archiveFile.delete()

            _status.value = _status.value.copy(
                installProgress = 0.1f,
                statusMessage = "Downloading $label..."
            )
            downloadFile(cleanUrl, archiveFile) { progress ->
                _status.value = _status.value.copy(
                    installProgress = 0.1f + (progress * 0.55f),
                    statusMessage = "Downloading (${(progress * 100).toInt()}%)..."
                )
            }

            if (resolvedSha != null) {
                _status.value = _status.value.copy(
                    installProgress = 0.7f,
                    statusMessage = "Verifying SHA-256 checksum..."
                )
                val actualSha = sha256Hex(archiveFile)
                if (!actualSha.equals(resolvedSha, ignoreCase = true)) {
                    archiveFile.delete()
                    error("SHA-256 mismatch! Expected $resolvedSha, got $actualSha")
                }
            }

            _status.value = _status.value.copy(
                installProgress = 0.8f,
                statusMessage = "Extracting & relocating prefix..."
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
            markExecutables(File(prefixDir, "lib/apt/methods"))
            relocateTermuxPrefix()

            val finalState = inspectEnvironment().copy(
                runState = EnvRunState.RUNNING,
                installProgress = 1f,
                statusMessage = "Environment installed & verified"
            )
            _status.value = finalState
            logManager.log("LinuxBootstrap", "Bundle installed successfully", LogSeverity.SUCCESS)
        }.onFailure { err ->
            val msg = err.localizedMessage ?: "Bundle installation failed"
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

    suspend fun installStandardDevTools(sessionId: String? = null): Pair<String?, Result<String>> {
        val bash = File(prefixDir, "bin/bash")
        if (!bash.exists()) {
            return null to Result.failure(IllegalStateException("Install Linux userspace first."))
        }
        relocateTermuxPrefixIfNeeded()
        // Pin official Termux CDN mirror so apt-get never fails on a dead random mirror
        File(prefixDir, "etc/apt/sources.list").apply {
            parentFile?.mkdirs()
            writeText("deb https://packages.termux.dev/apt/termux-main stable main\n")
        }
        val cmd = "apt-get update -y && apt-get install -y -o Dpkg::Options::=\"--force-confold\" proot git python nodejs-lts curl"
        val res = runPackageCommand(cmd, sessionId = sessionId)
        refresh()
        return res
    }

    suspend fun runPackageCommand(cmd: String, sessionId: String? = null): Pair<String?, Result<String>> {
        val bash = File(prefixDir, "bin/bash")
        if (!bash.exists()) {
            return null to Result.failure(IllegalStateException("Install Linux userspace first."))
        }
        relocateTermuxPrefixIfNeeded()
        val sid = sessionId ?: terminalManager.createSession(
            name = "Package Manager",
            environment = EnvironmentKind.TERMUX_USERSPACE,
            workingDir = homeDir.absolutePath
        ).id
        val env = buildEnvMap() + ("DEBIAN_FRONTEND" to "noninteractive")
        val res = terminalManager.executeCommand(
            sessionId = sid,
            command = cmd,
            timeoutMs = 180_000L,
            envOverrides = env,
            shellBinary = bash.absolutePath
        )
        return sid to res
    }

    suspend fun repairEnvironment(): Result<Unit> = withContext(Dispatchers.IO) {
        if (!prefixDir.exists()) {
            return@withContext installBootstrap()
        }
        runCatching {
            markExecutables(File(prefixDir, "bin"))
            markExecutables(File(prefixDir, "libexec"))
            markExecutables(File(prefixDir, "lib/apt/methods"))
            relocateTermuxPrefix()
            File(prefixDir, "tmp").mkdirs()
            _status.value = inspectEnvironment().copy(
                runState = EnvRunState.STOPPED,
                statusMessage = "Permissions, prefix paths and tmp directory repaired"
            )
            logManager.log("LinuxBootstrap", "Environment repaired", LogSeverity.SUCCESS)
        }
    }

    private fun relocateTermuxPrefixIfNeeded() {
        val pkgFile = File(prefixDir, "bin/pkg")
        val sources = File(prefixDir, "etc/apt/sources.list")
        val aptConf = File(prefixDir, "etc/apt/apt.conf")
        val needsPkgReloc = pkgFile.exists() && runCatching {
            pkgFile.readText().contains("/data/data/com.termux")
        }.getOrDefault(false)
        val needsSourcesReloc = sources.exists() && runCatching {
            sources.readText().contains("/data/data/com.termux")
        }.getOrDefault(false)
        val needsAptConf = !aptConf.exists() || runCatching {
            val txt = aptConf.readText()
            !txt.contains(prefixDir.absolutePath) ||
                !txt.contains("Acquire::https::CaInfo") ||
                !txt.contains("Dir::Bin::apt-key")
        }.getOrDefault(true)
        val certPem = File(prefixDir, "etc/tls/cert.pem")
        val needsCert = !certPem.exists() || certPem.length() < 1024L

        if (needsPkgReloc || needsSourcesReloc || needsAptConf || needsCert) {
            markExecutables(File(prefixDir, "lib/apt/methods"))
            relocateTermuxPrefix()
        } else {
            markExecutables(File(prefixDir, "lib/apt/methods"))
        }
    }

    private fun relocateTermuxPrefix() {
        val oldPrefix = "/data/data/com.termux/files/usr"
        val oldHome = "/data/data/com.termux/files/home"
        val newPrefix = prefixDir.absolutePath
        val newHome = homeDir.absolutePath

        val targets = listOf(
            File(prefixDir, "bin"),
            File(prefixDir, "libexec"),
            File(prefixDir, "etc")
        )
        targets.forEach { root ->
            if (!root.exists()) return@forEach
            root.walkTopDown().filter { it.isFile && it.length() < 512_000L }.forEach { file ->
                runCatching {
                    val bytes = file.readBytes()
                    if (bytes.size >= 4 && bytes[0] == 0x7F.toByte() && bytes[1] == 'E'.code.toByte() &&
                        bytes[2] == 'L'.code.toByte() && bytes[3] == 'F'.code.toByte()
                    ) {
                        return@runCatching
                    }
                    val text = bytes.toString(Charsets.UTF_8)
                    if (text.contains(oldPrefix) || text.contains(oldHome)) {
                        val wasExec = file.canExecute()
                        file.writeText(text.replace(oldPrefix, newPrefix).replace(oldHome, newHome))
                        if (wasExec) file.setExecutable(true, false)
                    }
                }
            }
        }

        val certPem = ensureCaCertificatesPem()

        // Write apt.conf so compiled apt binary uses our sandboxed prefix & CA bundle instead of /data/data/com.termux
        File(prefixDir, "var/lib/apt/lists/partial").mkdirs()
        File(prefixDir, "var/cache/apt/archives/partial").mkdirs()
        File(prefixDir, "var/log/apt").mkdirs()
        File(prefixDir, "etc/apt/apt.conf").apply {
            parentFile?.mkdirs()
            writeText(
                """
                Dir "$newPrefix";
                Dir::State "$newPrefix/var/lib/apt";
                Dir::State::status "$newPrefix/var/lib/dpkg/status";
                Dir::Cache "$newPrefix/var/cache/apt";
                Dir::Etc "$newPrefix/etc/apt";
                Dir::Etc::sourcelist "$newPrefix/etc/apt/sources.list";
                Dir::Etc::sourceparts "$newPrefix/etc/apt/sources.list.d";
                Dir::Etc::parts "$newPrefix/etc/apt/apt.conf.d";
                Dir::Etc::trusted "$newPrefix/etc/apt/trusted.gpg";
                Dir::Etc::trustedparts "$newPrefix/etc/apt/trusted.gpg.d";
                Dir::Log "$newPrefix/var/log/apt";
                Dir::Bin::dpkg "$newPrefix/bin/dpkg";
                Dir::Bin::methods "$newPrefix/lib/apt/methods";
                Dir::Bin::apt-key "$newPrefix/bin/apt-key";
                Dir::Bin::gpg "$newPrefix/bin/gpgv";
                DPkg::Options:: "--admindir=$newPrefix/var/lib/dpkg";
                Acquire::https::CaInfo "${certPem.absolutePath}";
                Acquire::https::Verify-Peer "true";
                Acquire::https::Verify-Host "true";
                Acquire::AllowInsecureRepositories "false";
                """.trimIndent() + "\n"
            )
        }
    }

    private fun ensureCaCertificatesPem(): File {
        val certPem = File(prefixDir, "etc/tls/cert.pem")
        if (certPem.exists() && certPem.length() > 1024L) {
            return certPem
        }
        val altCert = File(prefixDir, "etc/ssl/certs/ca-certificates.crt")
        if (altCert.exists() && altCert.length() > 1024L) {
            certPem.parentFile?.mkdirs()
            altCert.copyTo(certPem, overwrite = true)
            return certPem
        }
        // Export Android system root CAs so apt/curl HTTPS works without preinstalled ca-certificates
        runCatching {
            val ks = KeyStore.getInstance("AndroidCAStore")
            ks.load(null, null)
            val sb = StringBuilder()
            val encoder = Base64.getMimeEncoder(64, "\n".toByteArray())
            val aliases = ks.aliases()
            while (aliases.hasMoreElements()) {
                val alias = aliases.nextElement()
                val cert = ks.getCertificate(alias) ?: continue
                sb.appendLine("-----BEGIN CERTIFICATE-----")
                sb.appendLine(encoder.encodeToString(cert.encoded))
                sb.appendLine("-----END CERTIFICATE-----")
            }
            if (sb.isNotEmpty()) {
                certPem.parentFile?.mkdirs()
                certPem.writeText(sb.toString())
            }
        }
        return certPem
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
