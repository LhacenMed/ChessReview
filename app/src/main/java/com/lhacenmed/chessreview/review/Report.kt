package com.lhacenmed.chessreview.review

import com.lhacenmed.chessreview.chess.Explored
import kotlin.math.exp
import kotlin.math.roundToInt

/** A played move with its verdict. played: null for the start position or where an evaluation is missing. */
class ReviewedMove(val position: Explored, val played: Played, val verdict: MoveClass, val opening: String?) {
    val advice by lazy { advise(played, verdict, opening) } // takes a moment, and only the moves looked at need one
}

class SideReport(
    val accuracy: Double, val counts: Map<MoveClass, Int>, val rating: Int,
    val phases: Map<Skill, MoveClass?>, // null: nothing of the kind in this game
)

enum class Skill(val title: String) { OPENING("Opening"), TACTICS("Tactics"), STRATEGY("Strategy"), ENDGAME("Endgame") }

/** positions: the whole game, the start first; moves[i] led to positions[i + 1]. */
class GameReport(
    val positions: List<Explored>, val evals: List<PositionEval>, val moves: List<ReviewedMove>,
    val white: SideReport, val black: SideReport, val opening: String?, val summary: String,
) {
    /** The moves "Next" stops at, as indices of moves: the last book move, the notable ones and the last. */
    fun keyMoves(sides: Set<Boolean>): List<Int> {
        val lastBook = moves.indexOfLast { it.verdict == MoveClass.BOOK }
        return moves.indices.filter { i ->
            val verdict = moves[i].verdict
            i == lastBook || i == moves.lastIndex ||
                (moves[i].played.white in sides && (verdict.notable || verdict == MoveClass.INACCURACY))
        }
    }
}

/** The verdict on every move of a game, from the engine's view of every position in it. humans: Maia-2's view of each
 *  position, for the ratings of the game's players; empty where it is not known. ratings: White's and Black's, 0 if not known. */
fun report(positions: List<Explored>, seen: List<PositionEval>, result: String, humans: List<Map<String, Float>> = emptyList(),
           ratings: Pair<Int, Int> = 0 to 0): GameReport {
    val evals = positions.zip(seen) { position, eval -> over(position) ?: eval } // a review from before may not know the draw
    var opening: String? = null
    val book = Openings.bookMoves(positions)
    val moves = (1..positions.lastIndex).map { i ->
        val inBook = i <= book
        if (inBook) Openings.nameOf(positions[i].fen)?.let { opening = it }
        val played = Played(positions[i - 1], positions[i], evals[i - 1], evals[i], evals.getOrNull(i - 2), inBook, humans.getOrNull(i - 1), humans.getOrNull(i),
            if (positions[i - 1].whiteToMove) ratings.first else ratings.second)
        ReviewedMove(positions[i], played, classify(played), opening.takeIf { inBook })
    }
    fun side(white: Boolean): SideReport {
        val own = moves.filter { it.played.white == white }
        val accuracy = accuracy(own.map { it.played })
        return SideReport(accuracy, own.groupingBy { it.verdict.counted }.eachCount(), gameRating(accuracy),
            Skill.entries.associateWith { skill -> skillOf(own.filter { skill in skillsOf(it) }) })
    }
    return GameReport(positions, evals, moves, side(true), side(false), opening, summary(evals.map { it.eval }, result))
}

/**
 * How well a side played, 0 to 100. There is no agreed way to count it; this was fitted to the accuracies
 * published for 154 public games of players rated 100 to 2700, and is 3.7 off on average for games it was not fitted to.
 */
fun accuracy(moves: List<Played>): Double {
    if (moves.isEmpty()) return 100.0
    val kept = moves.map { exp(-6.86 * it.lossUnrated) }.average()
    // Finding good moves counts for more where the game is open than where it is long decided.
    val open = moves.map { it.before.eval.expected(it.white).let { chance -> 4 * chance * (1 - chance) } }.average()
    return (169.3 * kept + 20.2 * open - 82.3).coerceIn(0.0, 100.0)
}

/** The strength a game of this accuracy looks like, to the nearest 50. */
fun gameRating(accuracy: Double): Int = (((accuracy - 52) * 46).coerceIn(100.0, 2900.0) / 50).roundToInt() * 50

private fun skillsOf(move: ReviewedMove): List<Skill> {
    val played = move.played
    val phase = phaseOf(played.position.fen)
    val second = played.before.lines.getOrNull(1)?.eval
    // Where one move is much better than the next, or pieces are taken or the king attacked, it is about tactics.
    val sharp = played.grid.at[toSquare(played.uci)] != null || played.next.check || played.position.check ||
        (second != null && played.before.eval.expected(played.white) - second.expected(played.white) >= 0.1)
    return buildList {
        if (phase == Phase.OPENING) add(Skill.OPENING)
        if (phase == Phase.ENDGAME) add(Skill.ENDGAME)
        if (phase != Phase.OPENING) add(if (sharp) Skill.TACTICS else Skill.STRATEGY)
    }
}

private fun skillOf(moves: List<ReviewedMove>): MoveClass? {
    if (moves.isEmpty()) return null
    return when (moves.map { it.played.lossUnrated }.average()) {
        in 0.0..0.012 -> MoveClass.BEST
        in 0.012..0.03 -> MoveClass.EXCELLENT
        in 0.03..0.065 -> MoveClass.GOOD
        in 0.065..0.10 -> MoveClass.INACCURACY
        in 0.10..0.16 -> MoveClass.MISTAKE
        else -> MoveClass.BLUNDER
    }
}
