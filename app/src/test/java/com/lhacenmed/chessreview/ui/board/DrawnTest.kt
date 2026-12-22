package com.lhacenmed.chessreview.ui.board

import org.junit.Assert.assertEquals
import org.junit.Test

class DrawnTest {
    @Test fun `drawing a square or an arrow again in its colour rubs it out, in another it takes that colour`() {
        val drawn = Drawn().toggled(Mark(28, 28)).toggled(Mark(12, 28)).toggled(Mark(6, 21, 3))
        assertEquals(mapOf(28 to 0), drawn.squares)
        assertEquals(listOf(Mark(12, 28), Mark(6, 21, 3)), drawn.arrows)
        assertEquals(Drawn(arrows = listOf(Mark(6, 21, 3))), drawn.toggled(Mark(28, 28)).toggled(Mark(12, 28)))
        assertEquals(listOf(Mark(6, 21, 3), Mark(12, 28, 1)), drawn.toggled(Mark(12, 28, 1)).arrows)
        assertEquals(mapOf(28 to 2), drawn.toggled(Mark(28, 28, 2)).squares)
        assertEquals(3, drawn.toggled(Mark(28, 12)).arrows.size) // the other way is another arrow
    }
}
