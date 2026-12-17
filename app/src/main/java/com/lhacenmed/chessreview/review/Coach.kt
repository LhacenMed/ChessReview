package com.lhacenmed.chessreview.review

import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.play

/** NEXT: the best move after one the user tried; TEST: the move to hear a sound with. */
enum class ArrowKind { BEST, IDEA, REPLY, NEXT, TEST }

data class Arrow(val from: Int, val to: Int, val kind: ArrowKind)

/** What the coach says of a move, and shows on the board. targets: squares in red, what the move is after;
 *  replySquare: in amber, where the opponent's answer goes. show: the line worth playing out, from after the move. */
data class Advice(
    val text: String, val more: String, val arrows: List<Arrow> = emptyList(), val targets: List<Int> = emptyList(),
    val replySquare: Int? = null, val show: List<String> = emptyList(),
)

private const val TELLING = 25 // an idea of at least this weight is worth a sentence of its own
private val HARMLESS = setOf("recaptures", "maintains", "defends", "moves") // nothing a move is to blame for allowing

/** The coach's words on a move: why it is good, or what was better and what the opponent now gets. */
fun advise(played: Played, verdict: MoveClass, opening: String?): Advice = with(played) {
    val own = idea(position, next, after.eval, after.lines.firstOrNull()?.moves.orEmpty())
    val better = before.lines.firstOrNull()?.takeIf { !isBest }?.let { ideaOf(position, it) }
    val reply = after.lines.firstOrNull()?.let { ideaOf(next, it) }
    val ownArrows = own.targets.filter { own.weight in TELLING until 95 && it != toSquare(uci) && toSquare(uci) in gridAfter.attackers(it, white) }
        .map { Arrow(toSquare(uci), it, ArrowKind.IDEA) }

    if (!verdict.bad) {
        val text = when (verdict) {
            MoveClass.BOOK -> sentence(gerund(own))
            MoveClass.BRILLIANT -> {
                val gift = sacrificed(position, next, grid, gridAfter, uci)?.let { name(gridAfter.at[it]!!) } ?: "piece"
                "What a find! This sacrifices a $gift " + (after.eval.mateFor(white)?.let { "to force checkmate." }
                    ?: if (after.eval.expected(white) > 0.7) "for a winning position." else "and it works.")
            }
            MoveClass.GREAT -> "This is the only move that keeps things on track. " + sentence("It ${own.present}")
            MoveClass.TRICKY -> "It is not the engine’s choice, but it ${own.present}, and that is hard to meet."
            MoveClass.FORCED -> "There is no choice here: this is the only legal move."
            else -> if (own.weight == 0) "A solid move that keeps the position together." else sentence("This ${own.present}")
        } + if (verdict == MoveClass.BEST && only) " Every other move is clearly worse." else ""
        return Advice(text, more(this, better?.first, opening), ownArrows, own.targets.takeIf { ownArrows.isNotEmpty() || own.third == "attacks" }.orEmpty(),
            show = if (verdict == MoveClass.BOOK) emptyList() else after.lines.firstOrNull()?.moves.orEmpty())
    }

    val allows = reply?.second?.takeIf { it.weight >= TELLING && it.third !in HARMLESS }
    val mated = after.eval.mateFor(!white) != null
    val missed = better?.second?.takeIf { it.weight > 0 }?.let { idea ->
        if (idea.verb == own.verb && idea.rest == own.rest) "This misses a better way to ${idea.infinitive}."
        else "The better move was to ${idea.infinitive}."
    }
    val allowed = allows?.let { "This allows the opponent to ${it.infinitive}." }
    val text = if (next.gameOver != null) listOfNotNull(sentence("This ${own.present}"), missed).joinToString(" ")
        else if (mated) allowed ?: "This allows a forced checkmate."
        else listOfNotNull(missed, allowed.takeIf { verdict != MoveClass.MISS }).joinToString(" ").ifEmpty { "There was a stronger move here." }
    val replyMove = reply?.first?.move?.takeIf { allows != null && (mated || verdict != MoveClass.MISS) }
    return Advice(
        text, more(this, better?.first, opening),
        listOfNotNull(
            better?.first?.move?.takeIf { !mated || before.eval.mateFor(!white) == null }?.let { Arrow(fromSquare(it), toSquare(it), ArrowKind.BEST) },
            replyMove?.let { Arrow(fromSquare(it), toSquare(it), ArrowKind.REPLY) },
        ),
        replySquare = replyMove?.let(::toSquare),
        show = after.lines.firstOrNull()?.moves.orEmpty(),
    )
}

private fun sentence(text: String) = text.replaceFirstChar { it.uppercase() } + "."

/** "controls the center and open up ..." as "Controlling the center and opening up ...". */
private fun gerund(idea: Idea): String {
    fun ing(verb: String) = when {
        verb == "pin" || verb == "win" -> "${verb}ning"
        verb == "put" -> "putting"
        verb == "control" -> "controlling"
        verb.endsWith("e") -> verb.dropLast(1) + "ing"
        else -> verb + "ing"
    }
    return ing(idea.verb) + " " + idea.rest.replace(" and open ", " and opening ").replace(" and attack ", " and attacking ")
}

/** What "Explain" adds: the numbers behind the verdict and the line the engine had in mind. */
private fun more(played: Played, better: Explored?, opening: String?): String = with(played) {
    fun percent(eval: Eval) = "${(eval.expected(white) * 100).toInt()}%"
    val side = if (white) "White" else "Black"
    listOfNotNull(
        opening?.let { "Opening: $it." },
        if (loss >= 0.02) "$side’s winning chances went from ${percent(before.eval)} to ${percent(after.eval)}."
        else "$side’s winning chances stay at ${percent(after.eval)}.",
        better?.let { "Best was ${line(position, before.lines.first().moves.take(5))}." },
        after.lines.firstOrNull()?.let { "Expected next: ${line(next, it.moves.take(4))}." },
    ).joinToString(" ")
}

/** Moves in UCI as they are written in a game: 14. Bf4 Nc6. */
fun line(start: Explored, moves: List<String>): String {
    var at = start
    return buildString {
        moves.forEachIndexed { i, uci ->
            if (uci !in at.legalMoves) return@buildString
            val number = at.fen.split(' ')[5]
            if (at.whiteToMove) append("$number. ") else if (i == 0) append("$number... ")
            at = play(at, uci)
            append(at.san).append(' ')
        }
    }.trim()
}

/** The story of the game in a line, from how the evaluation went. */
fun summary(evals: List<Eval>, result: String): String {
    if (result == "*") return "This game has no result. Let’s see how it was going."
    val shares = evals.map { it.expected(true) }
    val white = result == "1-0"
    if (result != "1-0" && result != "0-1") {
        val swing = shares.maxOrNull()!! - shares.minOrNull()!!
        return if (swing < 0.35) "A balanced game that neither side let slip ended in a draw."
        else "Both sides had their chances, but the game ended in a draw."
    }
    val winner = if (white) "White" else "Black"
    val loser = if (white) "Black" else "White"
    val own = shares.map { if (white) it else 1 - it }
    val turns = own.zipWithNext().count { (a, b) -> (a < 0.5) != (b < 0.5) && kotlin.math.abs(a - b) > 0.1 }
    val lowest = own.min()
    val late = own.dropLast(maxOf(1, own.size / 10)).lastOrNull() ?: 0.5
    return when {
        own.last() < 0.35 -> "$loser was doing better, but $winner got the win in the end."
        late < 0.55 && own.size > 20 -> "It was close until the end, when $winner pulled ahead and won."
        turns >= 4 -> "The lead changed hands again and again, and $winner came out on top."
        lowest < 0.25 -> "$winner came back from a lost position and got the win."
        lowest < 0.42 -> "$winner caught up after a difficult start and got the win."
        own.drop(own.size / 3).all { it > 0.7 } -> "$winner took the lead early and never let go of it."
        else -> "$winner built up an advantage step by step and won."
    }
}

