package com.lhacenmed.chessreview.ui.analysis

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WinningTest {
    @Test
    fun scoresAreReadFromTheSideToMove() {
        assertTrue(winning("-5.03", whiteToMove = false)) // Kxa8 in the puzzle: black is well ahead
        assertFalse(winning("+1.07", whiteToMove = false))
        assertTrue(winning("+2.00", whiteToMove = true))
        assertFalse(winning("+1.99", whiteToMove = true))
        assertTrue(winning("#-3", whiteToMove = false))
        assertFalse(winning("#-3", whiteToMove = true))
    }
}
