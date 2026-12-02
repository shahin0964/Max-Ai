package com.max.ai

import android.app.Application
import com.max.ai.agent.DeviceActionExecutor
import com.max.ai.agent.MaxAgentOrchestrator
import com.max.ai.agent.OfflineBrainEngine
import com.max.ai.agent.OnlineGeminiEngine
import com.max.ai.auth.AuthRepository
import com.max.ai.voice.VoiceInputManager
import com.max.ai.voice.VoiceOutputManager

class MaxAiApplication : Application() {
    lateinit var orchestrator: MaxAgentOrchestrator
        private set

    override fun onCreate() {
        super.onCreate()
        val authRepository = AuthRepository(this)
        val voiceInput = VoiceInputManager(this)
        val voiceOutput = VoiceOutputManager(this)
        val actionExecutor = DeviceActionExecutor(this)
        val offlineBrain = OfflineBrainEngine(actionExecutor)
        val onlineGemini = OnlineGeminiEngine(authRepository)

        orchestrator = MaxAgentOrchestrator(
            context = this,
            authRepository = authRepository,
            voiceInput = voiceInput,
            voiceOutput = voiceOutput,
            offlineBrain = offlineBrain,
            onlineGemini = onlineGemini
        )
    }

    override fun onTerminate() {
        orchestrator.release()
        super.onTerminate()
    }
}
