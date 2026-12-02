package com.max.ai.jarvis

import android.content.Context
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class JarvisConfigState(
    val handsFreeEnabled: Boolean = false,
    val wakePhrase: String = "Hey Max",
    val speechEngineName: String = "Android SpeechRecognizer",
    val voiceOutputEngineName: String = "Android TextToSpeech",
    val speechRecognitionAvailable: Boolean = false,
    val offlineSpeechNote: String = "Offline STT depends on installed Android offline speech pack."
)

class JarvisManager(context: Context) {
    private val prefs = context.getSharedPreferences("max_jarvis_prefs", Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(
        JarvisConfigState(
            handsFreeEnabled = prefs.getBoolean("hands_free", false),
            wakePhrase = prefs.getString("wake_phrase", "Hey Max") ?: "Hey Max",
            speechRecognitionAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        )
    )
    val config: StateFlow<JarvisConfigState> = _config.asStateFlow()

    fun setHandsFree(enabled: Boolean) {
        prefs.edit().putBoolean("hands_free", enabled).apply()
        _config.value = _config.value.copy(handsFreeEnabled = enabled)
    }

    fun setWakePhrase(phrase: String) {
        val clean = phrase.trim().ifBlank { "Hey Max" }
        prefs.edit().putString("wake_phrase", clean).apply()
        _config.value = _config.value.copy(wakePhrase = clean)
    }
}
