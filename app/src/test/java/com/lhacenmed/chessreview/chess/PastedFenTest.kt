package com.lhacenmed.chessreview.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PastedFenTest {
    @Test fun aWholeOneStaysAsItIs() {
        val fen = "rnbqkbnr/ppp1p1pp/8/3pPp2/8/8/PPPP1PPP/RNBQKBNR w Kq f6 0 3"
        assertEquals(fen, legalFen(" $fen\n"))
    }

    @Test fun whatIsMissingOrImpossibleIsPutRight() {
        assertEquals(START_FEN, legalFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR"))
        assertEquals("4k3/8/8/8/8/8/4P3/4K3 b - - 0 1", legalFen("4k3/8/8/8/8/8/4P3/4K3 b KQkq e3"))
    }

    @Test fun whatIsNoPositionIsRefused() {
        for (wrong in listOf("8/8/8/8/8/8/8/8 w", "hello", "4k3/8/8/8/8/8/4P3/4K3 x", "4k3/4R3/8/8/8/8/8/4K3 w - - 0 1"))
            assertThrows(wrong, IllegalArgumentException::class.java) { legalFen(wrong) }
    }
}
