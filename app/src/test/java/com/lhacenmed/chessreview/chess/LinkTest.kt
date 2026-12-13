package com.lhacenmed.chessreview.chess

import com.github.bhlangonijr.chesslib.Board
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkTest {
    private fun after(vararg moves: String, from: String = START_FEN): String =
        Board().apply { loadFromFen(from); moves.forEach { uci -> doMove(legalMoves().first { it.toString() == uci }) } }.fen

    private fun squares(vararg names: String) = names.map { (it[0] - 'a') + (it[1] - '1') * 8 }.toSet()

    private fun linkTo(from: String, to: String, side: Char? = to.split(' ')[1][0], marked: Set<Int> = emptySet()) =
        link(from, parsePlacement(to.substringBefore(' ')), side, marked)

    @Test
    fun twoPliesApartAreFilledIn() {
        assertEquals(Link.Moves(listOf("e2e4", "e7e5")), linkTo(START_FEN, after("e2e4", "e7e5")))
    }

    @Test
    fun theSamePositionAgainAddsNothing() {
        val position = after("e2e4")
        assertEquals(Link.Moves(emptyList()), linkTo(position, position))
    }

    @Test
    fun anUnknownSideToMoveIsWorkedOut() {
        assertEquals(Link.Moves(listOf("e2e4")), linkTo(START_FEN, after("e2e4"), side = null))
    }

    @Test
    fun anExchangeIsFilledIn() {
        val from = after("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6")
        assertEquals(Link.Moves(listOf("b5c6", "d7c6")), linkTo(from, after("b5c6", "d7c6", from = from)))
    }

    @Test
    fun castlingIsFilledIn() {
        val from = after("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5")
        assertEquals(Link.Moves(listOf("e1g1", "g8f6")), linkTo(from, after("e1g1", "g8f6", from = from)))
    }

    @Test
    fun transposedMovesLeaveAGapButKeepTheHighlightedLastMove() {
        val to = after("e2e4", "e7e5", "g1f3", "b8c6")
        val link = linkTo(START_FEN, to, marked = squares("b8", "c6")) as Link.Gap
        assertEquals(emptyList<String>(), link.before)
        assertEquals(listOf("b8c6"), link.after)
        assertEquals(after("e2e4", "e7e5", "g1f3").substringBefore(' '), link.fen!!.substringBefore(' '))
    }

    @Test
    fun anotherGameStartsAfresh() {
        val midgame = after("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6", "b5c6", "d7c6")
        assertEquals(Link.NewGame, linkTo(midgame, START_FEN))
        assertEquals(Link.NewGame, linkTo(after("e2e4", "e7e5"), after("d2d4", "d7d5")))
    }

    @Test
    fun farApartIsTheSameGameWithAGapAndAnswersQuickly() {
        val to = after("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "d2d3", "f8c5", "c2c3", "d7d6", "b1d2", "a7a6",
            "b2b4", "c5a7")
        val started = System.currentTimeMillis()
        val link = linkTo(START_FEN, to)
        assertTrue("took ${System.currentTimeMillis() - started} ms", System.currentTimeMillis() - started < 2_500)
        assertTrue(link is Link.Gap)
    }

    @Test
    fun longerGapsAnswerWithinTheBudget() {
        val middlegame = after("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "d2d3", "f8c5")
        val cases = listOf(
            START_FEN to after("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6"),
            START_FEN to after("d2d4", "g8f6", "c2c4", "e7e6", "b1c3", "f8b4", "d1c2", "e8g8"),
            middlegame to after("f3g5", "e8g8", "g5f7", "f8f7", "c4f7", "g8f7", from = middlegame),
            middlegame to after("e1g1", "d7d6", "c1g5", "h7h6", "g5f6", "d8f6", "b1c3", "c8g4", from = middlegame),
        )
        for ((from, to) in cases) {
            val started = System.currentTimeMillis()
            val link = linkTo(from, to)
            val took = System.currentTimeMillis() - started
            println("$took ms: $link")
            assertTrue("took $took ms", took < 2_000)
        }
    }
}
