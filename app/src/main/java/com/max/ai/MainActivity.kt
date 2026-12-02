package com.max.ai

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.max.ai.ui.MaxAiScreen
import com.max.ai.ui.theme.MaxAiTheme
import kotlinx.coroutines.flow.collectLatest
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        lifecycleScope.launch {
            orchestrator.agyRuntime.openBrowserUrl.collectLatest { url ->
                val customTabs = CustomTabsIntent.Builder()
                    .setShowTitle(true)
                    .build()
                customTabs.launchUrl(this@MainActivity, Uri.parse(url))
            }
        }

        setContent {
            MaxAiTheme {
                val uiState by orchestrator.uiState.collectAsState()
                val authStatus by orchestrator.agyRuntime.authStatus.collectAsState()

                MaxAiScreen(
                    uiState = uiState,
                    authStatus = authStatus,
                    onModeSelected = orchestrator::setMode,
                    onToggleTts = orchestrator::toggleTts,
                    onOrbClick = { handleVoiceOrbClick() },
                    onSubmitText = orchestrator::submitQuery,
                    onSignInWithBrowser = {
                        orchestrator.agyRuntime.startSignIn()
                    },
                    onSubmitAuthCode = { code ->
                        orchestrator.agyRuntime.submitAuthCode(code)
                    },
                    onSignOut = {
                        orchestrator.agyRuntime.signOut()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        orchestrator.agyRuntime.refreshStatus()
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
