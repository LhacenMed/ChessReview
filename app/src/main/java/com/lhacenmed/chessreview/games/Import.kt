package com.lhacenmed.chessreview.games

import com.lhacenmed.chessreview.chess.parsePgn
import java.util.UUID

// What PGNs say of how a game ended, to the word for it here.
private val TERMINATIONS = listOf("checkmate" to "checkmated", "resign" to "resigned", "vs insufficient" to "timevsinsufficient", "insufficient" to "insufficient", "time" to "timeout", "abandon" to "abandoned",
    "agreement" to "agreed", "repetition" to "repetition", "stalemate" to "stalemate", "50" to "50move")

/** A game from a PGN, by whoever wrote it: all but the moves can be missing. Throws IllegalArgumentException if it cannot be read. */
internal fun importedGame(pgn: String, now: Long): Game {
    val parsed = parsePgn(pgn)
    require(parsed.positions.size > 1) { "There are no moves in this PGN" }
    val headers = parsed.headers
    val last = parsed.positions.last()
    val result = last.gameOver?.result ?: headers["Result"]?.takeIf { it != "*" } ?: pgn.trim().substringAfterLast(' ')
    val winner = when (result) { "1-0" -> 'w'; "0-1" -> 'b'; else -> null }
    val told = last.gameOver?.reason ?: headers["Termination"].orEmpty().substringAfterLast(" won ") // the name before it can be any word
    val ending = when {
        winner == null && result != "1/2-1/2" -> UNFINISHED
        told.equals("normal", ignoreCase = true) -> if (winner == null) "agreed" else "resigned" // all that is left, as the board doesn't show it
        else -> (TERMINATIONS.firstOrNull { (word) -> told.contains(word, ignoreCase = true) }?.second ?: "lose")
            .let { if (it == "timeout" && winner == null) "timevsinsufficient" else it }
    }
    val control = headers["TimeControl"].orEmpty()
    val (base, more) = control.split('+').map { it.toIntOrNull() }.let { it[0] to (it.getOrNull(1) ?: 0) }
    return Game(
        url = IMPORTED + UUID.nameUUIDFromBytes(pgn.toByteArray()), endTime = now,
        timeClass = when { '/' in control -> "daily"; base == null -> "rapid"; base + 40 * more < 180 -> "bullet"; base + 40 * more < 600 -> "blitz"; else -> "rapid" },
        timeControl = control, rated = false,
        white = headers["White"]?.ifBlank { null } ?: "White", whiteRating = headers["WhiteElo"]?.toIntOrNull() ?: 0,
        black = headers["Black"]?.ifBlank { null } ?: "Black", blackRating = headers["BlackElo"]?.toIntOrNull() ?: 0,
        winner = winner, ending = ending, fen = last.fen,
    )
}
