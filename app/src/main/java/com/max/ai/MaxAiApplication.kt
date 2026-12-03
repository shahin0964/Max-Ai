package com.max.ai

import android.app.Application
import com.max.ai.agent.DeviceActionExecutor
import com.max.ai.agent.MaxAgentOrchestrator
import com.max.ai.agent.OfflineBrainEngine
import com.max.ai.agent.OnlineAgyEngine
import com.max.ai.auth.AgyRuntimeManager
import com.max.ai.bridge.MaxBridgeManager
import com.max.ai.core.ActivityLogManager
import com.max.ai.core.ConfirmationGate
import com.max.ai.core.LogSeverity
import com.max.ai.core.PermissionManager
import com.max.ai.env.LinuxBootstrapManager
import com.max.ai.env.TerminalManager
import com.max.ai.env.UbuntuManager
import com.max.ai.jarvis.JarvisManager
import com.max.ai.jarvis.TaskManager
import com.max.ai.mcp.McpClientManager
import com.max.ai.mcp.McpServerManager
import com.max.ai.mcp.builtin.AndroidAutomationMcpServer
import com.max.ai.mcp.builtin.BrowserMcpServer
import com.max.ai.mcp.builtin.FileSystemMcpServer
import com.max.ai.mcp.builtin.NotesMemoryMcpServer
import com.max.ai.mcp.builtin.TerminalMcpServer
import com.max.ai.plugins.PluginManager
import com.max.ai.voice.VoiceInputManager
import com.max.ai.voice.VoiceOutputManager

class MaxAiApplication : Application() {
    lateinit var activityLogManager: ActivityLogManager
        private set
    lateinit var permissionManager: PermissionManager
        private set
    lateinit var confirmationGate: ConfirmationGate
        private set
    lateinit var terminalManager: TerminalManager
        private set
    lateinit var linuxBootstrapManager: LinuxBootstrapManager
        private set
    lateinit var ubuntuManager: UbuntuManager
        private set
    lateinit var mcpClientManager: McpClientManager
        private set
    lateinit var mcpServerManager: McpServerManager
        private set
    lateinit var taskManager: TaskManager
        private set
    lateinit var jarvisManager: JarvisManager
        private set
    lateinit var pluginManager: PluginManager
        private set
    lateinit var maxBridgeManager: MaxBridgeManager
        private set
    lateinit var orchestrator: MaxAgentOrchestrator
        private set

    override fun onCreate() {
        super.onCreate()
        activityLogManager = ActivityLogManager(this)
        installCrashHandler()
        permissionManager = PermissionManager(this)
        confirmationGate = ConfirmationGate(activityLogManager)
        terminalManager = TerminalManager(this, activityLogManager, confirmationGate)
        linuxBootstrapManager = LinuxBootstrapManager(this, activityLogManager, terminalManager)
        ubuntuManager = UbuntuManager(
            this,
            activityLogManager,
            permissionManager,
            confirmationGate,
            linuxBootstrapManager,
            terminalManager
        )

        mcpClientManager = McpClientManager(this)
        val builtInServers = listOf(
            AndroidAutomationMcpServer(this, confirmationGate),
            TerminalMcpServer(terminalManager),
            FileSystemMcpServer(this, confirmationGate),
            BrowserMcpServer(this),
            NotesMemoryMcpServer(this)
        )
        mcpServerManager = McpServerManager(this, mcpClientManager, activityLogManager, builtInServers)
        taskManager = TaskManager(activityLogManager)
        jarvisManager = JarvisManager(this)
        pluginManager = PluginManager(this, activityLogManager)

        val agyRuntime = AgyRuntimeManager(this)
        maxBridgeManager = MaxBridgeManager(this, agyRuntime, activityLogManager)
        maxBridgeManager.start()
        val voiceInput = VoiceInputManager(this)
        val voiceOutput = VoiceOutputManager(this)
        val actionExecutor = DeviceActionExecutor(this)
        val offlineBrain = OfflineBrainEngine(actionExecutor)
        val onlineAgy = OnlineAgyEngine(agyRuntime, maxBridgeManager)

        orchestrator = MaxAgentOrchestrator(
            context = this,
            agyRuntime = agyRuntime,
            voiceInput = voiceInput,
            voiceOutput = voiceOutput,
            offlineBrain = offlineBrain,
            onlineAgy = onlineAgy
        )
        activityLogManager.log("MaxAiApplication", "Initialized Max Ai Core", LogSeverity.SUCCESS)
    }

    override fun onTerminate() {
        maxBridgeManager.stop()
        orchestrator.release()
        super.onTerminate()
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val trace = android.util.Log.getStackTraceString(throwable)
                activityLogManager.log(
                    component = "CrashHandler",
                    event = "Uncaught crash on ${thread.name}: ${throwable.javaClass.simpleName}",
                    severity = LogSeverity.ERROR,
                    details = trace.take(1500)
                )
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
