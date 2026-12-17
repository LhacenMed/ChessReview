package com.lhacenmed.chessreview.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PgnTest {
    private val game = parsePgn("""
        [Event "Live Chess"]
        [White "a \"b\" c"]
        [TimeControl "180+2"]

        1. e4 {[%clk 0:02:59.9]} 1... e5 {[%clk 0:03:01]} 2. Nf3! ${'$'}1 {good} (2. f4 exf4) 2... Nc6 3. Bb5 a6 4. O-O {[%clk 0:00:09.4]} 1-0
    """.trimIndent())

    @Test fun `reads the main line and leaves out the rest`() {
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6", "Bb5", "a6", "O-O"), game.positions.drop(1).map { it.san })
        assertEquals("a \"b\" c", game.headers["White"])
    }

    @Test fun `knows both clocks at every position`() {
        assertEquals("3:00", game.clock(white = true, index = 0))
        assertEquals("2:59", game.clock(white = true, index = 1))
        assertEquals("3:00", game.clock(white = false, index = 1))
        assertEquals("3:01", game.clock(white = false, index = 2))
        assertEquals("0:09.4", game.clock(white = true, index = 7))
    }

    @Test fun `refuses a move that cannot be played`() {
        assertThrows(IllegalArgumentException::class.java) { parsePgn("1. e4 e5 2. Ke3 *") }
    }

    @Test fun `leaves out variations in variations, and reads castling written with zeros`() {
        val game = parsePgn("1. e4 (1. d4 d5 (1... Nf6 {a (note)} 2. c4) 2. c4) e5 2. Nf3 Nc6 3. Bb5 a6 4. 0-0 *")
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6", "Bb5", "a6", "O-O"), game.positions.drop(1).map { it.san })
    }

    @Test fun `takes the first of several games`() {
        val one = "[White \"a\"]\n\n1. e4 {[%clk 0:01:00]}\n{[%eval 0.3]} e5 1-0"
        assertEquals(one, firstGame("\"\n$one\n\n[White \"b\"]\n\n1. d4 *\n\""))
        assertEquals("1. e4", firstGame(" 1. e4 "))
    }
}
