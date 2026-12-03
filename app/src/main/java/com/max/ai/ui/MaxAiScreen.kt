package com.max.ai.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.max.ai.MaxAiApplication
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
import com.max.ai.ui.screens.ActivityLogsScreen
import com.max.ai.ui.screens.AndroidAutomationScreen
import com.max.ai.ui.screens.DeveloperDashboardScreen
import com.max.ai.ui.screens.JarvisControlScreen
import com.max.ai.ui.screens.LinuxEnvironmentScreen
import com.max.ai.ui.screens.McpDashboardScreen
import com.max.ai.ui.screens.McpServerDetailScreen
import com.max.ai.ui.screens.MemoryTab
import com.max.ai.ui.screens.MoreRoute
import com.max.ai.ui.screens.MoreTab
import com.max.ai.ui.screens.PluginManagerScreen
import com.max.ai.ui.screens.SetupOnboardingScreen
import com.max.ai.ui.screens.UbuntuManagerScreen
import com.max.ai.ui.theme.MaxColors

@Composable
fun MaxAiScreen(
    app: MaxAiApplication,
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
    val moreBackStack = remember { mutableStateListOf(MoreRoute.HUB) }
    val moreRoute = moreBackStack.lastOrNull() ?: MoreRoute.HUB
    fun pushMoreRoute(route: MoreRoute) {
        if (moreBackStack.lastOrNull() != route) moreBackStack.add(route)
    }
    fun popMoreRoute() {
        if (moreBackStack.size > 1) {
            moreBackStack.removeAt(moreBackStack.lastIndex)
        } else {
            selectedTab = MaxTab.HOME
        }
    }
    var selectedMcpServerId by remember { mutableStateOf<String?>(null) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var draftText by remember { mutableStateOf("") }

    BackHandler(enabled = showAccountSheet || selectedTab != MaxTab.HOME || moreBackStack.size > 1) {
        when {
            showAccountSheet -> showAccountSheet = false
            selectedTab == MaxTab.MORE && moreBackStack.size > 1 -> popMoreRoute()
            selectedTab != MaxTab.HOME -> selectedTab = MaxTab.HOME
        }
    }

    val linuxStatus by app.linuxBootstrapManager.status.collectAsState()
    val ubuntuStatus by app.ubuntuManager.status.collectAsState()
    val bridgeStatus by app.maxBridgeManager.status.collectAsState()
    val mcpServers by app.mcpServerManager.servers.collectAsState()
    val mcpLogs by app.mcpServerManager.requestLogs.collectAsState()
    val terminalSessions by app.terminalManager.sessions.collectAsState()
    val permissions by app.permissionManager.snapshot.collectAsState()
    val tasks by app.taskManager.tasks.collectAsState()
    val jarvisConfig by app.jarvisManager.config.collectAsState()
    val plugins by app.pluginManager.plugins.collectAsState()
    val pluginLogs by app.pluginManager.pluginLogs.collectAsState()
    val activityLogs by app.activityLogManager.logs.collectAsState()
    val pendingConfirmation by app.confirmationGate.pending.collectAsState()

    val setupPrefs = remember {
        app.getSharedPreferences("max_setup_prefs", android.content.Context.MODE_PRIVATE)
    }
    var showOnboarding by remember {
        mutableStateOf(
            linuxStatus.runState == com.max.ai.env.EnvRunState.NOT_INSTALLED &&
                !setupPrefs.getBoolean("setup_skipped", false)
        )
    }

    if (showOnboarding) {
        SetupOnboardingScreen(
            status = linuxStatus,
            linuxManager = app.linuxBootstrapManager,
            onSetupComplete = {
                setupPrefs.edit().putBoolean("setup_skipped", true).apply()
                showOnboarding = false
            },
            onSkip = {
                setupPrefs.edit().putBoolean("setup_skipped", true).apply()
                showOnboarding = false
            }
        )
        return
    }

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

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Box(modifier = Modifier.fillMaxSize()) {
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
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 78.dp)
                    ) {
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
                    when (moreRoute) {
                        MoreRoute.HUB -> MoreTab(
                            selectedMode = uiState.mode,
                            isTtsEnabled = uiState.isTtsEnabled,
                            authStatus = authStatus,
                            bridgeStatus = bridgeStatus,
                            linuxStatus = linuxStatus,
                            ubuntuStatus = ubuntuStatus,
                            mcpServers = mcpServers,
                            permissions = permissions,
                            activeTasksCount = tasks.count { it.status == com.max.ai.jarvis.BackgroundTaskStatus.RUNNING },
                            activePluginsCount = plugins.count { it.enabled },
                            logsCount = activityLogs.size,
                            onModeSelected = onModeSelected,
                            onToggleTts = onToggleTts,
                            onOpenAntigravityAccount = { showAccountSheet = true },
                            onNavigateRoute = { pushMoreRoute(it) }
                        )

                        MoreRoute.DASHBOARD -> DeveloperDashboardScreen(
                            linuxStatus = linuxStatus,
                            ubuntuStatus = ubuntuStatus,
                            mcpServers = mcpServers,
                            terminalSessions = terminalSessions,
                            authStatus = authStatus,
                            plugins = plugins,
                            tasks = tasks,
                            permissions = permissions,
                            logs = activityLogs,
                            onBack = { popMoreRoute() },
                            onNavigate = { pushMoreRoute(it) }
                        )

                        MoreRoute.LINUX -> LinuxEnvironmentScreen(
                            status = linuxStatus,
                            terminalSessions = terminalSessions,
                            linuxManager = app.linuxBootstrapManager,
                            terminalManager = app.terminalManager,
                            onBack = { popMoreRoute() }
                        )

                        MoreRoute.UBUNTU -> UbuntuManagerScreen(
                            status = ubuntuStatus,
                            ubuntuManager = app.ubuntuManager,
                            onBack = { popMoreRoute() }
                        )

                        MoreRoute.MCP_DASHBOARD -> McpDashboardScreen(
                            servers = mcpServers,
                            mcpManager = app.mcpServerManager,
                            onSelectServer = { id ->
                                selectedMcpServerId = id
                                pushMoreRoute(MoreRoute.MCP_DETAIL)
                            },
                            onBack = { popMoreRoute() }
                        )

                        MoreRoute.MCP_DETAIL -> {
                            val srv = mcpServers.firstOrNull { it.config.id == selectedMcpServerId }
                            if (srv != null) {
                                McpServerDetailScreen(
                                    server = srv,
                                    requestLogs = mcpLogs,
                                    mcpManager = app.mcpServerManager,
                                    onBack = { popMoreRoute() }
                                )
                            } else {
                                popMoreRoute()
                            }
                        }

                        MoreRoute.AUTOMATION -> AndroidAutomationScreen(
                            permissions = permissions,
                            permissionManager = app.permissionManager,
                            mcpManager = app.mcpServerManager,
                            onBack = { popMoreRoute() }
                        )

                        MoreRoute.JARVIS -> JarvisControlScreen(
                            uiState = uiState,
                            jarvisConfig = jarvisConfig,
                            tasks = tasks,
                            jarvisManager = app.jarvisManager,
                            taskManager = app.taskManager,
                            onOrbClick = onOrbClick,
                            onBack = { popMoreRoute() }
                        )

                        MoreRoute.PLUGINS -> PluginManagerScreen(
                            plugins = plugins,
                            pluginLogs = pluginLogs,
                            pluginManager = app.pluginManager,
                            onBack = { popMoreRoute() }
                        )

                        MoreRoute.LOGS -> ActivityLogsScreen(
                            logs = activityLogs,
                            logManager = app.activityLogManager,
                            onAnalyzeWithAi = { prompt ->
                                onSubmitText(prompt)
                                selectedTab = MaxTab.CHAT
                            },
                            onBack = { popMoreRoute() }
                        )
                    }
                }
            }
            }

            FloatingPillNavBar(
                selectedTab = selectedTab,
                onTabSelected = { tab ->
                    if (tab == MaxTab.MORE && selectedTab == MaxTab.MORE) {
                        while (moreBackStack.size > 1) {
                            moreBackStack.removeAt(moreBackStack.lastIndex)
                        }
                    }
                    selectedTab = tab
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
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

    pendingConfirmation?.let { req ->
        AlertDialog(
            onDismissRequest = { app.confirmationGate.resolve(false) },
            containerColor = MaxColors.SurfaceGlass,
            title = { Text(req.title, color = MaxColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(req.category.label, color = MaxColors.ActionAmber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(req.description, color = MaxColors.TextPrimary, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Requested by: ${req.source}", color = MaxColors.TextMuted, fontSize = 11.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = { app.confirmationGate.resolve(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaxColors.ErrorRose)
                ) { Text("Approve") }
            },
            dismissButton = {
                TextButton(onClick = { app.confirmationGate.resolve(false) }) { Text("Deny") }
            }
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
