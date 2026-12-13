package com.lhacenmed.chessreview.engine

import java.io.Closeable
import java.io.IOException

private val WHITESPACE = Regex("\\s+")

/** One line of a multi-line analysis, as Stockfish gives it: the score is from the side to move's view. */
class EngineLine(
    val rank: Int, val depth: Int, val centipawns: Int?, val mate: Int?, val moves: List<String>,
    val nodesPerSecond: Long = 0,
)

/** A Stockfish process spoken to over UCI. One search at a time; stop() may come from any thread. */
class Stockfish(executable: String, threads: Int, hashMb: Int) : Closeable {
    private val process = ProcessBuilder(executable).redirectErrorStream(true).start()
    private val input = process.outputStream.bufferedWriter()
    private val output = process.inputStream.bufferedReader()
    private val guard = Any() // guards searching and writes to Stockfish
    private var searching = false

    init {
        send("uci")
        awaitLine("uciok")
        send("setoption name Threads value $threads")
        send("setoption name Hash value $hashMb")
        send("isready")
        awaitLine("readyok")
    }

    /**
     * Searches `fen` for `millis` milliseconds (0: until stop()), giving `onUpdate` the best `lines` so far each time
     * they change, best first. Returns false without searching if no longer `wanted`.
     */
    fun analyse(fen: String, lines: Int, millis: Long, wanted: () -> Boolean, onUpdate: (List<EngineLine>) -> Unit): Boolean {
        synchronized(guard) {
            if (!wanted()) return false // given up before stop() could reach the search
            send("setoption name MultiPV value $lines")
            send("position fen $fen")
            send(if (millis > 0) "go movetime $millis" else "go infinite")
            searching = true
        }
        val found = sortedMapOf<Int, EngineLine>()
        try {
            while (true) {
                val line = output.readLine() ?: throw IOException("Stockfish stopped")
                if (line.startsWith("bestmove")) break
                val info = parseInfo(line) ?: continue
                found[info.rank] = info
                // Lower lines may still be from the last depth: one of them can repeat a move now ranked higher.
                onUpdate(found.values.distinctBy { it.moves.first() })
            }
        } finally {
            synchronized(guard) { searching = false }
        }
        return true
    }

    fun stop() = synchronized(guard) { if (searching) send("stop") }

    private fun send(command: String) = synchronized(guard) {
        input.write(command)
        input.newLine()
        input.flush()
    }

    private fun awaitLine(expected: String) {
        while (true) {
            val line = output.readLine() ?: throw IOException("Stockfish did not start")
            if (line.trim() == expected) return
        }
    }

    override fun close() {
        runCatching { send("quit") }
        process.destroy()
    }
}

/** A UCI info line with a principal variation, or null. */
internal fun parseInfo(line: String): EngineLine? {
    val words = line.trim().split(WHITESPACE) // runs of spaces would otherwise give empty "moves"
    if (words.firstOrNull() != "info" || "pv" !in words || "lowerbound" in words || "upperbound" in words) return null
    fun after(word: String) = words.indexOf(word).takeIf { it >= 0 }?.let { words.getOrNull(it + 1) }
    val score = words.indexOf("score").takeIf { it >= 0 } ?: return null
    val moves = words.subList(words.indexOf("pv") + 1, words.size)
    if (moves.isEmpty()) return null
    return EngineLine(
        rank = after("multipv")?.toIntOrNull() ?: 1,
        depth = after("depth")?.toIntOrNull() ?: 0,
        centipawns = words[score + 2].toIntOrNull().takeIf { words[score + 1] == "cp" },
        mate = words[score + 2].toIntOrNull().takeIf { words[score + 1] == "mate" },
        moves = moves,
        nodesPerSecond = after("nps")?.toLongOrNull() ?: 0,
    )
}
