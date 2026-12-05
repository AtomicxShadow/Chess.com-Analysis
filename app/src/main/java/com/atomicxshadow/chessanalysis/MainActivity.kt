package com.atomicxshadow.chessanalysis

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var web: WebView
    private val io = Executors.newSingleThreadExecutor()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        io.execute { installEngine() }
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = WebViewClient()
        web.webChromeClient = WebChromeClient()
        web.addJavascriptInterface(Bridge(), "Android")
        setContentView(web)
        web.loadUrl("file:///android_asset/index.html")
    }

    private fun installEngine() {
        try {
            val root = File(filesDir, "stockfish_engine")
            val marker = assets.open("engine/engine_path.txt").bufferedReader().use { it.readText().trim() }
            copyAssetDirectory("engine", root)
            val binary = File(root, marker)
            binary.setExecutable(true, false)
            File(filesDir, "stockfish_path").writeText(binary.absolutePath)
        } catch (_: Exception) {
            // Keep the app usable if an engine asset is missing.
        }
    }

    private fun copyAssetDirectory(assetPath: String, destination: File) {
        destination.mkdirs()
        for (name in assets.list(assetPath) ?: emptyArray()) {
            val childAsset = "$assetPath/$name"
            val childFile = File(destination, name)
            val nested = assets.list(childAsset)
            if (nested != null && nested.isNotEmpty()) copyAssetDirectory(childAsset, childFile)
            else try { assets.open(childAsset).use { input -> childFile.outputStream().use { input.copyTo(it) } } } catch (_: Exception) {}
        }
    }

    inner class Bridge {
        @JavascriptInterface fun fetchJson(url: String, callbackId: String) {
            io.execute {
                val result = try {
                    val parsed = URL(url)
                    require(parsed.protocol == "https" && parsed.host == "api.chess.com") { "Only the official Chess.com API is allowed." }
                    val c = parsed.openConnection() as HttpURLConnection
                    c.connectTimeout = 12000
                    c.readTimeout = 20000
                    c.setRequestProperty("User-Agent", "ChessComAnalysis/0.1 (Android)")
                    c.setRequestProperty("Accept", "application/json")
                    val text = c.inputStream.bufferedReader().use { it.readText() }
                    c.disconnect()
                    JSONObject().put("ok", true).put("data", text).toString()
                } catch (e: Exception) {
                    JSONObject().put("ok", false).put("error", e.message ?: "Network error").toString()
                }
                runOnUiThread { web.evaluateJavascript("window.__nativeResult(" + JSONObject.quote(callbackId) + "," + JSONObject.quote(result) + ")", null) }
            }
        }

        @JavascriptInterface fun analyzeGame(movesCsv: String, sacrificesCsv: String, depth: Int, callbackId: String) {
            io.execute {
                val result = try {
                    val pathFile = File(filesDir, "stockfish_path")
                    if (!pathFile.exists()) throw IllegalStateException("Stockfish 19 engine is not installed.")
                    val moves = if (movesCsv.isBlank()) emptyList() else movesCsv.split(",")
                    val sacrifices = if (sacrificesCsv.isBlank()) emptyList() else sacrificesCsv.split(",").map { it == "1" }
                    val analyzed = StockfishAnalyzer(File(pathFile.readText().trim())).analyze(moves, sacrifices, depth.coerceIn(8, 16))
                        ?: throw IllegalStateException("Stockfish analysis failed.")
                    JSONObject().put("ok", true).put("data", analyzed.toString()).toString()
                } catch (e: Exception) {
                    JSONObject().put("ok", false).put("error", e.message ?: "Analysis error").toString()
                }
                runOnUiThread { web.evaluateJavascript("window.__nativeResult(" + JSONObject.quote(callbackId) + "," + JSONObject.quote(result) + ")", null) }
            }
        }
    }
}
