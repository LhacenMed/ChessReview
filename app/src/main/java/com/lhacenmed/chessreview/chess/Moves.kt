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

    /** The position `move` was played in, if known. Not in the constructor: two equal positions need not share it. */
    var before: Explored? = null
        internal set

    /** This position and those before it, back to the last capture or pawn move: none earlier can come again. */
    private val since get() = buildList {
        var at: Explored? = this@Explored
        while (at != null) { add(at); at = if (at.quietMoves == 0) null else at.before }
    }
    internal val quietMoves get() = (fen.split(' ').getOrNull(4)?.toIntOrNull() ?: 0) // by either side, since a capture or a pawn's move

    /** As the engine is told of it: with the moves that led here, or it would not see a draw by repetition. */
    val setup: String get() = since.let { line ->
        "fen ${line.last().fen}" + if (line.size > 1) line.dropLast(1).asReversed().joinToString(" ", " moves ") { it.move!! } else ""
    }

    /** How often this position has been on the board, this time included. */
    val times: Int get() = if (quietMoves < 4) 1 else identity.let { own -> since.count { it.identity == own } }

    /** What makes a position the same one again: the pieces, the side to move, and the same castling and en passant. */
    private val identity: String get() {
        val fields = fen.split(' ')
        val enPassant = fields[3].takeIf { target -> target != "-" && legalMoves.any { uci ->
            uci.substring(2, 4) == target && uci[0] != uci[2] && pieceAt(fields[0], uci) in "Pp" } }
        return "${fields[0]} ${fields[1]} ${fields[2]} $enPassant"
    }

    private fun pieceAt(placement: String, uci: String): Char =
        placement.split('/')[8 - uci[1].digitToInt()].flatMap { if (it.isDigit()) List(it.digitToInt()) { '.' } else listOf(it) }[uci[0] - 'a']
}

/** before: the position `move` was played in. The draws are those Chess.com ends a game with by itself. */
fun explore(fen: String, move: String? = null, san: String? = null, marked: Set<Int> = emptySet(), before: Explored? = null): Explored {
    val board = Board().apply { loadFromFen(fen) }
    val white = board.sideToMove == Side.WHITE
    val legal = board.legalMoves().map { it.toString() } // once: finding them is most of the work
    val check = board.isKingAttacked
    val gameOver = when {
        legal.isEmpty() && check -> GameOver(if (white) "0-1" else "1-0", "checkmate")
        legal.isEmpty() -> GameOver("1/2-1/2", "stalemate")
        cannotMate(fen) && !matesAtOnce(board) -> GameOver("1/2-1/2", "insufficient material")
        else -> null
    }
    val position = Explored(fen, move, san, legal, check, gameOver, marked).also { it.before = before }
    return when {
        gameOver != null -> position
        position.times >= 3 -> position.ending(GameOver("1/2-1/2", "repetition"))
        position.quietMoves >= 100 -> position.ending(GameOver("1/2-1/2", "the 50-move rule"))
        else -> position
    }
}

internal fun Explored.ending(how: GameOver?) = copy(gameOver = how).also { it.before = before }

/** Neither side has more than a knight or a bishop, or one has two knights against a bare king. */
private fun cannotMate(fen: String): Boolean {
    val pieces = fen.substringBefore(' ').filter { it.isLetter() && it !in "Kk" }
    val (white, black) = pieces.partition { it.isUpperCase() }.let { (a, b) -> a.lowercase() to b }
    fun little(side: String) = side in setOf("", "n", "b")
    return (little(white) && little(black)) || (white == "nn" && black == "") || (white == "" && black == "nn")
}

private fun matesAtOnce(board: Board) = board.legalMoves().any { move ->
    board.doMove(move)
    board.isMated.also { board.undoMove() }
}

/** The position after `uci`, which must be one of `from`'s legal moves. */
fun play(from: Explored, uci: String): Explored {
    val board = Board().apply { loadFromFen(from.fen) }
    val move = board.legalMoves().first { it.toString() == uci }
    val san = MoveList(from.fen).apply { add(move) }.toSanArray()[0]
    board.doMove(move)
    return explore(board.fen, uci, san, setOf(move.from.ordinal, move.to.ordinal), from)
}
