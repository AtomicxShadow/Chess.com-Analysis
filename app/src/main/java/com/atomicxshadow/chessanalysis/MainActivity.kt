package com.atomicxshadow.chessanalysis

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var web: WebView
    private val io = Executors.newSingleThreadExecutor()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = WebViewClient()
        web.webChromeClient = WebChromeClient()
        web.addJavascriptInterface(Bridge(), "Android")
        setContentView(web)
        web.loadUrl("file:///android_asset/index.html")
    }

    inner class Bridge {
        @JavascriptInterface fun fetchJson(url: String, callbackId: String) {
            io.execute {
                val result = try {
                    val c = URL(url).openConnection() as HttpURLConnection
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
                    .put("error", if (result == null) "Stockfish engine is not installed in this build yet." else "")
                runOnUiThread { web.evaluateJavascript("window.__nativeResult(" + JSONObject.quote(callbackId) + "," + JSONObject.quote(json.toString()) + ")", null) }
            }
        }
    }

    private fun runStockfish(moves: String, depth: Int): String? {
        val engine = java.io.File(filesDir, "stockfish")
        if (!engine.exists()) return null
        return try {
            engine.setExecutable(true)
            val process = ProcessBuilder(engine.absolutePath).redirectErrorStream(true).start()
            val input = process.outputStream.bufferedWriter()
            val output = process.inputStream.bufferedReader()
            input.write("uci\n"); input.flush()
            var line: String
            while (true) { line = output.readLine() ?: break; if (line == "uciok") break }
            input.write("isready\n"); input.flush()
            while (true) { line = output.readLine() ?: break; if (line == "readyok") break }
            val clean = moves.trim()
            input.write(if (clean.isEmpty()) "position startpos\n" else "position startpos moves " + clean + "\n")
            input.write("go depth " + depth + "\n"); input.flush()
            val lines = StringBuilder()
            while (true) { line = output.readLine() ?: break; lines.append(line).append('\n'); if (line.startsWith("bestmove ")) break }
            input.write("quit\n"); input.flush(); process.waitFor()
            lines.toString()
        } catch (_: Exception) { null }
    }
}
