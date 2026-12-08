package com.lhacenmed.chessreview.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.move.MoveList

const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

data class GameOver(val result: String, val reason: String) // "1-0", "checkmate"

/** A position on the board, as explored: how it was reached, and what can be done from it. */
data class Explored(
    val fen: String,
    val move: String?, // the move that led here, in UCI, and in SAN
    val san: String?,
    val legalMoves: List<String>,
    val check: Boolean,
    val gameOver: GameOver?,
    val marked: Set<Int>, // squares to mark as the last move
) {
    val whiteToMove get() = fen.split(' ')[1] == "w"
}

fun explore(fen: String, move: String? = null, san: String? = null, marked: Set<Int> = emptySet()): Explored {
    val board = Board().apply { loadFromFen(fen) }
    val white = board.sideToMove == Side.WHITE
    val gameOver = when {
        board.isMated -> GameOver(if (white) "0-1" else "1-0", "checkmate")
        board.isStaleMate -> GameOver("1/2-1/2", "stalemate")
        board.isInsufficientMaterial -> GameOver("1/2-1/2", "insufficient material")
        else -> null
    }
    return Explored(fen, move, san, board.legalMoves().map { it.toString() }, board.isKingAttacked, gameOver, marked)
}

/** The position after `uci`, which must be one of `from`'s legal moves. */
fun play(from: Explored, uci: String): Explored {
    val board = Board().apply { loadFromFen(from.fen) }
    val move = board.legalMoves().first { it.toString() == uci }
    val san = MoveList(from.fen).apply { add(move) }.toSanArray()[0]
    board.doMove(move)
    return explore(board.fen, uci, san, setOf(move.from.ordinal, move.to.ordinal))
}
