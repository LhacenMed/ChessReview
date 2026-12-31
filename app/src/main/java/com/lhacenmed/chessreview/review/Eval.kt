package com.lhacenmed.chessreview.review

import com.lhacenmed.chessreview.engine.EngineLine
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp

private const val MATE_CP = 100_000

/** A position's worth from White's view. mate: in how many moves, always positive, with cp's sign for who gives it;
 *  0 once it is on the board. */
data class Eval(val cp: Int, val mate: Int? = null) {
    val whiteAhead get() = cp >= 0

    /** As shown beside a move: +0.32, -M1, and the result once it is mate. */
    val text: String get() = when (mate) {
        null -> String.format(Locale.US, "%+.2f", cp / 100.0)
        0 -> if (cp > 0) "1-0" else "0-1"
        else -> (if (cp > 0) "+M" else "-M") + mate
    }

    /** How many points the side can expect, 0 to 1, by the usual logistic curve; [curve]: how fast they rise. */
    fun expected(white: Boolean, curve: Double = CURVE): Double {
        val forWhite = if (mate != null) (if (cp > 0) 1.0 else 0.0) else 1 / (1 + exp(-curve * cp))
        return if (white) forWhite else 1 - forWhite
    }

    /** Moves until the side gives mate, or null if it does not. */
    fun mateFor(white: Boolean) = mate?.takeIf { (cp > 0) == white }

    companion object {
        // Games show 0.0035 (amateurs) to 0.0037 (masters), so the rating changes next to nothing here.
        private const val CURVE = 0.0035
        val EVEN = Eval(0)
        fun mate(moves: Int, byWhite: Boolean) = Eval(if (byWhite) MATE_CP else -MATE_CP, abs(moves))
    }
}

/** How fast points rise with the evaluation, as Chess.com's verdicts have it for a player of this rating: the weaker the
 *  player, the less an advantage is worth. Fitted to its verdicts on games rated 660 and 1700, and unrated (0) ones. */
fun curveFor(rating: Int): Double = if (rating <= 0) 0.0028 else (0.0035 + (rating - 1700) * 0.00000077).coerceIn(0.0025, 0.0037)

/** One of the engine's lines, best first: what it is worth and its moves in UCI. */
data class PvLine(val eval: Eval, val moves: List<String>)

/** What the engine found for a position. No lines: the game is over there, and eval says how. */
data class PositionEval(val eval: Eval, val lines: List<PvLine>, val depth: Int) {
    val best get() = lines.firstOrNull()?.moves?.firstOrNull()
}

/** Stockfish's lines, scored for the side to move, as an evaluation of `fen` from White's view. */
fun positionEval(fen: String, found: List<EngineLine>): PositionEval {
    val white = fen.split(' ')[1] == "w"
    val lines = found.map { line ->
        val eval = line.mate?.let { Eval.mate(it, byWhite = (it > 0) == white) }
            ?: Eval((line.centipawns ?: 0) * if (white) 1 else -1)
        PvLine(eval, line.moves.take(PV_KEPT))
    }
    return PositionEval(lines.first().eval, lines, found.first().depth)
}

private const val PV_KEPT = 10
