package com.max.ai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Schedule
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.max.ai.agent.AgentMode
import com.max.ai.agent.MaxAiUiState
import com.max.ai.auth.AuthStatus
import com.max.ai.ui.components.AccountOAuthSheet
import com.max.ai.ui.components.AgentTimeline
import com.max.ai.ui.components.FloatingPillNavBar
import com.max.ai.ui.components.MaxTab
import com.max.ai.ui.components.ModeAndAccountHeader
import com.max.ai.ui.components.PulseVoiceOrb
import com.max.ai.ui.components.QuickCommandChips
import com.max.ai.ui.screens.MemoryTab
import com.max.ai.ui.screens.MoreTab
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
    onSubmitAuthCode: (String) -> Unit,
    onSignOut: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(MaxTab.HOME) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var draftText by remember { mutableStateOf("") }

    val isOnlineReady = authStatus is AuthStatus.Ready && uiState.isOnlineNetworkAvailable

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaxColors.ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        ModeAndAccountHeader(
            selectedMode = uiState.mode,
            authStatus = authStatus,
            isTtsEnabled = uiState.isTtsEnabled,
            onModeSelected = onModeSelected,
            onToggleTts = onToggleTts,
            onAccountClick = { showAccountSheet = true }
        )

        Box(modifier = Modifier.weight(1f)) {
            when (selectedTab) {
                MaxTab.HOME -> {
                    HomeTabContent(
                        uiState = uiState,
                        isOnlineReady = isOnlineReady,
                        onOrbClick = onOrbClick,
                        onQuickAction = { cmd ->
                            onSubmitText(cmd)
                            selectedTab = MaxTab.CHAT
                        }
                    )
                }

                MaxTab.CHAT -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        AgentTimeline(
                            messages = uiState.messages,
                            modifier = Modifier.weight(1f)
                        )
                        QuickCommandChips(onChipClick = onSubmitText)
                        ChatInputBar(
                            draftText = draftText,
                            onDraftChange = { draftText = it },
                            onSend = {
                                if (draftText.isNotBlank()) {
                                    onSubmitText(draftText)
                                    draftText = ""
                                }
                            }
                        )
                    }
                }

                MaxTab.VOICE -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        PulseVoiceOrb(
                            phase = uiState.orbPhase,
                            mode = uiState.mode,
                            rmsDb = uiState.rmsDb,
                            isOnlineReady = isOnlineReady,
                            onClick = onOrbClick
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        val displayText = if (uiState.liveTranscript.isNotBlank()) {
                            "\"${uiState.liveTranscript}\""
                        } else {
                            uiState.messages.lastOrNull { !it.isUser }?.text.orEmpty()
                        }
                        Text(
                            text = displayText,
                            color = if (uiState.liveTranscript.isNotBlank()) MaxColors.OfflineEmerald else MaxColors.TextPrimary,
                            fontSize = 15.sp,
                            fontStyle = if (uiState.liveTranscript.isNotBlank()) FontStyle.Italic else FontStyle.Normal,
                            textAlign = TextAlign.Center,
                            lineHeight = 22.sp
                        )
                    }
                }

                MaxTab.MEMORY -> MemoryTab()

                MaxTab.MORE -> {
                    MoreTab(
                        selectedMode = uiState.mode,
                        isTtsEnabled = uiState.isTtsEnabled,
                        authStatus = authStatus,
                        onModeSelected = onModeSelected,
                        onToggleTts = onToggleTts,
                        onOpenAntigravityAccount = { showAccountSheet = true }
                    )
                }
            }
        }

        FloatingPillNavBar(
            selectedTab = selectedTab,
            onTabSelected = { selectedTab = it }
        )
    }

    if (showAccountSheet) {
        AccountOAuthSheet(
            authStatus = authStatus,
            onSignInWithBrowser = onSignInWithBrowser,
            onSubmitAuthCode = onSubmitAuthCode,
            onSignOut = onSignOut,
            onDismiss = { showAccountSheet = false }
        )
    }
}

@Composable
private fun HomeTabContent(
    uiState: MaxAiUiState,
    isOnlineReady: Boolean,
    onOrbClick: () -> Unit,
    onQuickAction: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(4.dp))
        PulseVoiceOrb(
            phase = uiState.orbPhase,
            mode = uiState.mode,
            rmsDb = uiState.rmsDb,
            isOnlineReady = isOnlineReady,
            onClick = onOrbClick
        )

        if (uiState.liveTranscript.isNotBlank()) {
            Text(
                text = "\"${uiState.liveTranscript}\"",
                color = MaxColors.OfflineEmerald,
                fontSize = 14.sp,
                fontStyle = FontStyle.Italic,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 6.dp)
            )
        } else {
            Spacer(modifier = Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HomeActionCard(
                icon = Icons.Rounded.Schedule,
                title = "Time",
                accent = MaxColors.OfflineEmerald,
                onClick = { onQuickAction("What time is it?") },
                modifier = Modifier.weight(1f)
            )
            HomeActionCard(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "Battery",
                accent = MaxColors.OnlineCyan,
                onClick = { onQuickAction("Check battery") },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HomeActionCard(
                icon = Icons.Rounded.FlashlightOn,
                title = "Flashlight",
                accent = MaxColors.ActionAmber,
                onClick = { onQuickAction("Turn on flashlight") },
                modifier = Modifier.weight(1f)
            )
            HomeActionCard(
                icon = Icons.Rounded.Notes,
                title = "My Notes",
                accent = MaxColors.OnlineViolet,
                onClick = { onQuickAction("Show my notes") },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        val lastReply = uiState.messages.lastOrNull { !it.isUser }
        if (lastReply != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaxColors.SurfaceGlass)
                    .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = lastReply.source.badge.uppercase(),
                    color = MaxColors.OfflineEmerald,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = lastReply.text,
                    color = MaxColors.TextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    maxLines = 4
                )
            }
        }
    }
}

@Composable
private fun HomeActionCard(
    icon: ImageVector,
    title: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaxColors.SurfaceGlass)
            .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = accent,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            color = MaxColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ChatInputBar(
    draftText: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MaxColors.SurfaceGlass)
            .border(1.dp, MaxColors.BorderSubtle, RoundedCornerShape(28.dp))
            .padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = draftText,
            onValueChange = onDraftChange,
            placeholder = {
                Text(
                    text = "Ask Max Ai or type a command...",
                    color = MaxColors.TextMuted,
                    fontSize = 14.sp
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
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
            onClick = onSend,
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
