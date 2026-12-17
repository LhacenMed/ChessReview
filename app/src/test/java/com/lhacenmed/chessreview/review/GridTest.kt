package com.lhacenmed.chessreview.review

import org.junit.Assert.assertEquals
import org.junit.Test

class GridTest {
    private fun exchange(fen: String, target: String, white: Boolean) = Grid(fen).exchange(square(target), white)

    @Test fun `capturing is worth what is left when the taking ends`() {
        assertEquals(1, exchange("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1", "d5", true)) // a loose pawn
        assertEquals(0, exchange("4k3/8/4p3/3p4/8/8/8/3RK3 w - - 0 1", "d5", true)) // a rook does not take a guarded pawn
        assertEquals(1, exchange("4k3/8/4p3/3p4/4P3/8/8/3RK3 w - - 0 1", "d5", true)) // the pawn does, with the rook behind
    }
}
