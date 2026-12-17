package com.lhacenmed.chessreview.review

import com.lhacenmed.chessreview.chess.parsePlacement
import kotlin.math.abs

/** Pieces by square (a1 = 0) with what they attack: enough to see captures, threats and loose pieces. */
class Grid(val at: Array<Char?>) {
    constructor(fen: String) : this(parsePlacement(fen.substringBefore(' ')))

    fun squares(white: Boolean) = (0 until 64).filter { at[it]?.isUpperCase() == white }

    fun king(white: Boolean) = at.indexOf(if (white) 'K' else 'k')

    /** Squares the piece on `from` attacks: where it could capture, its own side's pieces included. */
    fun attacksFrom(from: Int): List<Int> {
        val piece = at[from] ?: return emptyList()
        return when (piece.lowercaseChar()) {
            'p' -> listOf(-1, 1).mapNotNull { step(from, it, if (piece.isUpperCase()) 1 else -1) }
            'n' -> KNIGHT.mapNotNull { (x, y) -> step(from, x, y) }
            'k' -> (STRAIGHT + DIAGONAL).mapNotNull { (x, y) -> step(from, x, y) }
            'b' -> DIAGONAL.flatMap { ray(from, it) }
            'r' -> STRAIGHT.flatMap { ray(from, it) }
            else -> (STRAIGHT + DIAGONAL).flatMap { ray(from, it) }
        }
    }

    fun attackers(target: Int, white: Boolean) = squares(white).filter { target in attacksFrom(it) }

    fun inCheck(white: Boolean) = king(white).let { it >= 0 && attackers(it, !white).isNotEmpty() }

    /** The squares from `from` on, up to and including the first piece. */
    fun ray(from: Int, direction: Pair<Int, Int>): List<Int> = buildList {
        var square = step(from, direction.first, direction.second)
        while (square != null) {
            add(square)
            if (at[square] != null) break
            square = step(square, direction.first, direction.second)
        }
    }

    fun moved(from: Int, to: Int) = Grid(at.copyOf().also { it[to] = it[from]; it[from] = null })

    /**
     * The material `white` wins by capturing on `target`, both sides taking with their cheapest piece and stopping
     * when it no longer pays; 0 if capturing wins nothing. A piece pinned to its king does not take.
     */
    fun exchange(target: Int, white: Boolean): Int {
        val victim = at[target] ?: return 0
        val after = attackers(target, white).sortedBy { value(at[it]!!) }.map { moved(it, target) }
            .firstOrNull { !it.inCheck(white) } ?: return 0
        return maxOf(0, value(victim) - after.exchange(target, !white))
    }

    /** The side's pieces the other side could win now, with the material each costs. The king is not one. */
    fun hanging(white: Boolean): Map<Int, Int> = squares(white).filter { at[it]!!.lowercaseChar() != 'k' }
        .associateWith { exchange(it, !white) }.filterValues { it > 0 }

    fun material(white: Boolean) = squares(white).sumOf { square -> at[square]!!.let { if (it in "Kk") 0 else value(it) } }

    companion object {
        val STRAIGHT = listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0)
        val DIAGONAL = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
        private val KNIGHT = listOf(1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2)

        fun step(from: Int, x: Int, y: Int): Int? {
            val file = from % 8 + x
            val rank = from / 8 + y
            return if (file in 0..7 && rank in 0..7) rank * 8 + file else null
        }

        fun value(piece: Char) = when (piece.lowercaseChar()) { 'p' -> 1; 'n', 'b' -> 3; 'r' -> 5; 'q' -> 9; else -> 100 }
    }
}

fun square(name: String) = (name[0] - 'a') + (name[1] - '1') * 8
fun fromSquare(uci: String) = square(uci.substring(0, 2))
fun toSquare(uci: String) = square(uci.substring(2, 4))
fun distance(a: Int, b: Int) = maxOf(abs(a % 8 - b % 8), abs(a / 8 - b / 8))
