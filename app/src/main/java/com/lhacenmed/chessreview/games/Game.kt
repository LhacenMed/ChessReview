package com.lhacenmed.chessreview.games

/** A finished game, as listed. winner: 'w', 'b', or null for a draw; ending: how, in the words of ENDED_BY ("checkmated"),
 *  or another, which leaves it to the PGN; timeClass: "bullet", "blitz", "rapid" or "daily"; fen: the final position;
 *  platformAccuracy: the platform's own, for games reviewed there. */
data class Game(
    val url: String, val endTime: Long, val timeClass: String, val timeControl: String, val rated: Boolean,
    val white: String, val whiteRating: Int, val black: String, val blackRating: Int,
    val winner: Char?, val ending: String, val fen: String,
    val platformAccuracy: Pair<Double, Double>? = null,
    val accuracy: Pair<Double, Double>? = null, // this app's, once reviewed
) {
    val result get() = when (winner) { 'w' -> "1-0"; 'b' -> "0-1"; else -> if (ending == UNFINISHED) "*" else "1/2-1/2" }
    /** White's and Black's, 0 where it is not known. */
    val ratings get() = whiteRating to blackRating
    /** From a PGN the user had, so not one of the linked player's, and its players need not be on any platform. */
    val imported get() = url.startsWith(IMPORTED)
    val title get() = "$white – $black $result"
    fun isWhite(username: String) = white.equals(username, ignoreCase = true)
    /** Whether they have White, or null if it is not a game of theirs. */
    fun sideOf(username: String?) = when {
        username == null -> null
        isWhite(username) -> true
        else -> false.takeIf { black.equals(username, ignoreCase = true) }
    }
}

const val IMPORTED = "pgn:"
const val UNFINISHED = "unfinished"
