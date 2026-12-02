package com.max.ai.agent

import java.util.Locale

/**
 * Plug-in interface for an on-device LLM runtime (e.g., MediaPipe LLM Inference or llama.cpp).
 */
interface LocalLlmProvider {
    val isModelLoaded: Boolean
    suspend fun generate(prompt: String): String?
}

class OfflineBrainEngine(
    private val deviceActionExecutor: DeviceActionExecutor,
    private val localLlmProvider: LocalLlmProvider? = null
) {
    suspend fun process(query: String): Pair<String, EngineSource> {
        // 1. Fast local device actions
        val actionResult = deviceActionExecutor.tryExecute(query)
        if (actionResult.handled) {
            return actionResult.reply to EngineSource.OFFLINE_ACTION
        }

        // 2. On-device LLM if loaded
        if (localLlmProvider?.isModelLoaded == true) {
            val llmReply = localLlmProvider.generate(query)
            if (!llmReply.isNullOrBlank()) {
                return llmReply to EngineSource.OFFLINE_CORE
            }
        }

        // 3. Built-in offline conversational & math fallback
        val lower = query.lowercase(Locale.getDefault()).trim()
        val reply = when {
            lower in listOf("hi", "hello", "hey", "assalamualaikum", "salam") ->
                "Hey! Max Ai is running offline. Ask me to open an app, toggle flashlight, set an alarm, or sign in with Google for Online Gemini."

            lower.contains("who are you") || lower.contains("your name") ->
                "I am Max Ai, your offline-first Android voice assistant."

            else -> {
                val mathResult = evaluateSimpleMath(lower)
                mathResult
                    ?: "I'm currently in Offline Core mode. I can handle device actions (apps, flashlight, alarm, battery, notes) offline, or switch to Online mode with your Google account for full AI reasoning."
            }
        }
        return reply to EngineSource.OFFLINE_CORE
    }

    private fun evaluateSimpleMath(input: String): String? {
        val match = Regex("(\\d+(?:\\.\\d+)?)\\s*([+\\-*/x])\\s*(\\d+(?:\\.\\d+)?)").find(input)
            ?: return null
        val a = match.groupValues[1].toDoubleOrNull() ?: return null
        val op = match.groupValues[2]
        val b = match.groupValues[3].toDoubleOrNull() ?: return null
        val result = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*", "x" -> a * b
            "/" -> if (b != 0.0) a / b else return "Cannot divide by zero."
            else -> return null
        }
        val formatted = if (result % 1.0 == 0.0) result.toLong().toString() else String.format(Locale.US, "%.2f", result)
        return "The answer is $formatted."
    }
}
