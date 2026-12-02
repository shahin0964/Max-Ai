package com.max.ai

import android.app.Application
import com.max.ai.agent.DeviceActionExecutor
import com.max.ai.agent.MaxAgentOrchestrator
import com.max.ai.agent.OfflineBrainEngine
import com.max.ai.agent.OnlineAgyEngine
import com.max.ai.auth.AgyRuntimeManager
import com.max.ai.voice.VoiceInputManager
import com.max.ai.voice.VoiceOutputManager

class MaxAiApplication : Application() {
    lateinit var orchestrator: MaxAgentOrchestrator
        private set

    override fun onCreate() {
        super.onCreate()
        val agyRuntime = AgyRuntimeManager(this)
        val voiceInput = VoiceInputManager(this)
        val voiceOutput = VoiceOutputManager(this)
        val actionExecutor = DeviceActionExecutor(this)
        val offlineBrain = OfflineBrainEngine(actionExecutor)
        val onlineAgy = OnlineAgyEngine(agyRuntime)

        orchestrator = MaxAgentOrchestrator(
            context = this,
            agyRuntime = agyRuntime,
            voiceInput = voiceInput,
            voiceOutput = voiceOutput,
            offlineBrain = offlineBrain,
            onlineAgy = onlineAgy
        )
    }

    override fun onTerminate() {
        orchestrator.release()
        super.onTerminate()
    }
}
