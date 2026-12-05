package com.atomicxshadow.chessanalysis

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class StockfishAnalyzer(private val engine: File) {
    private data class Eval(val cp: Int, val bestMove: String)

    fun analyze(moves: List<String>, sacrifices: List<Boolean>, depth: Int): JSONArray? {
        if (!engine.exists()) return null
        var process: Process? = null
        try {
            engine.setExecutable(true, false)
            process = ProcessBuilder(engine.absolutePath).directory(engine.parentFile).redirectErrorStream(true).start()
            val writer = process.outputStream.bufferedWriter()
            val reader = process.inputStream.bufferedReader()
            writer.write("uci\n"); writer.flush()
            readUntil(reader, "uciok")
            writer.write("setoption name Threads value 2\n")
            writer.write("setoption name Hash value 48\n")
            writer.write("isready\n"); writer.flush()
            readUntil(reader, "readyok")

            val prefix = ArrayList<String>()
            var before = evaluate(writer, reader, prefix, depth)
            val output = JSONArray()
            for (i in moves.indices) {
                val move = moves[i].trim()
                if (!move.matches(Regex("[a-h][1-8][a-h][1-8][qrbn]?"))) continue
                val moverBest = before.bestMove
                prefix.add(move)
                val after = evaluate(writer, reader, prefix, depth)
                val moverAfterCp = -after.cp
                var loss = (before.cp + after.cp).coerceAtLeast(0)
                val isBest = moverBest == move
                if (isBest) loss = 0
                val missedWin = before.cp >= 250 && moverAfterCp < 100
                val brilliant = i < sacrifices.size && sacrifices[i] && loss <= 15 && !isBest && !missedWin
                val category = when {
                    missedWin -> "missed_win"
                    brilliant -> "brilliant"
                    isBest || loss <= 5 -> "best"
                    loss <= 15 -> "excellent"
                    loss <= 35 -> "good"
                    loss <= 75 -> "inaccuracy"
                    loss <= 150 -> "mistake"
                    else -> "blunder"
                }
                output.put(JSONObject()
                    .put("ply", i + 1)
                    .put("played", move)
                    .put("best", moverBest)
                    .put("lossCp", loss)
                    .put("beforeCp", before.cp)
                    .put("afterMoverCp", moverAfterCp)
                    .put("category", category))
                before = after
            }
            writer.write("quit\n"); writer.flush()
            process.waitFor()
            return output
        } catch (_: Exception) {
            try { process?.destroyForcibly() } catch (_: Exception) {}
            return null
        }
    }

    private fun evaluate(writer: java.io.BufferedWriter, reader: java.io.BufferedReader, moves: List<String>, depth: Int): Eval {
        val position = if (moves.isEmpty()) "position startpos\n" else "position startpos moves ${moves.joinToString(" ")}\n"
        writer.write(position)
        writer.write("go depth $depth\n")
        writer.flush()
        var cp = 0
        var best = "0000"
        while (true) {
            val line = reader.readLine() ?: throw IllegalStateException("Stockfish stopped unexpectedly")
            if (line.startsWith("info ") && line.contains(" score ")) {
                val parts = line.split(Regex("\\s+"))
                val scoreIndex = parts.indexOf("score")
                if (scoreIndex >= 0 && scoreIndex + 2 < parts.size) {
                    val value = parts[scoreIndex + 2].toIntOrNull()
                    if (value != null) cp = if (parts[scoreIndex + 1] == "mate") {
                        if (value > 0) 10000 - value else -10000 - value
                    } else value
                }
            }
            if (line.startsWith("bestmove ")) {
                best = line.split(Regex("\\s+")).getOrNull(1) ?: "0000"
                break
            }
        }
        return Eval(cp, best)
    }

    private fun readUntil(reader: java.io.BufferedReader, expected: String) {
        while (true) {
            val line = reader.readLine() ?: throw IllegalStateException("Stockfish handshake failed")
            if (line == expected) return
        }
    }
}
