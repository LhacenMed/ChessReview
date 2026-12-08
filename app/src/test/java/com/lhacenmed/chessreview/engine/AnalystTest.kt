package com.lhacenmed.chessreview.engine

import com.lhacenmed.chessreview.chess.START_FEN
import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.chess.play
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Runs the analyst on the computer's own Stockfish, where there is one. */
class AnalystTest {
    private val stockfish = listOf("/usr/bin/stockfish", "${System.getProperty("user.home")}/.local/bin/stockfish")
        .firstOrNull { File(it).canExecute() }

    private fun Analyst.awaitKnown(fen: String, timeoutMs: Long): List<Line>? {
        val until = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < until) {
            known.value[analysisKey(fen, 1)]?.let { return it }
            Thread.sleep(20)
        }
        return null
    }

    @Test
    fun theNextPositionIsPredictedSoItIsAnsweredAtOnce() {
        assumeTrue(stockfish != null)
        val analyst = Analyst(stockfish!!)
        analyst.want(START_FEN, 1)
        val lines = analyst.awaitKnown(START_FEN, 10_000)!!
        assertEquals(LINES, lines.size)
        val next = play(explore(START_FEN), lines[0].move).fen
        assertTrue("the best move's position is predicted", analyst.awaitKnown(next, 15_000) != null)
        val asked = System.currentTimeMillis()
        analyst.want(next, 1)
        assertTrue(analyst.awaitKnown(next, 50) != null)
        assertTrue(System.currentTimeMillis() - asked < 50)
    }

    @Test
    fun aNewRequestStopsTheOldOne() {
        assumeTrue(stockfish != null)
        val analyst = Analyst(stockfish!!)
        val slow = "r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3"
        analyst.want(slow, 10)
        Thread.sleep(200)
        analyst.want(START_FEN, 1)
        assertTrue("answered within its own think time", analyst.awaitKnown(START_FEN, 4_000) != null)
        assertEquals(null, analyst.known.value[analysisKey(slow, 10)])
    }
}

class ParseInfoTest {
    @Test
    fun extraSpacesGiveNoEmptyMoves() {
        val line = parseInfo("info depth 20 seldepth 28 multipv 2 score cp -31 nodes 1 pv e2e4  e7e5 g1f3 \r")!!
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), line.moves)
        assertEquals(2, line.rank)
        assertEquals(-31, line.centipawns)
    }
}
