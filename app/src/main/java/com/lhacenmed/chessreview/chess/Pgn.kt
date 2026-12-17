package com.lhacenmed.chessreview.chess

import com.github.bhlangonijr.chesslib.move.MoveList

/** A game as played: its positions, the start first, and each player's clock after every move, where it is known. */
class ParsedGame(val headers: Map<String, String>, val positions: List<Explored>, val clocks: List<String?>) {
    /** The clock of a side at positions[index], or null if the game has none. */
    fun clock(white: Boolean, index: Int): String? {
        val last = (index downTo 1).firstOrNull { (positions[it - 1].whiteToMove) == white }
        return if (last != null) clocks[last - 1] else startClock
    }

    private val startClock = headers["TimeControl"]?.substringBefore('+')?.toIntOrNull()?.let(::clockText)
}

private fun clockText(seconds: Int) =
    if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    else "%d:%02d".format(seconds / 60, seconds % 60)

private val HEADER = Regex("""\[(\w+) "((?:[^"\\]|\\.)*)"]""")
private val CLOCK = Regex("""\[%clk (?:(\d+):)?(\d+):(\d+)(\.\d+)?]""")
private val TOKEN = Regex("""\{[^}]*\}|[()]|[^\s{}()]+""")

/** The first game of a text that can have several, without what was copied around it. */
fun firstGame(text: String): String {
    val lines = text.trim().trim('"').trim().lines()
    val moves = lines.indexOfFirst { it.isNotBlank() && !it.trimStart().startsWith("[") }
    if (moves < 0) return lines.joinToString("\n")
    val next = (moves until lines.size).firstOrNull { HEADER.matchesAt(lines[it].trimStart(), 0) } ?: lines.size
    return lines.subList(0, next).joinToString("\n") { it.trim() }.trim()
}

/** Reads one game's main line. Throws IllegalArgumentException if a move in it cannot be played. */
fun parsePgn(pgn: String): ParsedGame {
    val headers = HEADER.findAll(pgn).associate { it.groupValues[1] to it.groupValues[2].replace("\\\"", "\"") }
    val text = pgn.lineSequence().filterNot { it.startsWith("[") && HEADER.containsMatchIn(it) }.joinToString(" ")
    val moves = mutableListOf<String>()
    val clocks = mutableListOf<String?>()
    var aside = 0 // how deep in variations, which can have their own
    for (token in TOKEN.findAll(text)) {
        val word = token.value
        if (word == "(") aside++ else if (word == ")") aside--
        if (aside > 0 || word == ")") continue
        if (word.startsWith("{")) {
            CLOCK.find(word)?.let { match ->
                val (h, m, s, tenths) = match.destructured
                val total = (h.toIntOrNull() ?: 0) * 3600 + m.toInt() * 60 + s.toInt()
                if (clocks.isNotEmpty()) clocks[clocks.lastIndex] = clockText(total) + if (total < 20) tenths.ifEmpty { ".0" }.take(2) else ""
            }
            continue
        }
        if (word.startsWith("$") || word in RESULTS) continue
        val san = word.substringAfterLast('.').trimEnd('!', '?').let { if (it.startsWith("0-0")) it.replace('0', 'O') else it }
        if (san.isEmpty()) continue
        moves += san
        clocks += null
    }
    val positions = mutableListOf(explore(headers["FEN"] ?: START_FEN))
    for (san in moves) {
        val from = positions.last()
        val uci = runCatching { MoveList(from.fen).apply { addSanMove(san, true, true) }.last().toString() }.getOrNull()
        require(uci != null && uci in from.legalMoves) { "Move ${positions.size} of the game cannot be read: $san" }
        if (from.gameOver != null) positions[positions.lastIndex] = from.ending(null) // a draw nobody claimed there
        positions += play(positions.last(), uci)
    }
    return ParsedGame(headers, positions, clocks)
}

private val RESULTS = setOf("1-0", "0-1", "1/2-1/2", "*")
