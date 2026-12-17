package com.lhacenmed.chessreview.ui.design

import androidx.compose.ui.geometry.Offset
import com.lhacenmed.chessreview.ui.analysis.paletteItemAt
import org.junit.Assert.assertEquals
import org.junit.Test

class PaletteTest {

    @Test
    fun `the palette is rows under the board, or columns beside it when wide`() {
        assertEquals('P', paletteItemAt(Offset(5f, 85f), 10f, wide = false))
        assertEquals('k', paletteItemAt(Offset(55f, 95f), 10f, wide = false))
        assertEquals(null, paletteItemAt(Offset(65f, 85f), 10f, wide = false))
        assertEquals('P', paletteItemAt(Offset(85f, 5f), 10f, wide = true))
        assertEquals('k', paletteItemAt(Offset(95f, 55f), 10f, wide = true))
    }

    @Test
    fun `a touch on the rounded last pixel is still the last line`() {
        assertEquals('p', paletteItemAt(Offset(5f, 100.1f), 10f, wide = false))
        assertEquals('p', paletteItemAt(Offset(100.1f, 5f), 10f, wide = true))
    }

    @Test
    fun `a picture is washed as much as what is over it needs`() {
        assertEquals(0.3f, washOver(0.2f, 0.1f, dark = true), 0.001f) // as dark as Chess.com has it
        assertEquals(0.28f, 0.95f * (1 - washOver(0.95f, 0.9f, dark = true)), 0.001f)
        assertEquals(0.82f, washOver(0.2f, 0f, dark = false), 0.001f)
        assertEquals(0.3f, washOver(1f, 1f, dark = false), 0.001f)
    }
}
