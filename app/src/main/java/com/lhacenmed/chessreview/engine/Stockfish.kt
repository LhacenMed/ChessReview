package com.lhacenmed.chessreview.engine

import java.io.Closeable
import java.io.IOException

private val WHITESPACE = Regex("\\s+")

/** One line of a multi-line analysis, as Stockfish gives it: the score is from the side to move's view. */
class EngineLine(val rank: Int, val depth: Int, val centipawns: Int?, val mate: Int?, val moves: List<String>)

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

    /** The best `lines` moves after thinking `millis` milliseconds, or null if no longer `wanted` (checked before
     *  starting, and after a stop() cut the search short). */
    fun analyse(fen: String, lines: Int, millis: Long, wanted: () -> Boolean): List<EngineLine>? {
        synchronized(guard) {
            if (!wanted()) return null // given up before stop() could reach the search
            send("setoption name MultiPV value $lines")
            send("position fen $fen")
            send("go movetime $millis")
            searching = true
        }
        val found = sortedMapOf<Int, EngineLine>()
        try {
            while (true) {
                val line = output.readLine() ?: throw IOException("Stockfish stopped")
                if (line.startsWith("bestmove")) break
                parseInfo(line)?.let { found[it.rank] = it }
            }
        } finally {
            synchronized(guard) { searching = false }
        }
        return found.values.toList().takeIf { wanted() }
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
    return EngineLine(
        rank = after("multipv")?.toIntOrNull() ?: 1,
        depth = after("depth")?.toIntOrNull() ?: 0,
        centipawns = words[score + 2].toIntOrNull().takeIf { words[score + 1] == "cp" },
        mate = words[score + 2].toIntOrNull().takeIf { words[score + 1] == "mate" },
        moves = words.subList(words.indexOf("pv") + 1, words.size),
    )
}
