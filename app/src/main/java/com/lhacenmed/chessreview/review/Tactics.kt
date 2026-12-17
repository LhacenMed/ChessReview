package com.lhacenmed.chessreview.review

import com.github.bhlangonijr.chesslib.Board
import com.lhacenmed.chessreview.chess.Explored

/** The enemy pieces a piece on `from` attacks at once and would win something by taking, the king included. Fewer
 *  than two is no fork; one that can itself just be taken is none either. */
fun forked(grid: Grid, from: Int): List<Int> {
    val piece = grid.at[from] ?: return emptyList()
    val white = piece.isUpperCase()
    if (grid.exchange(from, !white) > 0) return emptyList()
    return grid.attacksFrom(from).filter { target ->
        val victim = grid.at[target]
        victim != null && victim.isUpperCase() != white && victim !in "Pp" &&
            (victim in "Kk" || Grid.value(victim) > Grid.value(piece) || grid.attackers(target, !white).isEmpty())
    }
}

/** Whether the side that just moved would mate at once if it could move again. */
fun threatensMate(position: Explored): Boolean = threatenedMate(position) != null

fun threatenedMate(position: Explored): String? {
    if (position.check || position.gameOver != null) return null
    val fields = position.fen.split(' ').toMutableList()
    fields[1] = if (position.whiteToMove) "b" else "w"
    fields[3] = "-"
    val board = Board().apply { loadFromFen(fields.joinToString(" ")) }
    return board.legalMoves().firstOrNull { move ->
        board.doMove(move)
        val mate = board.isKingAttacked && board.isMated
        board.undoMove()
        mate
    }?.toString()
}

/** An enemy piece the piece on `from` pins, with the more valuable one behind it: (pinned, behind). */
fun pinned(grid: Grid, from: Int): Pair<Int, Int>? {
    val piece = grid.at[from] ?: return null
    val white = piece.isUpperCase()
    val directions = when (piece.lowercaseChar()) {
        'b' -> Grid.DIAGONAL; 'r' -> Grid.STRAIGHT; 'q' -> Grid.DIAGONAL + Grid.STRAIGHT; else -> return null
    }
    for (direction in directions) {
        val front = grid.ray(from, direction).lastOrNull()?.takeIf { grid.at[it] != null } ?: continue
        val behind = grid.ray(front, direction).lastOrNull()?.takeIf { grid.at[it] != null } ?: continue
        val (first, second) = grid.at[front]!! to grid.at[behind]!!
        if (first.isUpperCase() != white && second.isUpperCase() != white && first !in "KkPp" &&
            (second in "Kk" || Grid.value(second) > maxOf(Grid.value(first), Grid.value(piece)))) return front to behind
    }
    return null
}

/** No enemy pawn can stop it: none ahead on its file or the ones beside it. */
fun isPassed(grid: Grid, square: Int): Boolean {
    val white = grid.at[square] == 'P'
    val enemy = if (white) 'p' else 'P'
    return (0 until 64).none { other ->
        grid.at[other] == enemy && kotlin.math.abs(other % 8 - square % 8) <= 1 &&
            (if (white) other / 8 > square / 8 else other / 8 < square / 8)
    }
}

enum class Phase { OPENING, MIDDLEGAME, ENDGAME }

fun phaseOf(fen: String): Phase {
    val grid = Grid(fen)
    val pieces = grid.at.filterNotNull().filter { it !in "KkPp" }
    val fullMove = fen.split(' ').getOrNull(5)?.toIntOrNull() ?: 1
    return when {
        pieces.sumOf(Grid::value) <= 26 -> Phase.ENDGAME // about a rook and a minor piece each, or queens alone
        fullMove <= 10 && pieces.size >= 11 -> Phase.OPENING
        else -> Phase.MIDDLEGAME
    }
}

