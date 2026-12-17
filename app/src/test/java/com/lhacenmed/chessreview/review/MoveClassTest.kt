package com.lhacenmed.chessreview.review

import com.lhacenmed.chessreview.chess.START_FEN
import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.chess.play
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Moves of one game, with the verdict Chess.com's own review gave them. The evaluations are Stockfish's. */
class MoveClassTest {
    private val afterRa2 = "rn2kb1r/ppp1pppp/8/2P5/1P4P1/P1Nb1P2/R6P/2BK2NR b kq - 1 14"

    private fun seen(vararg lines: Pair<Int, String>) = lines.map { (cp, move) -> PvLine(Eval(cp), listOf(move)) }.let { PositionEval(it[0].eval, it, 15) }

    private fun played(moves: String, before: PositionEval, after: PositionEval, earlier: PositionEval? = null, start: String = START_FEN, book: Boolean = false): Played {
        val line = moves.split(' ').fold(listOf(explore(start))) { all, uci -> all + play(all.last(), uci) }
        return Played(line[line.lastIndex - 1], line.last(), before, after, earlier, book)
    }

    @Test fun `giving away a pawn is a mistake and the answer to it great`() {
        val before = seen(49 to "b1c3", 20 to "f1d3")
        val after = seen(-162 to "d6e5", 40 to "f6d5")
        assertEquals(MoveClass.MISTAKE, classify(played("e2e4 d7d6 d2d4 g8f6 e4e5", before, after)))
        assertEquals(MoveClass.GREAT, classify(played("e2e4 d7d6 d2d4 g8f6 e4e5 d6e5", after, seen(-169 to "d4e5"), before)))
    }

    @Test fun `not punishing a mistake is a miss`() {
        val chance = seen(-410 to "d3c4", -250 to "b8c6")
        val move = played("g7g6", chance, seen(-183 to "c3d5"), earlier = seen(-150 to "c1f4"), start = afterRa2)
        assertEquals(MoveClass.MISS, classify(move))
        val advice = advise(move, MoveClass.MISS, null)
        assertEquals("The better move was to win a tempo by threatening a rook.", advice.text)
        assertEquals(listOf(Arrow(square("d3"), square("c4"), ArrowKind.BEST)), advice.arrows)
    }

    @Test fun `walking into mate is an inaccuracy even when all is lost`() {
        val start = "6k1/ppp1p1bp/6p1/2P5/1P2b1PP/P7/K7/2r5 w - - 0 31"
        val mate = PositionEval(Eval.mate(1, byWhite = false), listOf(PvLine(Eval.mate(1, false), listOf("e4d5"))), 15)
        val move = played("h4h5", seen(-1800 to "a2b3", -1900 to "g4g5"), mate, start = start)
        assertEquals(MoveClass.INACCURACY, classify(move))
        val advice = advise(move, MoveClass.INACCURACY, null)
        assertTrue(advice.text, "This allows the opponent to checkmate the king." in advice.text)
        assertEquals(square("d5"), advice.replySquare)
    }

    @Test fun `a sound piece sacrifice is brilliant, a loose piece is not`() {
        // Légal's mate: the knight leaves its pin, and taking the queen loses to mate.
        val start = "r2qkbnr/ppp2ppp/2np4/4p2b/2B1P3/2N2N1P/PPPP1PP1/R1BQK2R w KQkq - 1 6"
        val brilliant = played("f3e5", seen(250 to "f3e5", 30 to "d2d3"), seen(250 to "h5d1"), start = start)
        assertEquals(MoveClass.BRILLIANT, classify(brilliant))
        val blunder = played("c4f7", seen(250 to "f3e5", 30 to "d2d3"), seen(-250 to "e8f7"), start = start)
        assertEquals(MoveClass.BLUNDER, classify(blunder))
    }

    @Test fun `the engine's own choice is never worse than best`() {
        // A deeper look after the move can find it worse than it seemed before.
        assertEquals(MoveClass.BEST, classify(played("e2e4", seen(30 to "e2e4", 28 to "d2d4"), seen(-200 to "e7e5"))))
    }

    @Test fun `a blunder is one even where the opening list has it`() {
        val mate = PositionEval(Eval.mate(1, byWhite = false), listOf(PvLine(Eval.mate(1, false), listOf("d8h4"))), 15)
        val foolish = played("f2f3 e7e5 g2g4", seen(-70 to "e2e3"), mate, book = true)
        assertEquals(MoveClass.BLUNDER, classify(foolish))
        assertEquals(MoveClass.BOOK, classify(played("e2e4 d7d6", seen(23 to "e7e5"), seen(47 to "d2d4"), book = true)))
    }

    @Test fun `accuracy falls with what the moves lose`() {
        val good = played("e2e4", seen(30 to "e2e4"), seen(30 to "e7e5"))
        val bad = played("g2g4", seen(30 to "e2e4"), seen(-150 to "d7d5"))
        assertTrue(accuracy(listOf(good)) > 99)
        assertTrue(accuracy(listOf(good, bad)) < accuracy(listOf(good, good, bad)))
    }

    @Test fun `the only legal move is forced and says so`() {
        // Bxf7+ would leave other squares; here the king has to take the queen that checks it.
        val start = "6k1/8/8/8/8/6n1/5q2/7K b - - 0 1"
        val move = played("f2g2 h1g2", seen(-300 to "h1g2"), seen(-300 to "g3f5"), start = start)
        assertEquals(MoveClass.FORCED, classify(move))
        assertEquals("There is no choice here: this is the only legal move.", advise(move, MoveClass.FORCED, null).text)
    }

    @Test fun `taking back is not winning a free piece`() {
        val trade = "r1bqkbnr/pppp1ppp/2n5/4p3/4P3/2N2N2/PPPP1PPP/R1BQKB1R w KQkq - 0 4"
        // A knight for a pawn, taken back by the knight: a knight for a pawn won.
        val after = PositionEval(Eval(-200), listOf(PvLine(Eval(-200), listOf("d2d4", "e5g6"))), 15)
        val move = played("f3e5 c6e5", seen(-200 to "c6e5"), after, start = trade)
        assertEquals("This wins a knight for a pawn.", advise(move, MoveClass.BEST, null).text)
        // The same where the engine sees the piece won back: no claim that it was won.
        val back = PositionEval(Eval(0), listOf(PvLine(Eval(0), listOf("d2d4", "f8d6", "d4e5", "d6e5", "c1e3", "g8f6"))), 15)
        assertEquals("This recaptures a knight.", advise(played("f3e5 c6e5", seen(0 to "c6e5"), back, start = trade), MoveClass.BEST, null).text)
    }

    @Test fun `making up for what was lost is winning it back`() {
        // The fork trick: the knight given on e4 is made up for by the pawn's fork, two moves later.
        val start = "r1bqkb1r/pppp1ppp/2n2n2/4p3/2B1P3/2N2N2/PPPP1PPP/R1BQK2R b KQkq - 5 4"
        val after = PositionEval(Eval(0), listOf(PvLine(Eval(0), listOf("d2d4", "d4e5"))), 15)
        val move = played("f6e4 c3e4 d7d5 c4d3 d5e4", seen(0 to "d5e4"), after, start = start)
        assertEquals("This wins back a knight.", advise(move, MoveClass.BEST, null).text)
    }

    @Test fun `repeating a won position away is a blunder`() {
        val start = "4k3/8/8/8/8/8/8/R3K3 w - - 0 1"
        val shuffle = "a1b1 e8d8 b1a1 d8e8 a1b1 e8d8 b1a1 d8e8"
        val line = shuffle.split(' ').fold(listOf(explore(start))) { all, uci -> all + play(all.last(), uci) }
        assertEquals("repetition", line.last().gameOver?.reason)
        val mating = PositionEval(Eval(900), listOf(PvLine(Eval(900), listOf("b1b7"))), 15)
        val drawn = Played(line[line.lastIndex - 2], line[line.lastIndex - 1], mating, PositionEval(Eval(0), listOf(PvLine(Eval(0), listOf("d8e8"))), 15), null, false)
        assertEquals(MoveClass.BLUNDER, classify(drawn))
        assertTrue(advise(drawn, MoveClass.BLUNDER, null).text.contains("allows the opponent to end the game in a draw by repetition"))
    }
}
