package com.max.ai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.max.ai.agent.AgentMode
import com.max.ai.agent.MaxAiUiState
import com.max.ai.auth.AuthStatus
import com.max.ai.ui.components.AccountOAuthSheet
import com.max.ai.ui.components.AgentTimeline
import com.max.ai.ui.components.ModeAndAccountHeader
import com.max.ai.ui.components.PulseVoiceOrb
import com.max.ai.ui.components.QuickCommandChips
import com.max.ai.ui.theme.MaxColors

@Composable
fun MaxAiScreen(
    uiState: MaxAiUiState,
    authStatus: AuthStatus,
    onModeSelected: (AgentMode) -> Unit,
    onToggleTts: () -> Unit,
    onOrbClick: () -> Unit,
    onSubmitText: (String) -> Unit,
    onSignInWithBrowser: () -> Unit,
    onSignOut: () -> Unit
) {
    var showAccountSheet by remember { mutableStateOf(false) }
    var draftText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaxColors.ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ModeAndAccountHeader(
            selectedMode = uiState.mode,
            authStatus = authStatus,
            isTtsEnabled = uiState.isTtsEnabled,
            onModeSelected = onModeSelected,
            onToggleTts = onToggleTts,
            onAccountClick = { showAccountSheet = true }
        )

        PulseVoiceOrb(
            phase = uiState.orbPhase,
            mode = uiState.mode,
            rmsDb = uiState.rmsDb,
            isOnlineReady = authStatus is AuthStatus.Ready && uiState.isOnlineNetworkAvailable,
            onClick = onOrbClick,
            modifier = Modifier.padding(top = 4.dp)
        )

        if (uiState.liveTranscript.isNotBlank()) {
            Text(
                text = "\"${uiState.liveTranscript}\"",
                color = MaxColors.OfflineEmerald,
                fontSize = 14.sp,
                fontStyle = FontStyle.Italic,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 6.dp)
            )
        } else {
            Spacer(modifier = Modifier.height(6.dp))
        }

        AgentTimeline(
            messages = uiState.messages,
            modifier = Modifier.weight(1f)
        )

        QuickCommandChips(
            onChipClick = { cmd -> onSubmitText(cmd) }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaxColors.SurfaceGlass)
                .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(28.dp))
                .padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = draftText,
                onValueChange = { draftText = it },
                placeholder = {
                    Text(
                        text = "Ask Max Ai or type a command...",
                        color = MaxColors.TextMuted,
                        fontSize = 14.sp
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (draftText.isNotBlank()) {
                            onSubmitText(draftText)
                            draftText = ""
                        }
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = MaxColors.TextPrimary,
                    unfocusedTextColor = MaxColors.TextPrimary,
                    cursorColor = MaxColors.OfflineEmerald
                ),
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(4.dp))

            IconButton(
                onClick = {
                    if (draftText.isNotBlank()) {
                        onSubmitText(draftText)
                        draftText = ""
                    }
                },
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send",
                    tint = if (draftText.isNotBlank()) MaxColors.OfflineEmerald else MaxColors.TextMuted
                )
            }
        }
    }

    if (showAccountSheet) {
        AccountOAuthSheet(
            authStatus = authStatus,
            onSignInWithBrowser = onSignInWithBrowser,
            onSignOut = onSignOut,
            onDismiss = { showAccountSheet = false }
        )
    }
}
