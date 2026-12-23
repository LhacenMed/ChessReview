package com.lhacenmed.chessreview.review

import com.lhacenmed.chessreview.chess.parsePgn
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Reviews a real game with a desktop Stockfish and prints every verdict and what the coach says, to hold up against a
 * published review. Skipped where no Stockfish is on the PATH. Run: ./gradlew :app:testDebugUnitTest --tests '*ReviewHarness*' -i
 */
class ReviewHarness {
    @Test fun `review a game`() {
        val stockfish = System.getenv("PATH").split(':').map { File(it, "stockfish") }.firstOrNull { it.canExecute() }
        assumeTrue("no stockfish on the PATH", stockfish != null)
        val net = ProcessBuilder(stockfish!!.path).start().run {
            outputStream.bufferedWriter().apply { write("uci\nquit\n"); flush() }
            inputStream.bufferedReader().readLines().first { "EvalFile" in it }.substringAfter("default ").trim()
        }
        val game = parsePgn(javaClass.getResource("/games/italian-qg2-mate.pgn")!!.readText())
        val reviewer = Reviewer(stockfish.path, net)
        val evals = runBlocking { reviewer.evaluate(game.positions, System.getProperty("nodes")?.toInt() ?: 1_000_000, 4) }
        val report = report(game.positions, evals, "0-1")
        report.moves.forEach { move ->
            val p = move.played
            val n = p.position.fen.split(' ')[5]
            val arrows = move.advice.arrows.joinToString { "${it.kind}:${squareName(it.from)}${squareName(it.to)}" }
            println("$n${if (p.white) "." else "..."} ${move.position.san} ${move.verdict} ${p.after.eval.text} [$arrows] ${move.advice.text}")
        }
        for ((name, side) in listOf("White" to report.white, "Black" to report.black))
            println("$name ${"%.1f".format(side.accuracy)} ${side.rating} ${MoveClass.entries.joinToString { "${it.title} ${side.counts[it] ?: 0}" }}")
    }

    private fun squareName(square: Int) = "${'a' + square % 8}${square / 8 + 1}"
}
