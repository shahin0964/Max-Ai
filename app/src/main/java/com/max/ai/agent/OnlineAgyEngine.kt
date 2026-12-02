package com.max.ai.agent

import com.max.ai.auth.AgyRuntimeManager
import com.max.ai.bridge.MaxBridgeManager

class OnlineAgyEngine(
    private val agyRuntime: AgyRuntimeManager,
    private val bridgeManager: MaxBridgeManager
) {
    suspend fun generateReply(prompt: String): Result<String> {
        val bridgeResult = bridgeManager.sendChat(prompt, autoApproveTools = true)
        if (bridgeResult != null) {
            return bridgeResult
        }
        return agyRuntime.runPrompt(prompt, autoApproveTools = true)
    }
}
