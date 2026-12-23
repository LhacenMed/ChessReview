package com.lhacenmed.chessreview.review

import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.chess.play
import org.junit.Assert.assertEquals
import org.junit.Test

/** A few Lichess puzzles (id, position, moves) with the themes Lichess gave them: [motifs] finds the same. */
class MotifsTest {
    private fun themes(fen: String, moves: String): Set<String> {
        val line = moves.split(' ')
        return motifs(play(explore(fen), line[0]), line.drop(1)).map { it.theme }.toSet()
    }

    @Test fun `a knight fork`() = assertEquals(setOf("endgame", "fork", "short"),
        themes("6k1/5p1p/4p3/4q3/3nN3/2Q3P1/PP3P1P/6K1 w - - 2 37", "e4d2 d4e2 g1f1 e2c3")) // 000Pw

    @Test fun `a rook skewer`() = assertEquals(setOf("endgame", "long", "skewer"),
        themes("8/7R/8/5p2/4bk1P/8/2r2K2/6R1 w - - 7 51", "f2f1 f4f3 f1e1 c2c1 e1d2 c1g1")) // 000qP

    @Test fun `a pin`() = assertEquals(setOf("endgame", "pin", "short"),
        themes("2kr3r/pp3p2/4p2p/1N1p2p1/3Q4/1P1P4/2q2PPP/5RK1 b - - 1 20", "b7b6 d4a1 a7a5 f1c1")) // 0018S

    @Test fun `a back-rank mate`() = assertEquals(setOf("backRankMate", "endgame", "mate", "mateIn2", "short"),
        themes("4r1k1/5ppp/r1p5/p1n1RP2/8/2P2N1P/2P3P1/3R2K1 b - - 0 21", "e8e5 d1d8 e5e8 d8e8")) // 001Wz
}
