package com.atomicxshadow.chessanalysis

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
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
        installEngine()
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
            // The UI remains usable and will report that the local engine is unavailable.
        }
    }

    private fun copyAssetDirectory(assetPath: String, destination: File) {
        destination.mkdirs()
        val children = assets.list(assetPath) ?: emptyArray()
        for (name in children) {
            val childAsset = "$assetPath/$name"
            val childFile = File(destination, name)
            val nested = assets.list(childAsset)
            if (nested != null && nested.isNotEmpty()) {
                copyAssetDirectory(childAsset, childFile)
            } else {
                try { assets.open(childAsset).use { input -> childFile.outputStream().use { input.copyTo(it) } } }
                catch (_: Exception) { /* Empty directories and marker edge cases are skipped. */ }
            }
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

        @JavascriptInterface fun analyzeUciMoves(moves: String, depth: Int, callbackId: String) {
            io.execute {
                val result = runStockfish(moves, depth.coerceIn(8, 22))
                val json = JSONObject().put("ok", result != null).put("data", result ?: "")
                    .put("error", if (result == null) "Stockfish 19 engine is unavailable in this build." else "")
                runOnUiThread { web.evaluateJavascript("window.__nativeResult(" + JSONObject.quote(callbackId) + "," + JSONObject.quote(json.toString()) + ")", null) }
            }
        }
    }

    private fun runStockfish(moves: String, depth: Int): String? {
        val pathFile = File(filesDir, "stockfish_path")
        if (!pathFile.exists()) return null
        val engine = File(pathFile.readText().trim())
        if (!engine.exists()) return null
        return try {
            engine.setExecutable(true, false)
            val process = ProcessBuilder(engine.absolutePath).directory(engine.parentFile).redirectErrorStream(true).start()
            val input = process.outputStream.bufferedWriter()
            val output = process.inputStream.bufferedReader()
            input.write("uci\n"); input.flush()
            var line: String
            while (true) { line = output.readLine() ?: break; if (line == "uciok") break }
            input.write("isready\n"); input.flush()
            while (true) { line = output.readLine() ?: break; if (line == "readyok") break }
            val clean = moves.trim()
            input.write(if (clean.isEmpty()) "position startpos\n" else "position startpos moves $clean\n")
            input.write("go depth $depth\n"); input.flush()
            val lines = StringBuilder()
            while (true) { line = output.readLine() ?: break; lines.append(line).append('\n'); if (line.startsWith("bestmove ")) break }
            input.write("quit\n"); input.flush(); process.waitFor()
            lines.toString()
        } catch (_: Exception) { null }
    }
}
