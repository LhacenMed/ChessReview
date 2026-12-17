package com.lhacenmed.chessreview.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TreeTest {
    private val line = "e2e4 e7e5 g1f3 b8c6".split(' ').fold(listOf(explore(START_FEN))) { all, uci -> all + play(all.last(), uci) }
    private fun Tree.tried(from: Int, vararg moves: String) = moves.fold(this to from) { (tree, at), uci -> tree.add(at, play(tree[at], uci)) }

    @Test fun `a move tried is a branch, and the game goes on past it`() {
        val (tree, at) = Tree.of(line).tried(1, "c7c5", "g1f3")
        assertEquals(listOf(0, 1, 5, 6), tree.path(at))
        assertEquals(2, tree.next(1)) // back where it started, forward is the game's move
        assertEquals(listOf(0, 1, 2, 3, 4), tree.line())
    }

    @Test fun `a move that is there already is not added again`() {
        val tree = Tree.of(line)
        val (same, at) = tree.tried(1, "e7e5")
        assertTrue(same === tree)
        assertEquals(2, at)
        val (branched, _) = tree.tried(1, "c7c5")
        assertEquals(5, branched.tried(1, "c7c5").second)
    }

    @Test fun `rows pair the moves, with what was tried under them`() {
        val (first, at) = Tree.of(line).tried(1, "c7c5", "g1f3", "d7d6")
        val (tree, _) = first.tried(at - 1, "b8c6") // instead of the last move of that
        val rows = tree.rows()
        assertEquals(listOf(1, 2), rows.map { it.number })
        assertEquals(listOf(1, 2, 3, 4), rows.flatMap { listOf(it.white, it.black) })
        assertEquals(listOf(0 to listOf(5, 6, 7), 1 to listOf(8)), rows[0].variations.map { it.depth to it.moves })
        assertTrue(8 in rows[0] && 8 !in rows[1])
    }

    @Test fun `a game that starts with Black leaves White's place empty`() {
        val row = Tree.of(line.drop(1)).rows().first()
        assertEquals(listOf(1, null, 1), listOf(row.number, row.white, row.black))
    }

    @Test fun `pgn has the variations in brackets and reads back`() {
        val pgn = Tree.of(line).tried(1, "c7c5", "g1f3").first.pgn(mapOf("White" to "A \"x\"", "Result" to "1-0"))
        assertTrue(pgn, pgn.endsWith("\n1. e4 e5 (1... c5 2. Nf3) 2. Nf3 Nc6 1-0\n"))
        assertEquals("A \"x\"", parsePgn(pgn).headers["White"])
        assertEquals(line.map { it.fen }, parsePgn(pgn).positions.map { it.fen })
        val black = Tree.of(line.drop(1)).pgn(emptyMap())
        assertTrue(black, black.contains("[FEN \"${line[1].fen}\"]") && black.endsWith("\n1... e5 2. Nf3 Nc6 *\n"))
    }
}
