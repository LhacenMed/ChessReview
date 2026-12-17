package com.lhacenmed.chessreview.engine

import com.lhacenmed.chessreview.chess.START_FEN
import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.chess.play
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Runs the analyst on the computer's own Stockfish, where there is one. */
class AnalystTest {
    private val stockfish = listOf("/usr/bin/stockfish", "${System.getProperty("user.home")}/.local/bin/stockfish")
        .firstOrNull { File(it).canExecute() }

    private fun Analyst.await(timeoutMs: Long, done: (Analysis) -> Boolean): Analysis? {
        val until = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < until) {
            analysis.value?.takeIf(done)?.let { return it }
            Thread.sleep(10)
        }
        return null
    }

    @Test
    fun linesStreamInAndDeepenUntilTheTimeIsUp() {
        assumeTrue(stockfish != null)
        val analyst = Analyst(stockfish!!, network = "")
        analyst.want(explore(START_FEN), 2, 2)
        // the first request also starts Stockfish
        val first = analyst.await(5_000) { it.fen == START_FEN && it.lines.isNotEmpty() }!!
        assertTrue("a move before the time is up", first.thinking)
        val last = analyst.await(8_000) { it.fen == START_FEN && !it.thinking }!!
        assertEquals(LINES, last.lines.size)
        assertEquals("no move twice", LINES, last.lines.map { it.move }.distinct().size)
        assertTrue(last.depth > first.depth)
    }

    @Test
    fun aNewRequestStopsTheOldOne() {
        assumeTrue(stockfish != null)
        val analyst = Analyst(stockfish!!, network = "")
        val slow = "r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3"
        analyst.want(explore(slow), 0, 2)
        assertTrue(analyst.await(2_000) { it.fen == slow && it.lines.isNotEmpty() } != null)
        val next = play(explore(START_FEN), "e2e4")
        analyst.want(next, 1, 2)
        assertTrue("answered within its own think time", analyst.await(3_000) { it.fen == next.fen && !it.thinking } != null)
    }
}

class StopTest {
    private val stockfish = listOf("/usr/bin/stockfish", "${System.getProperty("user.home")}/.local/bin/stockfish")
        .firstOrNull { File(it).canExecute() }

    @Test
    fun aStopEndsTheSearchAndKeepsItsLines() {
        assumeTrue(stockfish != null)
        val analyst = Analyst(stockfish!!, network = "")
        analyst.want(explore(START_FEN), 0, 1)
        val until = System.currentTimeMillis() + 5_000
        while (analyst.analysis.value?.lines.isNullOrEmpty() && System.currentTimeMillis() < until) Thread.sleep(10)
        analyst.stop()
        val stopped = analyst.analysis.value!!
        assertEquals(false, stopped.thinking)
        assertTrue(stopped.lines.isNotEmpty())
        Thread.sleep(300)
        assertEquals("nothing arrives after it", stopped, analyst.analysis.value)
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
