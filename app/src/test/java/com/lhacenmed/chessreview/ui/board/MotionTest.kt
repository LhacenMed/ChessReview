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

    @Test fun `playful moves are timed by length and every effect comes back to rest`() {
        assertEquals(80f, Playful.travel(1f), 0.001f)
        assertEquals(200f, Playful.travel(20f), 0.001f)
        val flight = Flight(squareTopLeft(3, false, 1f), 39, 0f, playful = true) // d1 to h5, four squares across
        assertEquals(squareTopLeft(39, false, 1f), flight.pose(flight.travel, 1).at)
        assertEquals(1.5f, flight.pose(flight.travel, 1).scale, 0.01f) // half as big again where it lands
        flight.pose(flight.lasts, 1).let { assertEquals(1f, it.scale, 0.001f); assertEquals(0f, it.angle, 0.001f) }
        assertEquals(16f, flight.pose(1f, 1).angle, 0.5f) // tipped 4 degrees a file as it sets off
        assertEquals(1f, Playful.pop(350f), 0.001f)
        assertEquals(1.1f, Playful.pop(120f), 0.001f)
        assertEquals(1f, Playful.picked(300f), 0.001f)
        assertEquals(1.25f, Playful.picked(100f), 0.01f)
        Playful.checked(Playful.CHECKED - 1, Offset.Zero, 1).let { assertEquals(1f, it.scale, 0.01f) }
        assertEquals(1.2267f, Playful.checked(73f, Offset.Zero, 1).scale, 0.01f) // its highest
        assertEquals(0f, Playful.wiggle(600f, Offset.Zero, 1, 1).angle, 0.001f)
        assertEquals(4f, Playful.impact('q', 'p'), 0.001f)
        assertEquals(1f, Playful.impact('p', 'q'), 0.001f)
        // chess.com's recorded promotion keyframes: 1.2491 and a tenth up at 323 ms, 0.9067 and 0.0373 down at the impact
        assertEquals(1.2491f, Playful.promoted(323.1f).first, 0.002f)
        assertEquals(0.0996f, Playful.promoted(323.1f).second, 0.001f)
        assertEquals(0.9067f, Playful.promoted(Playful.PROMOTED_IMPACT).first, 0.002f)
        assertEquals(-0.0373f, Playful.promoted(Playful.PROMOTED_IMPACT).second, 0.001f)
        assertEquals(1f, Playful.promoted(Playful.PROMOTED).first, 0.001f)
    }
}
