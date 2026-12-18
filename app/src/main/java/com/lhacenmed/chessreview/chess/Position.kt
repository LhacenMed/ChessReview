package com.lhacenmed.chessreview.chess

import com.github.bhlangonijr.chesslib.Board

// Turn what is on screen into a legal chess position, filling in what a picture cannot show.
// A port of the desktop chess-analyzer's position.py. Squares are numbered as there: a1 = 0, b1 = 1, ..., h8 = 63.

private val CASTLING = linkedMapOf( // right to (king square, rook square)
    'K' to (4 to 7), 'Q' to (4 to 0),
    'k' to (60 to 63), 'q' to (60 to 56),
)

class PositionError(message: String) : Exception(message)

/** What earlier readings of a game showed that one screenshot cannot: castling rights already lost
 *  (a king or rook seen away from home may have gone back). */
data class GameMemory(val board: String, val lostCastling: String) // board: piece placement of the last reading

data class Position(
    val fen: String,
    val castlingOptions: String, // rights whose king and rook are still on their home squares
    val enPassantOptions: List<String>, // squares an en passant capture could go to, if the last move allowed it
    val memory: GameMemory, // to pass with the next reading
    val marked: Set<Int>, // the highlighted last move's squares
)

fun squareName(square: Int) = "${'a' + square % 8}${square / 8 + 1}"

private fun parseSquare(name: String): Int {
    require(name.length == 2 && name[0] in 'a'..'h' && name[1] in '1'..'8') { "Not a square: $name" }
    return (name[0] - 'a') + (name[1] - '1') * 8
}

/** Screen squares run row by row from the top-left; with black at the bottom the board is turned. */
private fun squareAt(screenIndex: Int, flipped: Boolean): Int {
    val index = if (flipped) 63 - screenIndex else screenIndex
    return index % 8 + 8 * (7 - index / 8)
}

/** Where a square is on screen: the inverse of squareAt. */
fun screenIndexOf(square: Int, flipped: Boolean): Int {
    val index = (7 - square / 8) * 8 + square % 8
    return if (flipped) 63 - index else index
}

/** The two screen squares a move in UCI goes between, to draw it. */
fun screenMove(uci: String, flipped: Boolean): Pair<Int, Int> =
    screenIndexOf(parseSquare(uci.substring(0, 2)), flipped) to screenIndexOf(parseSquare(uci.substring(2, 4)), flipped)

fun placement(board: Array<Char?>): String = (7 downTo 0).joinToString("/") { rank ->
    buildString {
        var empty = 0
        for (file in 0 until 8) {
            val piece = board[rank * 8 + file]
            if (piece == null) empty++ else {
                if (empty > 0) append(empty).also { empty = 0 }
                append(piece)
            }
        }
        if (empty > 0) append(empty)
    }
}

fun parsePlacement(text: String): Array<Char?> {
    val ranks = text.split("/")
    require(ranks.size == 8) { "Not a piece placement: $text" }
    val board = arrayOfNulls<Char>(64)
    ranks.forEachIndexed { i, rank ->
        var file = 0
        for (c in rank) {
            if (c.isDigit()) file += c - '0' else {
                require(c in "PNBRQKpnbrqk" && file < 8) { "Not a piece placement: $text" }
                board[(7 - i) * 8 + file++] = c
            }
        }
        require(file == 8) { "Not a piece placement: $text" }
    }
    return board
}

/** A pasted FEN made whole: what it leaves out is filled in, and rights the pieces do not allow are dropped. Throws
 *  IllegalArgumentException, saying why, if there can be no such position. */
fun legalFen(text: String): String {
    val fields = text.trim().split(Regex("\\s+"))
    val board = parsePlacement(fields[0])
    val side = fields.getOrNull(1) ?: "w"
    require(side == "w" || side == "b") { "Not a side to move: $side" }
    val possible = try {
        build(List(64) { board[squareAt(it, false)] }, List(64) { false }, false, side == "w", null, null, null)
    } catch (wrong: PositionError) {
        throw IllegalArgumentException(wrong.message)
    }
    val castling = possible.castlingOptions.filter { it in (fields.getOrNull(2) ?: possible.castlingOptions) }.ifEmpty { "-" }
    val passing = fields.getOrNull(3)?.takeIf { it in possible.enPassantOptions } ?: "-"
    val (quiet, number) = (fields.getOrNull(4)?.toIntOrNull()?.coerceAtLeast(0) ?: 0) to (fields.getOrNull(5)?.toIntOrNull()?.coerceAtLeast(1) ?: 1)
    return "${placement(board)} $side $castling $passing $quiet $number"
}

/** castling / enPassant: null picks them automatically, "" means none, otherwise the value to use.
 *  earlier: the memory of the previous reading; it only counts if this reading continues the same game. */
fun build(symbols: List<Char?>, highlighted: List<Boolean>, flipped: Boolean, whiteToMove: Boolean,
          castling: String?, enPassant: String?, earlier: GameMemory?): Position {
    val board = arrayOfNulls<Char>(64)
    val marked = mutableListOf<Int>()
    for (screenIndex in 0 until 64) {
        val square = squareAt(screenIndex, flipped)
        symbols[screenIndex]?.let { board[square] = it }
        if (highlighted[screenIndex]) marked += square
    }
    val castlingOptions = CASTLING.filter { (right, squares) ->
        board[squares.first] == (if (right.isUpperCase()) 'K' else 'k') && board[squares.second] == (if (right.isUpperCase()) 'R' else 'r')
    }.keys.joinToString("")
    var lost = if (earlier != null && continues(parsePlacement(earlier.board), board)) earlier.lostCastling else ""
    lost = CASTLING.keys.filter { it in lost || it !in castlingOptions }.joinToString("")
    val rights = castling ?: castlingOptions.filter { it !in lost }
    if (rights.any { it !in castlingOptions }) throw PositionError("Castling $rights is impossible here: the king or rook has left its square")

    val enPassantOptions = enPassantOptions(board, whiteToMove)
    val passing = enPassant ?: enPassantFromLastMove(marked, enPassantOptions)
    if (passing.isNotEmpty() && passing !in enPassantOptions) throw PositionError("En passant on $passing is impossible in this position")

    describeProblem(board, whiteToMove)?.let { throw PositionError("Not a legal position: $it") }
    val fen = "${placement(board)} ${if (whiteToMove) "w" else "b"} ${rights.ifEmpty { "-" }} ${passing.ifEmpty { "-" }} 0 1"
    return Position(fen, castlingOptions, enPassantOptions, GameMemory(placement(board), lost), marked.toSet())
}

/** Whether `later` can follow `earlier` in one game: no side gains pieces, and every pawn is one from before that
 *  only went forward. A reading from another game, or from earlier in this one, starts afresh. */
fun continues(earlier: Array<Char?>, later: Array<Char?>): Boolean = listOf(true, false).all { white ->
    val pieces = { board: Array<Char?> -> board.count { it != null && it.isUpperCase() == white } }
    val pawns = { board: Array<Char?> -> (0 until 64).filter { board[it] == if (white) 'P' else 'p' } }
    pieces(later) <= pieces(earlier) && pawnsWentForward(pawns(earlier), pawns(later), white)
}

/** Each pawn now matched to its own pawn from before, at most one file aside per rank it advanced. */
private fun pawnsWentForward(before: List<Int>, after: List<Int>, white: Boolean): Boolean {
    val direction = if (white) 1 else -1
    fun reachable(old: Int, new: Int): Boolean {
        val advance = (new / 8 - old / 8) * direction
        return advance >= 0 && kotlin.math.abs(new % 8 - old % 8) <= advance
    }
    val became = mutableMapOf<Int, Int>() // pawn before -> the pawn now it is matched to
    fun match(new: Int, tried: MutableSet<Int>): Boolean {
        for (old in before) {
            if (old !in tried && reachable(old, new)) {
                tried += old
                if (old !in became || match(became.getValue(old), tried)) {
                    became[old] = new
                    return true
                }
            }
        }
        return false
    }
    return after.all { match(it, mutableSetOf()) }
}

/** Squares behind an enemy pawn that could just have moved two squares and can be taken. */
private fun enPassantOptions(board: Array<Char?>, whiteToMove: Boolean): List<String> {
    val theirPawn = if (whiteToMove) 'p' else 'P'
    val ourPawn = if (whiteToMove) 'P' else 'p'
    val (pawnRank, behind, start) = if (whiteToMove) Triple(4, 5, 6) else Triple(3, 2, 1)
    return (0 until 8).filter { file ->
        board[pawnRank * 8 + file] == theirPawn && board[behind * 8 + file] == null && board[start * 8 + file] == null &&
            listOf(file - 1, file + 1).any { it in 0 until 8 && board[pawnRank * 8 + it] == ourPawn }
    }.map { squareName(behind * 8 + it) }
}

/** Apps highlight the last move's two squares: a two-square pawn move there means en passant is on. */
private fun enPassantFromLastMove(marked: List<Int>, options: List<String>): String {
    if (marked.size != 2) return ""
    return options.firstOrNull { val middle = parseSquare(it); setOf(middle - 8, middle + 8) == marked.toSet() } ?: ""
}

/** The colour that made the highlighted last move, if the screen shows one: true for white. */
fun lastMoverIsWhite(symbols: List<Char?>, highlighted: List<Boolean>): Boolean? {
    val moved = symbols.zip(highlighted).mapNotNull { (symbol, marked) -> symbol.takeIf { marked } }
    return if (moved.size == 1) moved[0].isUpperCase() else null
}

private fun describeProblem(board: Array<Char?>, whiteToMove: Boolean): String? {
    val problems = mutableListOf<String>()
    val kings = listOf('K', 'k').map { king -> board.count { it == king } }
    if (board.all { it == null }) problems += "the board is empty"
    if (kings.any { it == 0 }) problems += "a king is missing"
    if (kings.any { it > 1 }) problems += "more than one king of a colour"
    if (listOf(true, false).any { white ->
            board.count { it != null && it.isUpperCase() == white } > 16 || board.count { it == if (white) 'P' else 'p' } > 8
        }) problems += "too many pieces or pawns for one side"
    if ((0 until 8).any { board[it]?.lowercaseChar() == 'p' || board[56 + it]?.lowercaseChar() == 'p' }) {
        problems += "a pawn on the first or last rank (is the board flipped?)"
    }
    if (problems.isEmpty()) {
        val waiting = Board().apply { loadFromFen("${placement(board)} ${if (whiteToMove) "b" else "w"} - - 0 1") }
        if (waiting.isKingAttacked) problems += "the side not to move is in check: the wrong side is set to move"
    }
    return problems.takeIf { it.isNotEmpty() }?.joinToString("; ")
}
