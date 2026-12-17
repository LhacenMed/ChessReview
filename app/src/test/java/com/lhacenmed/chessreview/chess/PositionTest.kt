package com.lhacenmed.chessreview.chess

import com.lhacenmed.chessreview.analysis.Capture
import com.lhacenmed.chessreview.analysis.resolve
import com.lhacenmed.chessreview.engine.EngineLine
import com.lhacenmed.chessreview.engine.describe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** What the screen shows for a position: squares from the top-left, as the reader gives them. */
private fun screen(fen: String, flipped: Boolean = false): List<Char?> {
    val board = parsePlacement(fen.substringBefore(' '))
    val symbols = List(64) { i -> board[i % 8 + 8 * (7 - i / 8)] }
    return if (flipped) symbols.reversed() else symbols
}

private fun marks(vararg squares: String, flipped: Boolean = false): List<Boolean> {
    val marked = squares.map { val index = (8 - (it[1] - '0')) * 8 + (it[0] - 'a'); if (flipped) 63 - index else index }
    return List(64) { it in marked }
}

private fun read(fen: String, earlier: GameMemory? = null) =
    build(screen(fen), List(64) { false }, false, fen.split(' ')[1] == "w", null, null, earlier)

private const val DOUBLE_PUSH = "rnbqkbnr/ppp1p1pp/8/3pPp2/8/8/PPPP1PPP/RNBQKBNR w KQkq - 0 3" // black just played f7-f5

class PositionTest {
    @Test
    fun startPositionGetsAllCastlingRights() {
        assertEquals("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            read("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1").fen)
    }

    @Test
    fun flippedScreenReadsTheSamePosition() {
        val found = build(screen(DOUBLE_PUSH, flipped = true), List(64) { false }, true, true, null, "", null)
        assertEquals(DOUBLE_PUSH.substringBefore(' '), found.fen.substringBefore(' '))
    }

    @Test
    fun enPassantComesFromTheHighlightedDoublePush() {
        for (flipped in listOf(false, true)) {
            val found = build(screen(DOUBLE_PUSH, flipped), marks("f7", "f5", flipped = flipped), flipped, true, null, null, null)
            assertEquals("f6", found.fen.split(' ')[3])
            assertEquals(listOf("d6", "f6"), found.enPassantOptions)
        }
    }

    @Test
    fun impossibleCastlingChoiceIsRefused() {
        val fen = "rnbq1bnr/ppppkppp/8/4p3/4P3/8/PPPPKPPP/RNBQ1BNR w - - 2 3"
        assertThrows(PositionError::class.java) { build(screen(fen), List(64) { false }, false, true, "K", null, null) }
    }

    @Test
    fun illegalPositionsAreRefused() {
        for (fen in listOf(
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQ1BNR w - - 0 1", // no white king
            "R3k3/8/8/8/8/8/8/4K3 w - - 0 1", // black, not to move, is in check
            "P3k3/8/8/8/8/8/8/4K3 w - - 0 1", // a pawn on the last rank
        )) assertThrows(fen, PositionError::class.java) { read(fen) }
    }

    @Test
    fun lastMoverFromTheHighlight() {
        assertEquals(false, lastMoverIsWhite(screen(DOUBLE_PUSH), marks("f7", "f5")))
        assertNull(lastMoverIsWhite(screen(DOUBLE_PUSH), List(64) { false }))
    }

    @Test
    fun rightsLostEarlierInTheSameGameStayLost() {
        val kingAway = read("rnbq1bnr/ppppkppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQ - 1 3")
        assertEquals("kq", kingAway.memory.lostCastling)
        val kingWentBack = read("rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQ - 3 4", kingAway.memory)
        assertEquals("KQ", kingWentBack.fen.split(' ')[2])
        assertEquals("KQkq", kingWentBack.castlingOptions)
    }

    @Test
    fun anotherGameStartsWithItsOwnCastlingRights() {
        val castled = read("rnbq1rk1/pppp1ppp/5n2/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQ1RK1 w - - 6 5")
        assertEquals("KQkq", castled.memory.lostCastling)
        assertEquals("KQkq", read("rnbqkbnr/pp1ppppp/8/2p5/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2", castled.memory).fen.split(' ')[2])
        // Black's e6 and d5 could only both have come from d7: another game
        assertEquals("KQkq", read("r3k2r/pppbqppp/2n1pn2/3pP3/3P4/2N2N2/PPP2PPP/R2QKB1R w KQkq - 3 8", castled.memory).fen.split(' ')[2])
    }

    @Test
    fun aCaptureTakesItsSideFromTheHighlightAndCarriesTheGameMemory() {
        val castled = read("rnbq1rk1/pppp1ppp/5n2/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQ1RK1 w - - 6 5")
        val later = "rnbq1rk1/pppp1ppp/5n2/2b1p3/2B1P3/3P1N2/PPP2PPP/RNBQ1RK1 b - - 0 5"
        val resolved = resolve(Capture(screen(later), marks("d2", "d3"), false), 'w', castled.memory)
        assertEquals('b', resolved.side)
        assertEquals(false, resolved.sideAssumed)
        assertEquals(later.substringBefore(" 0 "), resolved.position!!.fen.substringBefore(" 0 "))
        val unmarked = resolve(Capture(screen(later), List(64) { false }, false), 'b', null)
        assertEquals('b', unmarked.side) // no highlight: the side at the bottom
        assertEquals(true, unmarked.sideAssumed)
        assertNull(resolve(Capture(screen("8/8/8/8/8/8/8/8 w - - 0 1"), List(64) { false }, null), 'w', null).position)
    }

    @Test
    fun movesArePlayedAndEndTheGame() {
        val start = explore(START_FEN)
        assertEquals(20, start.legalMoves.size)
        val e4 = play(start, "e2e4")
        assertEquals("e4", e4.san)
        assertEquals(setOf(12, 28), e4.marked)
        assertEquals("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1", e4.fen)
        val promoting = explore("7k/P7/8/8/8/8/8/K7 w - - 0 1")
        assertEquals(listOf("a7a8q", "a7a8r", "a7a8b", "a7a8n"), promoting.legalMoves.filter { it.startsWith("a7") })
        val mated = play(explore("6k1/5ppp/8/8/8/8/8/K3R3 w - - 0 1"), "e1e8")
        assertEquals("Re8#", mated.san)
        assertEquals(GameOver("1-0", "checkmate"), mated.gameOver)
        assertEquals(true, mated.check)
    }

    private fun line(start: String, moves: String) = moves.split(' ').fold(explore(start)) { at, uci -> play(at, uci) }

    @Test
    fun drawsEndTheGameAsOnChessCom() {
        val there = "g1f3 g8f6 f3g1 f6g8"
        assertNull(line(START_FEN, there).gameOver)
        val third = line(START_FEN, "$there $there") // the start itself was the first time
        assertEquals(GameOver("1/2-1/2", "repetition"), third.gameOver)
        assertEquals("fen $START_FEN moves $there $there", third.setup)
        // White may castle the first time and no longer the others: not the same position.
        val castling = "4k3/8/8/8/8/8/8/R3K3 w Q - 0 1"
        assertNull(line(castling, "a1b1 e8d8 b1a1 d8e8 a1b1 e8d8 b1a1 d8e8").gameOver)
        assertEquals("the 50-move rule", line("4k3/8/8/8/8/8/8/R3K3 w - - 99 80", "a1b1").gameOver?.reason)
        assertEquals("checkmate", line("6k1/5ppp/8/8/8/8/8/K3R3 w - - 99 80", "e1e8").gameOver?.reason)
        fun dead(pieces: String) = explore("$pieces w - - 0 1").gameOver != null
        assertEquals(listOf(true, true, true, false, false), listOf("4k3/8/8/8/8/8/8/4K3", "4k1n1/8/8/8/8/8/8/2B1K3",
            "4k3/8/8/8/8/8/8/1N2K1N1", "4k1n1/8/8/8/8/8/8/1N2K1N1", "4k3/7p/8/8/8/8/8/4K3").map(::dead))
        assertEquals(false, dead("kn6/8/1K6/8/4B3/8/8/8")) // a knight and a bishop, but mate in one
    }

    @Test
    fun aGameThatWentOnWasNotDrawnThere() {
        val game = parsePgn("1. Nf3 Nf6 2. Ng1 Ng8 3. Nf3 Nf6 4. Ng1 Ng8 5. e4 *")
        assertNull(game.positions[8].gameOver)
        assertEquals("e4", game.positions.last().san)
    }

    @Test
    fun engineLinesBecomeSanFromWhitesView() {
        val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"
        val line = describe(fen, listOf(EngineLine(1, 20, 30, null, listOf("c7c5", "g1f3", "d7d6"))))[0]
        assertEquals("c5", line.san)
        assertEquals("-0.30", line.score)
        assertEquals("1... c5 2. Nf3 d6", line.text)
        assertEquals(listOf("c7c5", "g1f3", "d7d6"), line.moves)
    }

    @Test
    fun turningTheBoardIsTheScreenTurnedHalfACircle() { // what keeps a hand set-up position when the bottom changes
        for (square in 0 until 64) assertEquals(63 - screenIndexOf(square, false), screenIndexOf(square, true))
    }
}
