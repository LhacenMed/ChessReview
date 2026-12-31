package com.lhacenmed.chessreview.review

import com.lhacenmed.chessreview.chess.START_FEN
import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.chess.play
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Whole games Chess.com gave its verdicts on, held against this app's on Stockfish's evaluations at two strengths. */
class VerdictsTest {
    private class Judged(val san: String, val theirs: String, val ours: String)

    private fun eval(text: String) = text.split(',').let { Eval(it[0].toInt(), it[1].toIntOrNull()) }
    private fun seen(text: String): PositionEval? = text.split('|').map { it.split(';') }.takeIf { it[0].size == 2 }?.let { parts ->
        PositionEval(eval(parts[0][0]), parts.drop(1).map { PvLine(eval(it[0]), it[1].split(' ')) }, parts[0][1].toInt())
    }

    /** Lines of moves from the start: the move, Chess.com's verdict or "-", and what Stockfish found after it. */
    private fun judge(name: String, ratings: Pair<Int, Int> = 0 to 0): List<Judged> =
        javaClass.getResource("/verdicts/$name.txt")!!.readText().split("LINE\n").filter { it.isNotBlank() }.flatMap { block ->
            val rows = block.trim().lines().map { it.substringBefore('\t').split(' ') to seen(it.substringAfter('\t')) }
            val line = rows.drop(1).runningFold(explore(START_FEN)) { at, (move, _) -> play(at, move[0]) }
            val book = Openings.bookMoves(line)
            (1..rows.lastIndex).mapNotNull { i ->
                val theirs = rows[i].first[1].takeIf { it != "-" } ?: return@mapNotNull null
                val white = line[i - 1].whiteToMove
                val played = Played(line[i - 1], line[i], rows[i - 1].second!!, rows[i].second!!, rows.getOrNull(i - 2)?.second, i <= book,
                    rating = if (white) ratings.first else ratings.second)
                Judged("${(i + 1) / 2}${if (white) "." else "..."}${line[i].san}", theirs, classify(played).title)
            }
        }

    private fun List<Judged>.of(verdict: MoveClass, by: (Judged) -> String) = filter { by(it) == verdict.title }.map { it.san }

    @Test fun `the same moves are brilliant`() {
        for (all in listOf(judge("fish250000"), judge("fish1000000"), judge("helium", 1728 to 1658)))
            assertEquals(all.of(MoveClass.BRILLIANT) { it.theirs }, all.of(MoveClass.BRILLIANT) { it.ours })
    }

    @Test fun `the same moves are book, though the list lacks one on the way`() {
        for (all in listOf(judge("fish250000"), judge("helium", 1728 to 1658)))
            assertEquals(all.of(MoveClass.BOOK) { it.theirs }, all.of(MoveClass.BOOK) { it.ours })
    }

    /** Their engine is another one, so moves near a limit fall on either side of it: a floor, to be raised, not lowered. */
    @Test fun `most of the others agree`() {
        for ((name, least) in listOf("fish250000" to 101, "fish1000000" to 105)) {
            val all = judge(name)
            val off = all.filter { it.theirs != it.ours }.map { "${it.san} ${it.theirs}/${it.ours}" }
            assertTrue("${all.size - off.size} of ${all.size}: $off", all.size - off.size >= least)
        }
    }

    @Test fun `weaker players lose less by the same mistake`() {
        val (even, lost) = Eval(-150) to Eval(-494)
        fun loss(rating: Int) = curveFor(rating).let { even.expected(true, it) - lost.expected(true, it) }
        assertTrue(loss(660) < 0.2 && loss(1700) > 0.2) // a mistake at 660, as Chess.com had it
    }
}
