package com.lhacenmed.chessreview.ui.board

import androidx.compose.ui.geometry.Offset
import com.lhacenmed.chessreview.chess.parsePlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    private fun near(x: Float, y: Float, at: Offset) { assertEquals(x, at.x, 0.001f); assertEquals(y, at.y, 0.001f) }

    @Test fun `a badge stays whole at the board's edges`() {
        near(4.95f, 3.055f, badgeMiddle(36, false, 1f)) // e5
        near(7.75f, 4.055f, badgeMiddle(31, false, 1f)) // h4
        near(0.95f, 0.25f, badgeMiddle(56, false, 1f)) // a8
        near(7.75f, 0.25f, badgeMiddle(63, false, 1f)) // h8
        near(7.75f, 0.25f, badgeMiddle(0, true, 1f)) // a1, turned around
    }

    @Test fun `a piece leans into its move, swings past, and rests on its square`() {
        val flight = Flight(squareTopLeft(3, false, 1f), 39, 0f) // d1 to h5
        assertEquals(squareTopLeft(39, false, 1f), flight.pose(flight.lasts, 1).at)
        assertTrue(flight.pose(100f, 1).angle > 10 && flight.pose(175f, 1).angle < -10)
        assertTrue(flight.pose(100f, -1).angle < -10) // to the left, on a board turned around
        flight.pose(flight.lasts, 1).let { assertEquals(0f, it.angle, 0.01f); assertEquals(1f, it.scale, 0.001f) }
        assertEquals(0f, Flight(squareTopLeft(12, false, 1f), 28, 0f).pose(100f, 1).angle, 0.001f) // e4: straight up
    }

    @Test fun `a held piece trails the finger and swings back upright`() {
        val held = Held(Offset(4f, 4f)).apply { finger = Offset(2f, 4f) }
        held.advance(60f, 1)
        assertTrue(held.angle > 3 && held.at.x in 2f..3f) // pulled to the left
        repeat(40) { held.advance(16f, 1) }
        near(2f, 4f, held.at)
        assertEquals(0f, held.angle, 0.1f)
    }

    @Test fun `a promotion goes back the way it came`() {
        val before = parsePlacement("r5k1/1P6/8/8/8/8/8/6K1")
        val after = parsePlacement("Q5k1/8/8/8/8/8/8/6K1") // it took the rook
        assertEquals(mapOf(56 to 49), slides(before, after))
        assertEquals(mapOf(49 to 56), slides(after, before))
    }
}
