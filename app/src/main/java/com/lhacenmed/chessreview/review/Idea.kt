package com.lhacenmed.chessreview.review

import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.play

/**
 * What a move does, in words that fit both "The better move was to ..." and "This ...": `verb` then `rest`, where
 * `third` is the verb for "this". targets: the squares it is about; weight: how much it matters, 0 for small talk.
 */
data class Idea(val verb: String, val third: String, val rest: String, val targets: List<Int> = emptyList(), val weight: Int = 1) {
    val infinitive get() = "$verb $rest"
    val present get() = "$third " + rest.replace(" and open ", " and opens ").replace(" and attack ", " and attacks ")
}

fun name(piece: Char) = when (piece.lowercaseChar()) {
    'p' -> "pawn"; 'n' -> "knight"; 'b' -> "bishop"; 'r' -> "rook"; 'q' -> "queen"; else -> "king"
}

private val CENTER = listOf("d4", "e4", "d5", "e5").map(::square)
private fun a(piece: Char) = "a ${name(piece)}"
private fun the(piece: Char) = if (piece.lowercaseChar() in "kq") "the ${name(piece)}" else a(piece)

/** Whether the move takes what has just taken something there. */
fun recaptures(position: Explored, uci: String) = toSquare(uci) in position.marked && 'x' in position.san.orEmpty()

private fun balance(at: Explored, white: Boolean) = Grid(at.fen).let { it.material(white) - it.material(!white) }

/** How far ahead in material the side that moved to `next` is once the engine's line, what follows, has run: counted
 *  after its last move that took nothing, as a line can end halfway through a trade. */
private fun settled(next: Explored, line: List<String>): Int {
    var at = next
    val balances = mutableListOf(balance(next, !next.whiteToMove))
    for (uci in line) {
        if (uci !in at.legalMoves) break
        at = play(at, uci)
        balances += balance(at, !next.whiteToMove)
    }
    return balances[(balances.lastIndex downTo 1).firstOrNull { balances[it] == balances[it - 1] } ?: balances.lastIndex]
}

private const val RECENT = 6 // moves of either side: what was lost within them is still being made up for

/** The most telling thing about the move from `position` to `next`; eval and line: the engine's view after it. */
fun idea(position: Explored, next: Explored, eval: Eval?, line: List<String>): Idea {
    val uci = next.move!!
    val white = position.whiteToMove
    val grid = Grid(position.fen)
    val after = Grid(next.fen)
    val (from, to) = fromSquare(uci) to toSquare(uci)
    val piece = grid.at[from]!!
    val kind = piece.lowercaseChar()
    val passing = kind == 'p' && from % 8 != to % 8 && grid.at[to] == null
    val taken = if (passing) 'p' else grid.at[to]
    val minor = kind == 'n' || kind == 'b'
    val developing = minor && from / 8 == (if (white) 0 else 7) && to / 8 != from / 8
    val theirHome = if (white) "Black" else "White"

    if (next.gameOver?.reason == "checkmate") return Idea("checkmate", "checkmates", "the king", listOf(after.king(!white)), 100)
    if (next.gameOver != null) return Idea("end", "ends", "the game in a draw by ${next.gameOver.reason}", weight = 60)
    eval?.mateFor(white)?.let { mate ->
        return Idea("force", "forces", if (mate == 1) "checkmate on the next move" else "checkmate in $mate moves",
            listOf(after.king(!white)), 95)
    }
    if (uci.length == 5) return Idea("promote", "promotes", "a pawn to ${if (uci[4] == 'n') "a knight" else "a ${name(uci[4])}"}", listOf(to), 80)

    if (next.times == 2) return Idea("repeat", "repeats", "the position, which is a draw the third time", weight = 50)

    val lost = after.exchange(to, !white)
    val retaking = recaptures(position, uci)
    if (taken != null) {
        // What was just lost there counts too; where it is not known, the trade is taken to be even.
        val paid = if (retaking) position.before?.let { Grid(it.fen).at[to] ?: 'p' } ?: taken else null
        val gain = Grid.value(taken) - lost - (paid?.let(Grid::value) ?: 0)
        val ahead = if (gain >= 1) settled(next, line) else 0
        if (gain >= 1 && ahead > balance(position.before.takeIf { retaking } ?: position, white)) {
            val recent = generateSequence(position) { it.before }.take(RECENT + 1).maxOf { balance(it, white) }
            if (recent >= ahead) return Idea("win", "wins", "back ${a(taken)}", listOf(to), 30)
            val what = when {
                lost > 0 -> if (taken in "Rr" && minor && !retaking) "the exchange" else "material"
                paid != null -> "${a(taken)} for ${a(paid)}"
                taken in "Pp" -> a(taken)
                else -> "a free ${name(taken)}"
            }
            return Idea("win", "wins", what, listOf(to), if (gain == 1) 45 else if (lost == 0) 70 else 65)
        }
        if (gain >= 1 && !retaking) return Idea("take", "takes", a(taken), listOf(to), 28) // but not for good
    }
    // Out of check comes first: whatever else the move does, it answers the check.
    if (position.check && kind == 'k' && taken == null) return Idea("get", "gets", "the king out of check", weight = 10)
    if (position.check && taken == null) {
        val checker = grid.attackers(grid.king(white), !white).singleOrNull()?.let { grid.at[it] }
        return Idea("block", "blocks", "the check" + (checker?.let { " from the ${name(it)}" } ?: ""), listOf(to), 34)
    }
    val fork = forked(after, to)
    if (fork.size >= 2) {
        val worst = fork.sortedByDescending { Grid.value(after.at[it]!!) }.take(2)
        return Idea("fork", "forks", worst.joinToString(" and ") { the(after.at[it]!!) }, worst, 60)
    }
    threatenedMate(next)?.let { return Idea("threaten", "threatens", "checkmate", listOf(after.king(!white)), 58) }

    // What was loose of ours before and is not now, and what of theirs became loose.
    val ourLoose = grid.hanging(white)
    val ourLooseAfter = after.hanging(white)
    val theirLoose = after.hanging(!white).filterKeys { it !in grid.hanging(!white) && it != to }
    if (taken != null) {
        if (retaking) return Idea("recapture", "recaptures", a(taken), listOf(to), 30)
        if (Grid.value(taken) - lost == 0) return Idea("maintain", "maintains", "the balance in material with a good trade", listOf(to), 28)
    }
    val revealed = theirLoose.keys.filter { after.attackers(it, white).any { by -> by != to } && to !in after.attackers(it, white) }
        .filter { after.at[it]!! !in "Pp" }
    if (revealed.isNotEmpty()) return Idea("reveal", "reveals", "an attack on ${the(after.at[revealed[0]]!!)}", revealed.take(1), 50)
    val tempo = theirLoose.filterKeys { to in after.attackers(it, white) && after.at[it]!! !in "Pp" }.maxByOrNull { it.value }?.key
    if (tempo != null && lost == 0) {
        val target = the(after.at[tempo]!!)
        return if (developing) Idea("develop", "develops", "a piece while also winning a tempo on $target", listOf(tempo), 48)
        else Idea("win", "wins", "a tempo by threatening $target", listOf(tempo), 48)
    }
    pinned(after, to)?.takeIf { lost == 0 }?.let { (front, behind) ->
        return Idea("pin", "pins", "${a(after.at[front]!!)} to ${the(after.at[behind]!!).replace("a ", "the ")}", listOf(front), 44)
    }
    if (from in ourLoose && to !in ourLooseAfter && kind != 'p') return Idea("move", "moves", "${a(piece)} out of danger", weight = 42)
    ourLoose.keys.filter { it != from && it !in ourLooseAfter }.maxByOrNull { Grid.value(grid.at[it]!!) }?.let { saved ->
        return Idea("defend", "defends", "${a(grid.at[saved]!!)} that was under attack", listOf(saved), 40)
    }
    if (kind == 'k' && kotlin.math.abs(from - to) == 2) return Idea("castle", "castles", "to bring the king to safety and the rook into play", weight = 26)
    if (next.check) return Idea("check", "checks", "the king, which has to be answered", listOf(after.king(!white)), 24)

    val towardCenter = after.attacksFrom(to).filter { it in CENTER }
    if (kind == 'p') {
        if (to in CENTER && phaseOf(position.fen) == Phase.OPENING) {
            val bishop = if ((to % 8 == 4) == white) "light-squared" else "dark-squared"
            val opened = if (from / 8 == (if (white) 1 else 6)) " and open up the $bishop bishop for development" else ""
            return Idea("control", "controls", "the center$opened", weight = 20)
        }
        val chain = after.attacksFrom(to).filter { target ->
            after.at[target] == (if (white) 'p' else 'P') && after.attackers(target, !white).any { after.at[it]!! in "Pp" }
        }
        if (chain.isNotEmpty()) {
            val links = after.attackers(chain[0], !white).filter { after.at[it]!! in "Pp" }
            return Idea("attack", "attacks", "$theirHome’s pawn chain", chain.take(1) + links, 22)
        }
        if (isPassed(after, to)) return Idea("push", "pushes", "a passed pawn closer to promotion", weight = 24)
        if (towardCenter.isNotEmpty() && phaseOf(position.fen) == Phase.OPENING) return Idea("fight", "fights", "for control of the center", weight = 12)
        return Idea("gain", "gains", "space with a pawn", weight = 4)
    }
    if (developing) {
        return Idea("develop", "develops", a(piece) + if (towardCenter.isNotEmpty()) " and attack the center" else "", weight = 22)
    }
    if (kind == 'r' && (0..7).none { after.at[it * 8 + to % 8] == (if (white) 'P' else 'p') } && from % 8 != to % 8) {
        return Idea("put", "puts", "a rook on an open file", weight = 18)
    }
    if (kind == 'k') {
        return if (phaseOf(position.fen) == Phase.ENDGAME) Idea("activate", "activates", "the king for the endgame", weight = 12)
        else Idea("move", "moves", "the king to a better square", weight = 5)
    }
    if (after.attacksFrom(to).size > grid.attacksFrom(from).size) return Idea("improve", "improves", "the position of ${a(piece)}", weight = 8)
    return Idea("keep", "keeps", "the position together", weight = 0)
}

/** The first move of the engine's line from `position`, as an idea with the position it leads to. */
fun ideaOf(position: Explored, line: PvLine): Pair<Explored, Idea>? {
    val uci = line.moves.firstOrNull()?.takeIf { it in position.legalMoves } ?: return null
    val next = play(position, uci)
    return next to idea(position, next, line.eval, line.moves.drop(1))
}
