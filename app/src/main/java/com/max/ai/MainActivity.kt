package com.max.ai

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.max.ai.ui.MaxAiScreen
import com.max.ai.ui.theme.MaxAiTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val orchestrator by lazy {
        (application as MaxAiApplication).orchestrator
    }

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            orchestrator.onOrbTapped()
        }
    }

    private val oauthLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        lifecycleScope.launch {
            orchestrator.authRepository.handleSignInResult(result.data)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MaxAiTheme {
                val uiState by orchestrator.uiState.collectAsState()
                val authStatus by orchestrator.authRepository.authStatus.collectAsState()

                MaxAiScreen(
                    uiState = uiState,
                    authStatus = authStatus,
                    onModeSelected = orchestrator::setMode,
                    onToggleTts = orchestrator::toggleTts,
                    onOrbClick = { handleVoiceOrbClick() },
                    onSubmitText = orchestrator::submitQuery,
                    onSignInWithBrowser = {
                        val intent = orchestrator.authRepository.createSignInIntent()
                        if (intent != null) {
                            oauthLauncher.launch(intent)
                        }
                    },
                    onSignOut = {
                        orchestrator.authRepository.signOut()
                    }
                )
            }
        }
    }

    private fun handleVoiceOrbClick() {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasMic) {
            orchestrator.onOrbTapped()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}
