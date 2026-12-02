package com.max.ai.agent

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.max.ai.auth.AuthRepository
import com.max.ai.auth.AuthStatus
import com.max.ai.voice.VoiceInputManager
import com.max.ai.voice.VoiceInputState
import com.max.ai.voice.VoiceOutputManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

data class MaxAiUiState(
    val mode: AgentMode = AgentMode.AUTO,
    val orbPhase: OrbPhase = OrbPhase.IDLE,
    val rmsDb: Float = 0f,
    val liveTranscript: String = "",
    val isOnlineNetworkAvailable: Boolean = false,
    val isTtsEnabled: Boolean = true,
    val messages: List<AgentMessage> = listOf(
        AgentMessage(
            isUser = false,
            text = "Max Ai ready. Tap the orb to speak offline, or connect Google in Accounts for Online Gemini.",
            source = EngineSource.OFFLINE_CORE
        )
    )
)

class MaxAgentOrchestrator(
    private val context: Context,
    val authRepository: AuthRepository,
    private val voiceInput: VoiceInputManager,
    private val voiceOutput: VoiceOutputManager,
    private val offlineBrain: OfflineBrainEngine,
    private val onlineGemini: OnlineGeminiEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _uiState = MutableStateFlow(
        MaxAiUiState(isOnlineNetworkAvailable = checkNetworkAvailable())
    )
    val uiState: StateFlow<MaxAiUiState> = _uiState.asStateFlow()

    init {
        observeVoiceInput()
        observeVoiceOutput()
    }

    private fun observeVoiceInput() {
        scope.launch {
            voiceInput.state.collectLatest { inputState ->
                when (inputState) {
                    is VoiceInputState.Idle -> {
                        if (_uiState.value.orbPhase == OrbPhase.LISTENING) {
                            _uiState.value = _uiState.value.copy(
                                orbPhase = OrbPhase.IDLE,
                                rmsDb = 0f,
                                liveTranscript = ""
                            )
                        }
                    }

                    is VoiceInputState.Listening -> {
                        _uiState.value = _uiState.value.copy(
                            orbPhase = OrbPhase.LISTENING,
                            rmsDb = inputState.rmsDb,
                            liveTranscript = inputState.partialText
                        )
                    }

                    is VoiceInputState.Result -> {
                        voiceInput.resetToIdle()
                        submitQuery(inputState.text)
                    }

                    is VoiceInputState.Error -> {
                        voiceInput.resetToIdle()
                        _uiState.value = _uiState.value.copy(
                            orbPhase = OrbPhase.IDLE,
                            rmsDb = 0f,
                            liveTranscript = ""
                        )
                        appendMessage(
                            AgentMessage(
                                isUser = false,
                                text = inputState.message,
                                source = EngineSource.SYSTEM
                            )
                        )
                    }
                }
            }
        }
    }

    private fun observeVoiceOutput() {
        scope.launch {
            voiceOutput.isSpeaking.collectLatest { speaking ->
                if (speaking) {
                    _uiState.value = _uiState.value.copy(orbPhase = OrbPhase.SPEAKING)
                } else if (_uiState.value.orbPhase == OrbPhase.SPEAKING) {
                    _uiState.value = _uiState.value.copy(orbPhase = OrbPhase.IDLE)
                }
            }
        }
    }

    fun setMode(mode: AgentMode) {
        _uiState.value = _uiState.value.copy(
            mode = mode,
            isOnlineNetworkAvailable = checkNetworkAvailable()
        )
    }

    fun toggleTts() {
        val next = !_uiState.value.isTtsEnabled
        if (!next) voiceOutput.stop()
        _uiState.value = _uiState.value.copy(isTtsEnabled = next)
    }

    fun onOrbTapped() {
        when (_uiState.value.orbPhase) {
            OrbPhase.LISTENING -> voiceInput.stopListening()
            OrbPhase.SPEAKING -> voiceOutput.stop()
            OrbPhase.THINKING -> Unit
            OrbPhase.IDLE -> {
                val preferOffline = _uiState.value.mode == AgentMode.OFFLINE || !checkNetworkAvailable()
                voiceInput.startListening(preferOffline = preferOffline)
            }
        }
    }

    fun submitQuery(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return

        voiceOutput.stop()
        appendMessage(AgentMessage(isUser = true, text = query))
        _uiState.value = _uiState.value.copy(
            orbPhase = OrbPhase.THINKING,
            rmsDb = 0f,
            liveTranscript = "",
            isOnlineNetworkAvailable = checkNetworkAvailable()
        )

        scope.launch {
            val (reply, source) = routeQuery(query)
            appendMessage(AgentMessage(isUser = false, text = reply, source = source))
            if (_uiState.value.isTtsEnabled) {
                voiceOutput.speak(reply)
            } else {
                _uiState.value = _uiState.value.copy(orbPhase = OrbPhase.IDLE)
            }
        }
    }

    private suspend fun routeQuery(query: String): Pair<String, EngineSource> {
        val mode = _uiState.value.mode
        val networkUp = checkNetworkAvailable()
        val isSignedIn = authRepository.authStatus.value is AuthStatus.Ready

        // 1. Offline mode: strictly local
        if (mode == AgentMode.OFFLINE) {
            return offlineBrain.process(query)
        }

        // 2. Always execute fast local device actions first (even in Auto/Online)
        val offlinePreview = offlineBrain.process(query)
        if (offlinePreview.second == EngineSource.OFFLINE_ACTION) {
            return offlinePreview
        }

        // 3. Online or Auto with network + Google OAuth Ready
        if (networkUp && isSignedIn) {
            val onlineResult = onlineGemini.generateReply(query)
            if (onlineResult.isSuccess) {
                return onlineResult.getOrThrow() to EngineSource.ONLINE_GEMINI
            }
            val err = onlineResult.exceptionOrNull()?.localizedMessage ?: "Online request failed."
            return "Online Gemini failed ($err). Falling back offline:\n${offlinePreview.first}" to EngineSource.OFFLINE_CORE
        }

        // 4. Explicit Online mode requested but missing network or login
        if (mode == AgentMode.ONLINE) {
            return if (!networkUp) {
                "No internet connection. Switching to Offline Core:\n${offlinePreview.first}" to EngineSource.OFFLINE_CORE
            } else {
                "Online mode needs your Google account. Tap the Account pill at the top to sign in with your browser." to EngineSource.SYSTEM
            }
        }

        // 5. Auto fallback to Offline Core
        return offlinePreview
    }

    private fun appendMessage(message: AgentMessage) {
        _uiState.value = _uiState.value.copy(
            messages = _uiState.value.messages + message
        )
    }

    private fun checkNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun release() {
        voiceInput.stopListening()
        voiceOutput.shutdown()
        authRepository.dispose()
    }
}
