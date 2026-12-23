package com.lhacenmed.chessreview.engine

import com.lhacenmed.chessreview.chess.explore
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test

/** The board goes to Maia-2 exactly as its own Python puts it: checked against what that Python gave (test resources, maia/). */
class MaiaTest {
    private fun resource(name: String) = javaClass.getResource("/maia/$name")!!.readText()

    @Test fun `the moves are Maia-2's, in its order`() {
        assertEquals(resource("moves.txt").lines().filter { it.isNotEmpty() }, MAIA_MOVES)
    }

    @Test fun `boards are put as Maia-2 puts them, turned for Black, en passant after every two-square push`() {
        val cases = JSONArray(resource("boards.json"))
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            val position = explore(case.getString("fen"), case.getString("move"))
            val on = case.getJSONArray("on").let { list -> (0 until list.length()).map(list::getInt) }
            assertEquals(case.getString("fen"), on, maiaBoard(position).withIndex().filter { it.value == 1f }.map { it.index })
            // Every legal move is one Maia-2 scores.
            assertEquals(1f, legalChances(position, FloatArray(MAIA_MOVES.size)).values.sum(), 1e-4f)
        }
    }

    @Test fun `ratings fall in Maia-2's groups`() {
        assertEquals(listOf(0, 0, 1, 1, 5, 9, 10, 10), listOf(400, 1099, 1100, 1199, 1550, 1999, 2000, 2800).map(::ratingBucket))
    }

    @Test fun `Black's moves are turned`() {
        assertEquals("e2e4", maiaMove("e7e5", false))
        assertEquals("b7a8q", maiaMove("b2a1q", false))
        assertEquals("e1g1", maiaMove("e1g1", true))
    }
}
