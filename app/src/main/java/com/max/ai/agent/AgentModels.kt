package com.max.ai.agent

enum class AgentMode(val label: String) {
    AUTO("Auto"),
    OFFLINE("Offline"),
    ONLINE("Online")
}

enum class OrbPhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

enum class EngineSource(val badge: String) {
    OFFLINE_ACTION("Device Action"),
    OFFLINE_CORE("Offline Core"),
    ONLINE_GEMINI("Online Gemini"),
    SYSTEM("System")
}

data class AgentMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val source: EngineSource = EngineSource.SYSTEM,
    val actionTag: String? = null
)

data class DeviceActionResult(
    val handled: Boolean,
    val reply: String = "",
    val actionTag: String? = null
)
