package com.max.ai.agent

import com.max.ai.auth.AgyRuntimeManager

class OnlineAgyEngine(
    private val agyRuntime: AgyRuntimeManager
) {
    suspend fun generateReply(prompt: String): Result<String> {
        return agyRuntime.runPrompt(prompt)
    }
}
