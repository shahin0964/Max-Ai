package com.max.ai.env

enum class EnvironmentKind(val title: String, val subtitle: String, val requiresRoot: Boolean) {
    NATIVE_ANDROID(
        "Native Android Userspace",
        "Built-in Android /system/bin/sh + Inbuilt Antigravity (libagy.so)",
        false
    ),
    TERMUX_USERSPACE(
        "Termux-Compatible Linux Userspace",
        "App-sandboxed Debian/APT userspace (non-root, no VM)",
        false
    ),
    UBUNTU_PROOT(
        "Ubuntu Userspace (PRoot)",
        "Rootless Ubuntu 24.04 userspace via PRoot",
        false
    ),
    UBUNTU_CHROOT(
        "Ubuntu Chroot (Rooted)",
        "Kernel chroot mount requiring explicit su root approval",
        true
    )
}

enum class EnvRunState(val label: String) {
    NOT_INSTALLED("Not Installed"),
    INSTALLING("Installing"),
    STOPPED("Stopped"),
    RUNNING("Running"),
    ERROR("Error")
}

data class LinuxEnvironmentStatus(
    val activeKind: EnvironmentKind = EnvironmentKind.NATIVE_ANDROID,
    val runState: EnvRunState = EnvRunState.STOPPED,
    val version: String = "Not installed",
    val installProgress: Float = 0f,
    val statusMessage: String = "Native Android shell active",
    val storageBytes: Long = 0L,
    val installedTools: List<String> = emptyList(),
    val lastError: String? = null
)

data class UbuntuStatus(
    val distribution: String = "Ubuntu 24.04 LTS (arm64)",
    val runState: EnvRunState = EnvRunState.NOT_INSTALLED,
    val isRootedChrootMode: Boolean = false,
    val rootAvailable: Boolean = false,
    val prootAvailable: Boolean = false,
    val downloadProgress: Float = 0f,
    val statusMessage: String = "Not installed",
    val storageBytes: Long = 0L,
    val lastError: String? = null
)
