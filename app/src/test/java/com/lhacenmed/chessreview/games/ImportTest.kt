package com.lhacenmed.chessreview.games

import com.lhacenmed.chessreview.chess.firstGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ImportTest {
    @Test fun `a game against the computer, with no line between headers and moves`() {
        val game = importedGame(firstGame("""
            "
            [White "a"]
            [Black "b"]
            [Result "1-0"]
            [WhiteElo "1173"]
            [TimeControl "-"]
            [Termination "a won by checkmate"]
            1. e4 e5 2. Nf3 Qf6 3. Bd3 Nc6 4. O-O Nd4 5. Nxd4 Nh6 6. f3 Bc5 7. c3 g6 8. b4
            Bxd4+ 9. cxd4 O-O 10. dxe5 Qxe5 11. f4 Qd4+ 12. Kh1 Qxa1 13. f5 Re8 14. fxg6 d6
            15. e5 Qxe5 16. gxh7+ Kh8 17. Rxf7 Nxf7 18. Qf1 c5 19. Qxf7 a6 20. Bb2 Qxb2 21.
            Qxe8+ Kg7 22. h8=Q# 1-0
            "
        """), 5)
        assertEquals(listOf('w', "checkmated", "rapid", 1173, 0), listOf(game.winner, game.ending, game.timeClass, game.whiteRating, game.blackRating))
        assertEquals("1-0", game.result)
    }

    @Test fun `what a PGN does not say`() {
        fun of(pgn: String) = importedGame(pgn, 5).let { Triple(it.result, it.ending, it.timeClass) }
        assertEquals(Triple("*", UNFINISHED, "rapid"), of("1. e4 e5"))
        assertEquals(Triple("0-1", "lose", "rapid"), of("1. e4 e5 0-1"))
        assertEquals(Triple("1-0", "timeout", "blitz"), of("[TimeControl \"180+2\"]\n[Termination \"Time forfeit\"]\n\n1. e4 1-0"))
        fun how(termination: String, result: String) = importedGame("[Termination \"$termination\"]\n\n1. e4 $result", 5).ending
        assertEquals(listOf("resigned", "agreed", "abandoned", "lose"), listOf(how("Normal", "0-1"), how("Normal", "1/2-1/2"), how("Abandoned", "1-0"), how("Rules infraction", "1-0")))
        assertEquals(listOf("timevsinsufficient", "timevsinsufficient"), listOf(how("Game drawn by timeout vs insufficient material", "1/2-1/2"), how("Time forfeit", "1/2-1/2")))
        assertEquals(listOf("abandoned", "timeout"), listOf(how("resigner won - game abandoned", "1-0"), how("checkmate99 won on time", "1-0")))
        assertThrows(IllegalArgumentException::class.java) { importedGame("hello", 5) }
        assertThrows(IllegalArgumentException::class.java) { importedGame("[White \"a\"]", 5) }
    }
}
