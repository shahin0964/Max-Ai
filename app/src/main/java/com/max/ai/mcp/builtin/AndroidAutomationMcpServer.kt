package com.max.ai.mcp.builtin

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.max.ai.automation.MaxAccessibilityService
import com.max.ai.core.ConfirmationGate
import com.max.ai.core.SensitiveActionCategory
import com.max.ai.mcp.BuiltInMcpServer
import com.max.ai.mcp.McpToolDefinition
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

class AndroidAutomationMcpServer(
    private val context: Context,
    private val confirmationGate: ConfirmationGate
) : BuiltInMcpServer {
    override val serverId = "builtin_android_automation"
    override val serverName = "Android Automation MCP"
    override val description = "Accessibility UI tree, gestures, screenshots, app launching, foreground inspection."

    override fun listTools(): List<McpToolDefinition> = listOf(
        McpToolDefinition("get_ui_tree", "Read current screen Accessibility UI tree"),
        McpToolDefinition("get_foreground_app", "Inspect current foreground app package"),
        McpToolDefinition("tap", "Tap screen coordinates", """{"type":"object","properties":{"x":{"type":"number"},"y":{"type":"number"}},"required":["x","y"]}"""),
        McpToolDefinition("swipe", "Swipe or scroll between coordinates", """{"type":"object","properties":{"x1":{"type":"number"},"y1":{"type":"number"},"x2":{"type":"number"},"y2":{"type":"number"}},"required":["x1","y1","x2","y2"]}"""),
        McpToolDefinition("input_text", "Type text into focused input field", """{"type":"object","properties":{"text":{"type":"string"}},"required":["text"]}"""),
        McpToolDefinition("press_key", "Press BACK, HOME, or RECENTS", """{"type":"object","properties":{"key":{"type":"string"}},"required":["key"]}"""),
        McpToolDefinition("launch_app", "Launch installed application by name or package", """{"type":"object","properties":{"app":{"type":"string"}},"required":["app"]}"""),
        McpToolDefinition("take_screenshot", "Capture screen snapshot (Android 11+)")
    )

    override suspend fun callTool(name: String, arguments: JsonObject): Result<String> {
        val svc = MaxAccessibilityService.instance
        return when (name) {
            "get_foreground_app" -> Result.success(MaxAccessibilityService.foregroundPackage.value)
            "launch_app" -> {
                val app = arguments["app"]?.jsonPrimitive?.content.orEmpty()
                launchApp(app)
            }
            "get_ui_tree" -> svc?.let { Result.success(it.dumpUiTree()) }
                ?: Result.failure(IllegalStateException("Accessibility Service is not enabled."))
            "tap" -> {
                if (svc == null) return Result.failure(IllegalStateException("Accessibility Service is not enabled."))
                val x = arguments["x"]?.jsonPrimitive?.floatOrNull ?: 0f
                val y = arguments["y"]?.jsonPrimitive?.floatOrNull ?: 0f
                Result.success(if (svc.tapAt(x, y)) "Tapped ($x, $y)" else "Tap failed")
            }
            "swipe" -> {
                if (svc == null) return Result.failure(IllegalStateException("Accessibility Service is not enabled."))
                val x1 = arguments["x1"]?.jsonPrimitive?.floatOrNull ?: 0f
                val y1 = arguments["y1"]?.jsonPrimitive?.floatOrNull ?: 0f
                val x2 = arguments["x2"]?.jsonPrimitive?.floatOrNull ?: 0f
                val y2 = arguments["y2"]?.jsonPrimitive?.floatOrNull ?: 0f
                Result.success(if (svc.swipe(x1, y1, x2, y2)) "Swiped" else "Swipe failed")
            }
            "input_text" -> {
                if (svc == null) return Result.failure(IllegalStateException("Accessibility Service is not enabled."))
                val text = arguments["text"]?.jsonPrimitive?.content.orEmpty()
                Result.success(if (svc.inputTextOnFocused(text)) "Entered text" else "No focused editable field")
            }
            "press_key" -> {
                if (svc == null) return Result.failure(IllegalStateException("Accessibility Service is not enabled."))
                val key = arguments["key"]?.jsonPrimitive?.content?.uppercase().orEmpty()
                val action = when (key) {
                    "BACK" -> AccessibilityService.GLOBAL_ACTION_BACK
                    "HOME" -> AccessibilityService.GLOBAL_ACTION_HOME
                    "RECENTS" -> AccessibilityService.GLOBAL_ACTION_RECENTS
                    else -> return Result.failure(IllegalArgumentException("Unsupported key: $key"))
                }
                Result.success(if (svc.performGlobalAction(action)) "Pressed $key" else "Key press failed")
            }
            "take_screenshot" -> {
                if (svc == null) return Result.failure(IllegalStateException("Accessibility Service is not enabled."))
                val bytes = svc.captureScreenshotBytes()
                    ?: return Result.failure(IllegalStateException("Screenshot failed or requires Android 11+."))
                val outFile = File(context.cacheDir, "last_screenshot.png")
                outFile.writeBytes(bytes)
                Result.success("Screenshot saved to ${outFile.absolutePath} (${bytes.size} bytes)")
            }
            "uninstall_app" -> {
                val approved = confirmationGate.requestConfirmation(
                    SensitiveActionCategory.APP_UNINSTALL,
                    "Confirm App Uninstall",
                    "Uninstall package requested by Android Automation MCP.",
                    serverName
                )
                if (!approved) Result.failure(SecurityException("Cancelled by user"))
                else Result.failure(UnsupportedOperationException("Direct silent uninstall requires device owner or root."))
            }
            else -> Result.failure(IllegalArgumentException("Unknown tool: $name"))
        }
    }

    private fun launchApp(query: String): Result<String> {
        if (query.isBlank()) return Result.failure(IllegalArgumentException("Missing app name"))
        val pm = context.packageManager
        pm.getLaunchIntentForPackage(query)?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(it)
            return Result.success("Launched $query")
        }
        val main = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val match = pm.queryIntentActivities(main, PackageManager.MATCH_ALL).firstOrNull {
            it.loadLabel(pm).toString().contains(query, ignoreCase = true)
        } ?: return Result.failure(IllegalStateException("App '$query' not found"))

        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return Result.failure(IllegalStateException("Cannot launch '$query'"))
        context.startActivity(launch)
        return Result.success("Launched ${match.loadLabel(pm)}")
    }
}
