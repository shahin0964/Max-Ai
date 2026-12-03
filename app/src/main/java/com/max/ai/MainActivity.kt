package com.max.ai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        (application as MaxAiApplication).permissionManager.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestStorageIfNeeded()

        lifecycleScope.launch {
            orchestrator.agyRuntime.openBrowserUrl.collectLatest { url ->
                openInExternalChrome(url)
            }
        }

        setContent {
            MaxAiTheme {
                val uiState by orchestrator.uiState.collectAsState()
                val authStatus by orchestrator.agyRuntime.authStatus.collectAsState()

                MaxAiScreen(
                    app = application as MaxAiApplication,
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
        (application as MaxAiApplication).permissionManager.refresh()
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

    private fun requestStorageIfNeeded() {
        val needed = listOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ).filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            storagePermissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun openInExternalChrome(url: String) {
        val uri = Uri.parse(url)
        val chromeIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.android.chrome")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallbackIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(chromeIntent) }
            .onFailure { runCatching { startActivity(fallbackIntent) } }
    }
}
