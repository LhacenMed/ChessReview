package com.lhacenmed.chessreview.review

import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.play

/** The verdicts on moves, in the order the report lists them. said: after the move, "e4 is a book move". */
enum class MoveClass(val title: String, val said: String) {
    BRILLIANT("Brilliant", "is brilliant"),
    GREAT("Great", "is a great move"),
    TRICKY("Tricky", "is tricky"),
    BEST("Best", "is best"),
    EXCELLENT("Excellent", "is excellent"),
    GOOD("Good", "is good"),
    BOOK("Book", "is a book move"),
    FORCED("Forced", "is forced"),
    INACCURACY("Inaccuracy", "is an inaccuracy"),
    MISTAKE("Mistake", "is a mistake"),
    MISS("Miss", "is a miss"),
    BLUNDER("Blunder", "is a blunder");

    val bad get() = this == INACCURACY || this == MISTAKE || this == MISS || this == BLUNDER
    /** What a report counts it as: Chess.com's has no forced moves, which are the best there is. */
    val counted get() = if (this == FORCED) BEST else this
    /** Worth a mark of its own in the move list and the graph; the rest only say the move was fine. */
    val notable get() = this != BOOK && this != FORCED && this != BEST && this != EXCELLENT && this != GOOD && this != INACCURACY
}

/**
 * A played move with all its verdict needs. before: the engine's view of the position it was played in; after: of the
 * one it led to; earlier: of the one before the opponent's last move, null at the start of what is known. human: how
 * often players of the mover's rating play each move there, and replies: the opponent's in the position it led to, as
 * Maia-2 has it; null where the ratings or Maia-2 are not there, and the verdicts go by the engine alone. rating: the
 * mover's, 0 if it is not known.
 */
class Played(
    val position: Explored, val next: Explored, val before: PositionEval, val after: PositionEval,
    val earlier: PositionEval?, val book: Boolean,
    val human: Map<String, Float>? = null, val replies: Map<String, Float>? = null, rating: Int = 0,
) {
    private val curve = curveFor(rating)
    val uci = next.move!!
    val white = position.whiteToMove
    val grid = Grid(position.fen)
    val gridAfter = Grid(next.fen)
    val isBest = uci == before.best
    /** The engine's own choice loses nothing, whatever the deeper look after it says. */
    val loss = if (isBest) 0.0 else maxOf(0.0, points(before.eval) - points(after.eval))
    /** The same whatever the player's rating, for what is told in numbers. */
    val lossUnrated = if (isBest) 0.0 else maxOf(0.0, before.eval.expected(white) - after.eval.expected(white))
    val opponentLost = earlier?.let { maxOf(0.0, points(before.eval) - points(it.eval)) } ?: 0.0
    val recaptures = recaptures(position, uci)
    /** Every other move is clearly worse. */
    val only = isBest && before.lines.getOrNull(1)?.let { points(before.eval) - points(it.eval) >= ONLY_MOVE } == true
    /** The points the mover can expect, for their rating. */
    fun points(eval: Eval) = eval.expected(white, curve)
    /** Few players of the mover's rating would play it. */
    val hardToFind get() = (human?.get(uci) ?: 1f) < HARD_TO_FIND
    /** Players of the mover's rating mostly play it: the move they would choose first. */
    val usual get() = human?.maxByOrNull { it.value }?.let { it.key == uci && it.value >= USUAL } == true
}

// As Maia-2 has it, for players of the mover's rating.
internal const val HARD_TO_FIND = 0.25f // play it less often than this
private const val USUAL = 0.35f // their first choice, and at least this often
private const val MISSED_MOSTLY = 0.5f // the opponent finds the answer less often than this

// Expected points lost, see docs/MOVES.md.
private const val EXCELLENT_BELOW = 0.02
private const val GOOD_BELOW = 0.05
private const val INACCURACY_BELOW = 0.10
private const val MISTAKE_BELOW = 0.20
// For the verdicts that take more than that.
private const val ONLY_MOVE = 0.10 // the second best move loses at least this much more
private const val MATE_HASTENED = 3 // moves sooner
private const val ALREADY_WON = 600 // centipawns
private const val WON_SOONER = 300 // centipawns: how much more a sacrifice must bring where the game is won without it
private const val NOT_BAD = 0.45
private const val CHANCE = 0.55 // what there was to miss: an advantage

fun classify(played: Played): MoveClass = with(played) {
    if (position.legalMoves.size == 1) return MoveClass.FORCED
    if (next.gameOver?.reason == "checkmate") return if (punishes(this)) MoveClass.GREAT else MoveClass.BEST
    if (book && loss < INACCURACY_BELOW && !letsMateIn(this)) return MoveClass.BOOK // the list has bad openings too
    val kept = points(after.eval)
    if (loss < EXCELLENT_BELOW && !letsMateIn(this)) {
        if (isBrilliant(this, kept)) return MoveClass.BRILLIANT
        if (isBest && (punishes(this) || isGreat(this))) return MoveClass.GREAT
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

/** A sound sacrifice of a piece, by a side not worse after it. Where the game is won anyway it has to win it much sooner. */
private fun isBrilliant(played: Played, kept: Double): Boolean = with(played) {
    if (kept < NOT_BAD || uci.length == 5 || position.check) return false
    val otherwise = before.lines.firstOrNull { it.moves.first() != uci }?.eval ?: return false
    if (otherwise.forSide(white) >= ALREADY_WON && !(isBest && winsSooner(before.eval, otherwise, white))) return false
    return sacrificed(position, next, grid, gridAfter, uci) != null
}

private fun Eval.forSide(white: Boolean) = if (white) cp else -cp

private fun winsSooner(eval: Eval, than: Eval, white: Boolean): Boolean {
    val mate = eval.mateFor(white) ?: return eval.forSide(white) - than.forSide(white) >= WON_SOONER
    return mate < (than.mateFor(white) ?: Int.MAX_VALUE)
}

/** The square of a piece (not a pawn) the move offers: the opponent can win it for more than the move took. One that was
 *  lost already is no sacrifice, unless it could have been saved and something better was done. */
internal fun sacrificed(position: Explored, next: Explored, grid: Grid, after: Grid, uci: String): Int? {
    val white = position.whiteToMove
    val target = toSquare(uci)
    val won = grid.at[target]?.let(Grid::value) ?: 0
    val before = grid.hanging(white)
    return after.hanging(white).filter { (square, cost) ->
        after.at[square]!! !in "Pp" && cost >= 2 && cost > won &&
            (square == target || (before[square] ?: 0) < cost || canBeSaved(position, cost)) &&
            isOffer(next, grid, after, square, cost, moved = square == target)
    }.maxByOrNull { it.value }?.key
}

/** Taking the piece gains the opponent something. If it only lets as much be taken elsewhere that is a trade, but for the
 *  piece that moved: where taking it is what opens the way to that, it is the point of the sacrifice. */
private fun isOffer(next: Explored, grid: Grid, after: Grid, square: Int, cost: Int, moved: Boolean): Boolean {
    val white = !next.whiteToMove
    val takings = next.legalMoves.filter { toSquare(it) == square }
    val cheapest = takings.minOfOrNull { Grid.value(after.at[fromSquare(it)]!!) } ?: return false // cost goes by that one
    return takings.filter { Grid.value(after.at[fromSquare(it)]!!) == cheapest }.any { taking ->
        val taken = play(next, taking)
        if (taken.gameOver != null) return@any false
        val back = Grid(taken.fen).hanging(!white).filterKeys { it != square } // what is won back there is in the cost
        cost - (back.values.maxOrNull() ?: 0) >= 2 ||
            moved && back.any { (other, gain) -> gain >= cost && gain > grid.exchange(other, white) && taken.legalMoves.any { toSquare(it) == other } }
    }
}

/** Whether there was a move after which nothing worth that much could be taken. */
private fun canBeSaved(position: Explored, cost: Int): Boolean = position.legalMoves.any { move ->
    Grid(play(position, move).fen).hanging(position.whiteToMove).values.none { it >= cost }
}

/** The only good move: every other is clearly worse. Taking back and picking up loose pieces are too plain for it. */
private fun isGreat(played: Played): Boolean = with(played) {
    if (!only || recaptures || after.eval.mate != null) return false
    // With several legal replies to check, finding the sole escape from a forced mate matters.
    if (position.check) return before.lines[1].eval.mateFor(!white) != null
    return grid.at[toSquare(uci)].let { it == null || it in "Pp" } || grid.exchange(toSquare(uci), white) < 2
}

/** The only move that makes the opponent pay for the mistake they just made, as Chess.com calls it great: taking
 *  what they left loose, where every other move gives most of it back, or giving the mate they walked into. */
private fun punishes(played: Played): Boolean = with(played) {
    if (opponentLost < INACCURACY_BELOW || !isBest || position.check) return false
    if (next.gameOver?.reason == "checkmate") return true // there may be another mate: finding one is what counts
    return grid.at[toSquare(uci)] != null && !recaptures && only
}

/** The opponent had just erred, or mate was there, and the chance is gone without the move costing more than that. */
private fun isMiss(played: Played, kept: Double): Boolean = with(played) {
    if (before.eval.mateFor(white) != null && kept >= 0.5) return true
    if (points(before.eval) < CHANCE) return false
    val beforeTheirError = earlier?.let { points(it.eval) } ?: return false
    return opponentLost >= INACCURACY_BELOW && kept >= beforeTheirError - INACCURACY_BELOW
}

/** Not the best, but hard to meet: a sacrifice, where the best move is none. */
private fun isTricky(played: Played): Boolean = with(played) {
    if (recaptures || position.check || letsMateIn(this)) return false
    if ((human?.get(uci) ?: 0f) >= MISSED_MOSTLY) return false
    val best = before.best ?: return false
    // Hard to meet for the opponent's rating: most of them miss the answer.
    if ((after.best?.let { replies?.get(it) } ?: 0f) >= MISSED_MOSTLY) return false
    val offered = sacrificed(position, next, grid, gridAfter, uci) ?: return false
    if (offered != toSquare(uci) && offered in grid.hanging(white)) return false // left where it was lost already
    return play(position, best).let { better ->
        sacrificed(position, better, grid, Grid(better.fen), best) == null
    }
}
