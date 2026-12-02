package com.max.ai.mcp.builtin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.webkit.WebView
import android.webkit.WebViewClient
import com.max.ai.mcp.BuiltInMcpServer
import com.max.ai.mcp.McpToolDefinition
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.FileOutputStream

class BrowserMcpServer(private val context: Context) : BuiltInMcpServer {
    override val serverId = "builtin_browser"
    override val serverName = "Browser MCP"
    override val description = "Open URLs, read page text, click/type/scroll via JS, manage tabs, and capture screenshots."

    private val tabs = mutableListOf<WebView>()
    private var activeTabIndex = -1

    override fun listTools(): List<McpToolDefinition> = listOf(
        McpToolDefinition("open_url", "Open a URL in a browser tab", """{"type":"object","properties":{"url":{"type":"string"},"new_tab":{"type":"boolean"}},"required":["url"]}"""),
        McpToolDefinition("read_page_text", "Read visible text content of active tab"),
        McpToolDefinition("click_element", "Click element matching CSS selector", """{"type":"object","properties":{"selector":{"type":"string"}},"required":["selector"]}"""),
        McpToolDefinition("type_text", "Type text into input matching CSS selector", """{"type":"object","properties":{"selector":{"type":"string"},"text":{"type":"string"}},"required":["selector","text"]}"""),
        McpToolDefinition("scroll", "Scroll page vertically by pixels", """{"type":"object","properties":{"dy":{"type":"integer"}}}"""),
        McpToolDefinition("go_back", "Navigate back"),
        McpToolDefinition("go_forward", "Navigate forward"),
        McpToolDefinition("capture_screenshot", "Capture screenshot of active WebView tab"),
        McpToolDefinition("list_tabs", "List open browser tabs")
    )

    override suspend fun callTool(name: String, arguments: JsonObject): Result<String> {
        return when (name) {
            "open_url" -> {
                val url = arguments["url"]?.jsonPrimitive?.content.orEmpty()
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    return Result.failure(IllegalArgumentException("Only http/https URLs are supported."))
                }
                val newTab = arguments["new_tab"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                openUrl(url, newTab)
            }
            "read_page_text" -> evalJs("document.body ? document.body.innerText.slice(0, 12000) : ''")
            "click_element" -> {
                val sel = escapeJs(arguments["selector"]?.jsonPrimitive?.content.orEmpty())
                evalJs("(function(){var el=document.querySelector('$sel');if(!el)return 'Not found';el.click();return 'Clicked';})()")
            }
            "type_text" -> {
                val sel = escapeJs(arguments["selector"]?.jsonPrimitive?.content.orEmpty())
                val txt = escapeJs(arguments["text"]?.jsonPrimitive?.content.orEmpty())
                evalJs("(function(){var el=document.querySelector('$sel');if(!el)return 'Not found';el.focus();el.value='$txt';el.dispatchEvent(new Event('input',{bubbles:true}));return 'Typed';})()")
            }
            "scroll" -> {
                val dy = arguments["dy"]?.jsonPrimitive?.intOrNull ?: 600
                evalJs("window.scrollBy(0, $dy); 'Scrolled $dy'")
            }
            "go_back" -> withContext(Dispatchers.Main) {
                val wv = currentWebView() ?: return@withContext Result.failure(IllegalStateException("No active tab"))
                if (wv.canGoBack()) {
                    wv.goBack()
                    Result.success("Navigated back")
                } else {
                    Result.success("Cannot go back")
                }
            }
            "go_forward" -> withContext(Dispatchers.Main) {
                val wv = currentWebView() ?: return@withContext Result.failure(IllegalStateException("No active tab"))
                if (wv.canGoForward()) {
                    wv.goForward()
                    Result.success("Navigated forward")
                } else {
                    Result.success("Cannot go forward")
                }
            }
            "capture_screenshot" -> captureWebViewScreenshot()
            "list_tabs" -> withContext(Dispatchers.Main) {
                if (tabs.isEmpty()) Result.success("No open tabs.")
                else Result.success(tabs.mapIndexed { idx, wv ->
                    val mark = if (idx == activeTabIndex) "*" else " "
                    "$mark[$idx] ${wv.title ?: "Untitled"} (${wv.url ?: "about:blank"})"
                }.joinToString("\n"))
            }
            else -> Result.failure(IllegalArgumentException("Unknown tool: $name"))
        }
    }

    private suspend fun openUrl(url: String, newTab: Boolean): Result<String> = withContext(Dispatchers.Main) {
        val loaded = CompletableDeferred<String>()
        val wv = if (tabs.isEmpty() || newTab) {
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                layout(0, 0, 1080, 1920)
                tabs.add(this)
                activeTabIndex = tabs.lastIndex
            }
        } else {
            tabs[activeTabIndex]
        }

        wv.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                if (!loaded.isCompleted) {
                    loaded.complete("Loaded: ${view?.title ?: ""} ($finishedUrl)")
                }
            }
        }
        wv.loadUrl(url)
        val msg = withTimeoutOrNull(15_000L) { loaded.await() } ?: "Loading started: $url"
        Result.success(msg)
    }

    private suspend fun evalJs(script: String): Result<String> = withContext(Dispatchers.Main) {
        val wv = currentWebView() ?: return@withContext Result.failure(IllegalStateException("No active browser tab"))
        val deferred = CompletableDeferred<String>()
        wv.evaluateJavascript(script) { result ->
            deferred.complete(result ?: "null")
        }
        val out = withTimeoutOrNull(5_000L) { deferred.await() } ?: "JS evaluation timed out"
        Result.success(out)
    }

    private suspend fun captureWebViewScreenshot(): Result<String> = withContext(Dispatchers.Main) {
        val wv = currentWebView() ?: return@withContext Result.failure(IllegalStateException("No active browser tab"))
        runCatching {
            val width = wv.width.takeIf { it > 0 } ?: 1080
            val height = wv.height.takeIf { it > 0 } ?: 1920
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            wv.draw(canvas)
            val outFile = File(context.cacheDir, "browser_screenshot.png")
            FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 85, it) }
            "Saved browser screenshot to ${outFile.absolutePath}"
        }
    }

    private fun currentWebView(): WebView? =
        if (activeTabIndex in tabs.indices) tabs[activeTabIndex] else null

    private fun escapeJs(raw: String): String =
        raw.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n")
}
