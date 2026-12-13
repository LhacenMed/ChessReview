package com.lhacenmed.chessreview.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.CastleRight
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.move.Move

// How a new reading follows the game read before it. The moves between two readings are searched for, shortest
// first: what the screen cannot say (which moves, in which order) is filled in only when every shortest way agrees.

/** How a reading follows the game before it. */
sealed interface Link {
    /** The same game, these moves (UCI, maybe none) after the last reading, and nothing else. */
    data class Moves(val moves: List<String>) : Link

    /** The same game: `before` (UCI) is certain, then an unknown stretch to `fen` (the reading itself if null), then
     *  `after`, also certain. */
    data class Gap(val before: List<String>, val fen: String?, val after: List<String> = emptyList()) : Link

    /** Not reachable from the game before: another game. */
    data object NewGame : Link
}

private const val MAX_PLIES = 10 // further apart than this, the moves between are not looked for
private const val BUDGET_MS = 1500L
private const val MAX_WAYS = 256 // shortest ways counted; more and none is trusted

/**
 * How `target` (piece placement by square, a1 = 0) follows `fromFen`. side: the side to move in the reading, null if
 * the screen did not tell. marked: the reading's highlighted last-move squares, which pick between shortest ways.
 */
fun link(fromFen: String, target: Array<Char?>, side: Char?, marked: Set<Int>,
         maxPlies: Int = MAX_PLIES, budgetMs: Long = BUDGET_MS): Link {
    val from = parsePlacement(fromFen.substringBefore(' '))
    if (!continues(from, target)) return Link.NewGame // a side gained pieces or a pawn went back

    val board = Board().apply { loadFromFen(fromFen) }
    val search = Search(board, Array(64) { square -> target[square]?.let { Piece.fromFenSymbol(it.toString()) } ?: Piece.NONE },
        side?.let { if (it == 'w') Side.WHITE else Side.BLACK }, System.nanoTime() + budgetMs * 1_000_000)
    val ways = search.shortest(maxPlies)
    if (ways.isEmpty()) return Link.Gap(emptyList(), null) // too far apart to say, but it can be the same game
    // The highlighted last move picks between them, unless it fits none: then it was misread.
    val fitting = ways.filter { lastMoveFits(fromFen, it, marked) }.ifEmpty { ways }
    val uci = fitting.map { way -> way.map { it.toString() } }
    if (uci.size == 1 && !search.incomplete) return Link.Moves(uci[0])
    if (search.incomplete) return Link.Gap(emptyList(), null) // more ways than counted: none can be trusted
    val length = uci[0].size // all shortest, so all as long
    val before = (0 until length).takeWhile { i -> uci.all { it[i] == uci[0][i] } }.count()
    // Shared last moves count only from one position: the same move can take different pieces in different ways.
    var after = 0
    while (before + after < length && uci.all { it[length - 1 - after] == uci[0][length - 1 - after] } &&
        fitting.map { placementAfter(fromFen, it.dropLast(after + 1)) }.distinct().size == 1) after++
    return Link.Gap(uci[0].take(before), agreedFen(fromFen, fitting.map { it.dropLast(after) }), uci[0].takeLast(after))
}

private fun placementAfter(fromFen: String, moves: List<Move>) =
    Board().apply { loadFromFen(fromFen); moves.forEach { doMove(it) } }.fen.substringBefore(' ')

/** Whether the squares the last move changed include every highlighted one. Apps mark a move's two squares. */
private fun lastMoveFits(fromFen: String, way: List<Move>, marked: Set<Int>): Boolean {
    if (way.isEmpty() || marked.size !in 2..4) return true
    val board = Board().apply { loadFromFen(fromFen) }
    way.dropLast(1).forEach { board.doMove(it) }
    val before = board.boardToArray().copyOf()
    board.doMove(way.last())
    val after = board.boardToArray()
    return marked.all { before[it] != after[it] }
}

/** The position every way ends in, with only the castling rights and en passant square they all agree on. */
private fun agreedFen(fromFen: String, ways: List<List<Move>>): String {
    val fens = ways.map { way -> Board().apply { loadFromFen(fromFen); way.forEach { doMove(it) } }.fen.split(' ') }
    val castling = fens[0][2].filter { right -> fens.all { right in it[2] } }.ifEmpty { "-" }
    val enPassant = fens[0][3].takeIf { square -> fens.all { it[3] == square } } ?: "-"
    return (listOf(fens[0][0], fens[0][1], castling, enPassant) + fens[0].drop(4)).joinToString(" ")
}

/** Every shortest sequence of legal moves from `board` to `target`, by iterative deepening. A lower bound on the
 *  moves each side still needs cuts every branch that cannot arrive in the plies left. */
private class Search(private val board: Board, private val target: Array<Piece>, private val side: Side?,
                     private val deadline: Long) {
    private val found = mutableListOf<List<Move>>()
    private val path = ArrayList<Move>()
    private var nodes = 0
    // Positions known to lead nowhere in so many plies, by hash: the same position comes up in many move orders.
    // shortcut: a lossy table, so a few are searched twice; a 64-bit hash clash is the only way to skip a real way.
    private val deadEnds = LongArray(1 shl 18)
    var incomplete = false // out of time or over MAX_WAYS: the ways found are not all of them
        private set

    fun shortest(maxPlies: Int): List<List<Move>> {
        for (plies in 0..maxPlies) {
            // The side to move alternates: with it known, only every other length can end there.
            if (side != null && (plies % 2 == 0) != (board.sideToMove == side)) continue
            if (!incomplete) visit(plies)
            if (found.isNotEmpty()) return found.toList()
            if (incomplete) break
        }
        incomplete = true // nothing within maxPlies, or no time left
        return emptyList()
    }

    private fun visit(left: Int) {
        if (incomplete) return
        if ((++nodes and 255) == 0 && System.nanoTime() > deadline) { incomplete = true; return }
        if (left == 0) {
            if (board.boardToArray().let { now -> (0 until 64).all { now[it] == target[it] } }) {
                if (found.size == MAX_WAYS) incomplete = true else found += path.toList()
            }
            return
        }
        if (!canArrive(left)) return
        val key = board.incrementalHashKey * 31 + left
        val slot = (key xor (key ushr 32)).toInt() and (deadEnds.size - 1)
        if (deadEnds[slot] == key) return
        val before = found.size
        for (move in board.legalMoves()) {
            board.doMove(move)
            path += move
            visit(left - 1)
            path.removeAt(path.lastIndex)
            board.undoMove()
            if (incomplete) return
        }
        if (found.size == before) deadEnds[slot] = key
    }

    /** False if a side needs more moves than it has in `left` plies. Each move puts at most one piece of its side on
     *  a square and takes one off another (castling two of each); a side's lost pieces were each taken by one of the
     *  other side's moves, and a piece standing where another belongs must move or be taken. */
    private fun canArrive(left: Int): Boolean {
        val now = board.boardToArray()
        var fillWhite = 0; var fillBlack = 0; var leaveWhite = 0; var leaveBlack = 0
        var white = 0; var black = 0; var targetWhite = 0; var targetBlack = 0
        for (square in 0 until 64) {
            val piece = now[square]
            val wanted = target[square]
            if (piece != Piece.NONE) {
                val isWhite = piece.pieceSide == Side.WHITE
                if (isWhite) white++ else black++
                if (piece != wanted) if (isWhite) leaveWhite++ else leaveBlack++
            }
            if (wanted == Piece.NONE) continue
            val wantedWhite = wanted.pieceSide == Side.WHITE
            if (wantedWhite) targetWhite++ else targetBlack++
            if (piece != wanted) if (wantedWhite) fillWhite++ else fillBlack++
        }
        if (targetWhite > white || targetBlack > black) return false
        val castleWhite = if (board.getCastleRight(Side.WHITE) != CastleRight.NONE) 1 else 0
        val castleBlack = if (board.getCastleRight(Side.BLACK) != CastleRight.NONE) 1 else 0
        val needWhite = maxOf(fillWhite - castleWhite, black - targetBlack, leaveWhite - (white - targetWhite) - castleWhite)
        val needBlack = maxOf(fillBlack - castleBlack, white - targetWhite, leaveBlack - (black - targetBlack) - castleBlack)
        val whiteMoves = if (board.sideToMove == Side.WHITE) (left + 1) / 2 else left / 2
        return needWhite <= whiteMoves && needBlack <= left - whiteMoves
    }
}
