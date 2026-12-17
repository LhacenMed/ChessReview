package com.lhacenmed.chessreview.review

import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.play

/** Chess.com's verdicts, in the order its report lists them. said: after the move, "e4 is a book move". */
enum class MoveClass(val title: String, val said: String) {
    BRILLIANT("Brilliant", "is brilliant"),
    GREAT("Great", "is a great move"),
    TRICKY("Tricky", "is tricky"),
    BEST("Best", "is best"),
    EXCELLENT("Excellent", "is excellent"),
    GOOD("Good", "is good"),
    BOOK("Book", "is a book move"),
    FORCED("Forced", "is forced"), // not in that list
    INACCURACY("Inaccuracy", "is an inaccuracy"),
    MISTAKE("Mistake", "is a mistake"),
    MISS("Miss", "is a miss"),
    BLUNDER("Blunder", "is a blunder");

    val bad get() = this == INACCURACY || this == MISTAKE || this == MISS || this == BLUNDER
    /** Worth a mark of its own in the move list and the graph; the rest only say the move was fine. */
    val notable get() = this != BOOK && this != FORCED && this != BEST && this != EXCELLENT && this != GOOD && this != INACCURACY
}

/**
 * A played move with all its verdict needs. before: the engine's view of the position it was played in; after: of the
 * one it led to; earlier: of the one before the opponent's last move, null at the start of what is known.
 */
class Played(
    val position: Explored, val next: Explored, val before: PositionEval, val after: PositionEval,
    val earlier: PositionEval?, val book: Boolean,
) {
    val uci = next.move!!
    val white = position.whiteToMove
    val grid = Grid(position.fen)
    val gridAfter = Grid(next.fen)
    val isBest = uci == before.best
    /** The engine's own choice loses nothing, whatever the deeper look after it says. */
    val loss = if (isBest) 0.0 else maxOf(0.0, before.eval.expected(white) - after.eval.expected(white))
    val opponentLost = earlier?.let { maxOf(0.0, it.eval.expected(!white) - before.eval.expected(!white)) } ?: 0.0
    val recaptures = recaptures(position, uci)
    /** Every other move is clearly worse. */
    val only = isBest && before.lines.getOrNull(1)?.let { before.eval.expected(white) - it.eval.expected(white) >= ONLY_MOVE } == true
}

// Expected points lost, from Chess.com's help page "How are moves classified?".
private const val EXCELLENT_BELOW = 0.02
private const val GOOD_BELOW = 0.05
private const val INACCURACY_BELOW = 0.10
private const val MISTAKE_BELOW = 0.20
// The rules it describes without giving numbers.
private const val ONLY_MOVE = 0.10 // the second best move loses at least this much more
private const val MATE_HASTENED = 3 // moves sooner
private const val ALREADY_WON = 0.92
private const val NOT_BAD = 0.45

fun classify(played: Played): MoveClass = with(played) {
    if (position.legalMoves.size == 1) return MoveClass.FORCED
    if (next.gameOver?.reason == "checkmate") return MoveClass.BEST
    if (book && loss < INACCURACY_BELOW && !letsMateIn(this)) return MoveClass.BOOK // the list has bad openings too
    val kept = after.eval.expected(white)
    if (loss < EXCELLENT_BELOW && !letsMateIn(this)) {
        if (isBrilliant(this, kept)) return MoveClass.BRILLIANT
        if (isBest && isGreat(this, kept)) return MoveClass.GREAT
        return if (isBest) MoveClass.BEST else MoveClass.EXCELLENT
    }
    val plain = when {
        loss < GOOD_BELOW && !letsMateIn(this) -> MoveClass.GOOD
        loss < INACCURACY_BELOW -> MoveClass.INACCURACY
        loss < MISTAKE_BELOW -> MoveClass.MISTAKE
        else -> MoveClass.BLUNDER
    }
    if (loss >= INACCURACY_BELOW && isMiss(this, kept)) return MoveClass.MISS
    if (!plain.bad || plain == MoveClass.INACCURACY) if (isTricky(this)) return MoveClass.TRICKY
    return plain
}

/** Walking into a mate that was not there, or was far off, costs a lost side few points, yet is never a good move. */
private fun letsMateIn(played: Played): Boolean = with(played) {
    val mate = after.eval.mateFor(!white) ?: return false
    !isBest && (before.eval.mateFor(!white) ?: Int.MAX_VALUE) > mate + MATE_HASTENED
}

/** A good sacrifice of a piece, by a side not worse after it and not winning anyway without it. */
private fun isBrilliant(played: Played, kept: Double): Boolean = with(played) {
    if (kept < NOT_BAD || uci.length == 5 || position.check) return false
    val otherwise = before.lines.firstOrNull { it.moves.first() != uci }?.eval ?: return false
    if (otherwise.expected(white) >= ALREADY_WON || otherwise.mateFor(white) != null) return false
    return sacrificed(position, next, grid, gridAfter, uci) != null
}

/** The square of a piece (not a pawn) the move gives up: the opponent can win it for good, for more than the move
 *  took. One that was lost already is no sacrifice, unless saving it was possible and something better was done. */
internal fun sacrificed(position: Explored, next: Explored, grid: Grid, after: Grid, uci: String): Int? {
    val white = position.whiteToMove
    val won = grid.at[toSquare(uci)]?.let(Grid::value) ?: 0
    val before = grid.hanging(white)
    val offered = after.hanging(white).filter { (square, cost) ->
        val piece = after.at[square]!!
        piece !in "Pp" && cost - won >= 2 && next.legalMoves.any { toSquare(it) == square } &&
            // the same piece, lost just the same before: only counts if it could have been saved
            (square == toSquare(uci) || before[square] != cost || canBeSaved(position, square))
    }
    return offered.filter { (square, cost) ->
        // Taking it must not just lose as much elsewhere at once: that is a trade.
        next.legalMoves.filter { toSquare(it) == square }.any { taking ->
            val taken = play(next, taking)
            val back = Grid(taken.fen).hanging(!white).values.maxOrNull() ?: 0
            taken.gameOver == null && (cost - back >= 2 || Grid(taken.fen).hanging(!white).keys.all { it == square })
        }
    }.maxByOrNull { it.value }?.key
}

private fun canBeSaved(position: Explored, square: Int): Boolean {
    val white = position.whiteToMove
    return position.legalMoves.any { move ->
        val after = Grid(play(position, move).fen)
        val now = if (fromSquare(move) == square) toSquare(move) else square
        after.hanging(white)[now] == null
    }
}

/** The only good move: every other is clearly worse. Taking back and picking up loose pieces are too plain for it. */
private fun isGreat(played: Played, kept: Double): Boolean = with(played) {
    if (kept < NOT_BAD || recaptures || position.check || after.eval.mateFor(white) != null) return false
    if (!only) return false
    val free = grid.at[toSquare(uci)]?.let { it !in "Pp" && grid.exchange(toSquare(uci), white) >= Grid.value(it) } ?: false
    return !free
}

/** The opponent had just erred, or mate was there, and the chance is gone without the move costing more than that. */
private fun isMiss(played: Played, kept: Double): Boolean = with(played) {
    if (before.eval.mateFor(white) != null && kept >= 0.5) return true
    val beforeTheirError = earlier?.eval?.expected(white) ?: return false
    return opponentLost >= INACCURACY_BELOW && kept >= beforeTheirError - INACCURACY_BELOW
}

/** Not the best, but hard to meet: a sacrifice or a real threat, where the best move is neither. */
private fun isTricky(played: Played): Boolean = with(played) {
    if (recaptures || position.check || after.eval.expected(white) < NOT_BAD) return false
    val best = before.best ?: return false
    return isThreat(position, next, grid, gridAfter, uci) && play(position, best).let { better ->
        !isThreat(position, better, grid, Grid(better.fen), best)
    }
}

private fun isThreat(position: Explored, next: Explored, grid: Grid, after: Grid, uci: String): Boolean =
    sacrificed(position, next, grid, after, uci) != null || forked(after, toSquare(uci)).size >= 2 || threatensMate(next)
