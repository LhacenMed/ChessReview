package com.lhacenmed.chessreview.ui.game

import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.chess.play
import com.lhacenmed.chessreview.games.Game
import com.lhacenmed.chessreview.review.square
import com.lhacenmed.chessreview.ui.board.Ending
import org.junit.Assert.assertEquals
import org.junit.Test

class GameOverTest {
    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    @Test
    fun `what was taken is listed from the cheapest, with who is ahead`() {
        val now = "r1bqkb1r/ppp2ppp/8/8/8/8/PPPP1PPP/RNBQK2R w KQkq - 0 9" // Black lost two pawns and both knights, White a pawn, bishop and knight
        assertEquals("ppnn".toList(), lost(start, now, false))
        assertEquals("PBN".toList(), lost(start, now, true))
        assertEquals(1, lead(now, true))
        assertEquals(-1, lead(now, false))
        assertEquals(emptyList<Char>(), lost(start, start, true))
    }

    @Test
    fun `a promoted pawn is not taken`() {
        assertEquals(emptyList<Char>(), lost(start, "rnbqkbnr/pppppppp/8/7Q/8/8/PPPPPPP1/RNBQKBNR b KQkq - 0 9", true))
    }

    @Test
    fun `each king gets its own end`() {
        fun ends(winner: Char?, ending: String) = endings(game(winner, ending), start)
        val (white, black) = square("e1") to square("e8")
        assertEquals(mapOf(white to Ending.WON, black to Ending.MATED), ends('w', "checkmated"))
        assertEquals(mapOf(white to Ending.OUT_OF_TIME, black to Ending.WON), ends('b', "timeout"))
        assertEquals(mapOf(white to Ending.WON, black to Ending.LEFT), ends('w', "abandoned"))
        for (how in listOf("agreed", "repetition", "stalemate", "insufficient", "50move", "timevsinsufficient")) assertEquals(mapOf(white to Ending.DREW, black to Ending.DREW), ends(null, how))
        assertEquals(mapOf(square("g1") to Ending.WON, square("g8") to Ending.MATED), endings(play(explore("6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1"), "d1d8")))
        assertEquals(emptyMap<Int, Ending>(), endings(explore(start)))
    }

    @Test
    fun `the result says who won and how, for every ending`() {
        for ((ending, how) in listOf("checkmated" to "by Checkmate", "resigned" to "by Resignation", "timeout" to "on Time", "abandoned" to "by Abandonment")) {
            assertEquals("White Won" to how, outcome(game('w', ending), null, null))
            assertEquals("Black Won" to how, outcome(game('b', ending), null, null))
            assertEquals("You Won!" to how, outcome(game('w', ending), true, null))
            assertEquals("You Won!" to how, outcome(game('b', ending), false, null))
            assertEquals("Black Won" to how, outcome(game('b', ending), true, null)) // the user lost
            assertEquals("White Won" to how, outcome(game('w', ending), false, null))
        }
        for ((ending, how) in listOf("agreed" to "by Agreement", "repetition" to "by Repetition", "stalemate" to "by Stalemate",
            "insufficient" to "by Insufficient Material", "50move" to "by 50-Move Rule", "timevsinsufficient" to "by Timeout vs Insufficient Material"))
            for (own in listOf(true, false, null)) assertEquals("Draw" to how, outcome(game(null, ending), own, null))
        assertEquals("White Won" to "by forfeit", outcome(game('w', "lose"), null, "Someone won by forfeit"))
        assertEquals("Black Won" to "game cancelled", outcome(game('b', "new"), null, "Someone won - game cancelled"))
        assertEquals("Draw" to "by a new rule", outcome(game(null, "new"), null, "Game drawn by a new rule"))
        assertEquals("Black Won" to "", outcome(game('b', "lose"), null, null))
    }

    private fun game(winner: Char?, ending: String) = Game("u", 1, "rapid", "600", true, "a", 1, "b", 1, winner, ending, start)
}
